package `in`.campusone.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.campusone.app.data.local.entity.AcademicCalendarEventEntity
import `in`.campusone.app.data.local.entity.AttendanceLogEntity
import `in`.campusone.app.data.local.entity.TimetableSlotEntity
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.data.repository.ClassStatusRepository
import `in`.campusone.app.data.repository.CoreCampusRepository
import `in`.campusone.app.domain.model.AttachmentType
import `in`.campusone.app.domain.model.AttendanceLogItem
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.model.ClassStatusPublishOutcome
import `in`.campusone.app.domain.model.NoticeItem
import `in`.campusone.app.domain.model.SubjectAttendanceSummary
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.AttendanceCalculator
import `in`.campusone.app.domain.usecase.AttendanceCheckIn
import `in`.campusone.app.domain.usecase.AttendanceMark
import `in`.campusone.app.domain.usecase.ClassOccurrence
import `in`.campusone.app.domain.usecase.ClassStatusEngine
import `in`.campusone.app.domain.usecase.AttendanceInsight
import `in`.campusone.app.domain.usecase.NextClassResult
import `in`.campusone.app.domain.usecase.TimetableEngine
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

/** Campus dates and times are always Asia/Kolkata, never the device zone. */
private val CAMPUS_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

/** How often an open class surface re-reads the section status. */
private const val CLASS_STATUS_POLL_MILLIS = 15_000L

data class SubjectWithInsight(
    val summary: SubjectAttendanceSummary,
    val insight: AttendanceInsight
)

enum class SetupSaveState { READY, SAVING, FAILED }

enum class NoticeNavigationError {
    NOT_FOUND,
    LOAD_FAILED
}

data class CoreUiState(
    val isLoading: Boolean = true,
    val isOnboarded: Boolean = false,
    val profile: UserProfile = UserProfile(),
    val avatarUrl: String? = null,
    val languageTag: String = "en",
    val overallInsight: AttendanceInsight = AttendanceCalculator.calculate(0, 0),
    val subjectInsights: List<SubjectWithInsight> = emptyList(),
    val recentAttendanceLogs: List<AttendanceLogEntity> = emptyList(),
    /** Individual logs from the last [AttendanceCheckIn.WINDOW_DAYS] days, for check-in and history. */
    val attendanceWindowLogs: List<AttendanceLogItem> = emptyList(),
    /** Epoch day of the oldest log ever recorded; null until the first class is marked. */
    val attendanceTrackingSinceEpochDay: Long? = null,
    val allTimetableSlots: List<TimetableSlot> = emptyList(),
    val todaySchedule: List<EvaluatedSlot> = emptyList(),
    val nextClass: NextClassResult? = null,
    /** Effective class status for today's campus date, keyed by slotId. */
    val todayClassStatuses: Map<String, ClassStatus> = emptyMap(),
    val notices: List<NoticeItem> = emptyList(),
    val unreadNoticeCount: Int = 0,
    val academicCalendarEvents: List<AcademicCalendarEventEntity> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
enum class NoticeSubmission { IDLE, POSTING, FAILED, PUBLISHED }

@HiltViewModel
class CoreViewModel @Inject constructor(
    private val repository: CoreCampusRepository,
    private val prefs: UserPreferencesRepository,
    private val authManager: AuthManager,
    private val classStatusRepository: ClassStatusRepository
) : ViewModel() {

    private val _uiMessages = MutableSharedFlow<String>()
    val uiMessages = _uiMessages.asSharedFlow()

    private var classStatusSyncJob: Job? = null

    /**
     * Keeps the section's class status fresh while a class surface is visible.
     * Queued offline edits are flushed first so a reconnected CR's change lands
     * before the refresh reads the server. Cancelled when the surface leaves the
     * foreground; there is no background polling.
     */
    fun startClassStatusSync(sectionKey: String) {
        if (sectionKey.isBlank() || classStatusSyncJob?.isActive == true) return
        classStatusSyncJob = viewModelScope.launch {
            while (isActive) {
                classStatusRepository.flushPending()
                classStatusRepository.refresh(sectionKey, LocalDate.now(CAMPUS_ZONE))
                delay(CLASS_STATUS_POLL_MILLIS)
            }
        }
    }

    fun stopClassStatusSync() {
        classStatusSyncJob?.cancel()
        classStatusSyncJob = null
    }

    private val _noticesSyncError = MutableStateFlow(false)
    val noticesSyncError: StateFlow<Boolean> = _noticesSyncError.asStateFlow()

    private val _focusedNoticeId = MutableStateFlow<String?>(null)
    val focusedNoticeId: StateFlow<String?> = _focusedNoticeId.asStateFlow()

    private val _noticeNavigationError = MutableStateFlow<NoticeNavigationError?>(null)
    val noticeNavigationError: StateFlow<NoticeNavigationError?> = _noticeNavigationError.asStateFlow()

    private val _noticesRefreshing = MutableStateFlow(false)
    val noticesRefreshing: StateFlow<Boolean> = _noticesRefreshing.asStateFlow()

    private val _timetableRefreshing = MutableStateFlow(false)
    val timetableRefreshing: StateFlow<Boolean> = _timetableRefreshing.asStateFlow()

    private val _setupSaveState = MutableStateFlow(SetupSaveState.READY)
    val setupSaveState: StateFlow<SetupSaveState> = _setupSaveState.asStateFlow()

    private val _avatarUrl = MutableStateFlow(authManager.currentUserAvatarUrl())

    /** Locally bookmarked notice ids (device-scoped). */
    val savedNoticeIds: StateFlow<Set<String>> = repository.observeSavedNoticeIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Epoch millis of the latest successful server sync, or 0 before the first one. */
    val lastSyncedAtMillis: StateFlow<Long> = repository.observeLastSyncedAtMillis()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val introSeen: StateFlow<Boolean?> = prefs.hasSeenIntro
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun chooseNightMode(night: Boolean) {
        viewModelScope.launch { prefs.setDarkMode(night) }
    }

    fun markIntroSeen() {
        viewModelScope.launch { prefs.markIntroSeen() }
    }

    private val _profileReady = MutableStateFlow<String?>(null)
    val profileReady = _profileReady.asStateFlow()
    private val _profileFailed = MutableStateFlow<String?>(null)
    val profileFailed = _profileFailed.asStateFlow()
    private val _tourOwner = MutableStateFlow<String?>(null)
    val tourOwner = _tourOwner.asStateFlow()
    fun consumeTour() { _tourOwner.value = null }

    init {
        viewModelScope.launch {
            authManager.session.distinctUntilChangedBy { it?.user?.id }.collectLatest { session ->
                _avatarUrl.value = authManager.currentUserAvatarUrl()
                _profileReady.value = null
                _profileFailed.value = null
                _setupSaveState.value = SetupSaveState.READY
                _tourOwner.value = null
                _focusedNoticeId.value = null
                _noticeNavigationError.value = null
                session?.user?.id?.let { restoreProfile(it) }
            }
        }
    }

    fun retryProfile() {
        val uid = authManager.currentUserId() ?: return
        if (!_profileFailed.compareAndSet(uid, null)) return
        viewModelScope.launch { restoreProfile(uid) }
    }

    private suspend fun restoreProfile(uid: String) {
        try {
            val cached = prefs.userProfile.first()
            if (cached.uid == uid && cached.onboardingCompleted) _profileReady.value = uid
            syncProfileOnSignIn(uid, authManager.currentUserEmail())
            if (authManager.currentUserId() == uid) _profileReady.value = uid
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (authManager.currentUserId() == uid && _profileReady.value != uid) _profileFailed.value = uid
        }
    }

    private suspend fun syncProfileOnSignIn(uid: String?, sessionEmail: String?) {
        val resolvedUid = uid ?: authManager.currentUserId() ?: return
        val email = sessionEmail ?: authManager.currentUserEmail()
        val isOwner = resolvedUid == CoreCampusRepository.OWNER_UID
        var local = prefs.userProfile.first()
        if (local.uid.isNotBlank() && local.uid != resolvedUid) {
            // A different Google account is signing in on this device. Never let
            // the previous student's Room rows or preferences reach the new one.
            repository.clearAccountScopedData()
            local = UserProfile()
        } else {
            // Same account (or a fresh install): claim rows written before the
            // ownerId column existed.
            repository.claimLegacyAttendance(resolvedUid)
        }
        val resolvedEmail = email?.takeIf { it.isNotBlank() } ?: local.email
        val localBelongsToAccount = local.uid == resolvedUid
        val localProfileIsComplete = localBelongsToAccount &&
            local.onboardingCompleted &&
            local.name.isNotBlank() && local.courseId.isNotBlank()

        // A temporary network/read failure must never erase a completed local profile.
        // Restore it to Supabase when possible; otherwise keep the user inside the app.
        val remote = repository.fetchRemoteProfile(resolvedUid)
        if (authManager.currentUserId() != resolvedUid) return

        if (remote == null) {
            if (localProfileIsComplete) {
                val restored = local.copy(
                    uid = resolvedUid,
                    email = resolvedEmail,
                    role = if (isOwner) UserRole.ADMIN else local.role,
                    onboardingCompleted = true
                )
                // Bootstrap the row, then repair only academic fields. Never replace
                // a server-assigned SUPER_ADMIN/ADMIN role with a client enum value.
                val bootstrap = authManager.ensureUserProfile(
                    uid = resolvedUid,
                    email = resolvedEmail,
                    name = restored.name,
                    role = if (isOwner) UserRole.ADMIN.name else UserRole.STUDENT.name
                )
                if (bootstrap.isSuccess) repository.updateAcademicProfile(restored)
                prefs.saveUserProfile(restored, markOnboarded = true)
                return
            }

            val safeLocal = if (localBelongsToAccount) local else UserProfile()
            prefs.saveUserProfile(
                safeLocal.copy(
                    uid = resolvedUid,
                    email = resolvedEmail,
                    role = if (isOwner) UserRole.ADMIN else safeLocal.role,
                    onboardingCompleted = false
                ),
                markOnboarded = false
            )
            authManager.ensureUserProfile(
                uid = resolvedUid,
                email = resolvedEmail,
                name = safeLocal.name,
                role = if (isOwner) UserRole.ADMIN.name else UserRole.STUDENT.name
            )
            return
        }

        val remoteRole = if (isOwner) UserRole.ADMIN else remote.role

        // If the device already has a completed profile but the server row is stale
        // (e.g. bootstrap happened before the full profile upload), repair the server
        // instead of sending the student through onboarding again.
        if (!remote.onboardingCompleted && localProfileIsComplete) {
            val restored = local.copy(
                uid = resolvedUid,
                email = resolvedEmail,
                role = remoteRole,
                onboardingCompleted = true
            )
            val sync = repository.updateAcademicProfile(restored)
            if (sync.isSuccess) prefs.saveUserProfile(restored, markOnboarded = true)
            return
        }

        if (!remote.onboardingCompleted) {
            prefs.saveUserProfile(remote.copy(uid = resolvedUid, role = remoteRole), markOnboarded = false)
            return
        }

        // Server-confirmed profile: hydrate all saved academic details on this device.
        val hydrated = remote.copy(
            uid = resolvedUid,
            role = remoteRole,
            email = resolvedEmail,
            onboardingCompleted = true
        )
        prefs.saveUserProfile(hydrated, markOnboarded = true)
    }

    val uiState: StateFlow<CoreUiState> = combine(
        prefs.isOnboarded,
        prefs.userProfile,
        prefs.languageTag
    ) { onboarded, profile, lang ->
        Triple(onboarded, profile, lang)
    }.flatMapLatest { (onboarded, profile, lang) ->
        if (onboarded && profile.onboardingCompleted && profile.uid == authManager.currentUserId()) viewModelScope.launch {
            _noticesSyncError.value = repository.ensureSeededForSection(profile.sectionKey).isFailure
        }
        val campusToday = LocalDate.now(CAMPUS_ZONE)
        val statusStream = classStatusRepository.observe(profile.sectionKey, campusToday)
        val contentStreams = combine(
            repository.observeTimetable(profile.sectionKey),
            repository.observeNotices(profile.sectionKey),
            repository.observeAcademicCalendarEvents(profile.sectionKey)
        ) { slots, notices, calendarEvents ->
            Triple(slots, notices, calendarEvents)
        }
        combine(
            repository.observeSubjectAttendanceSummaries(profile.sectionKey),
            repository.observeAllAttendanceLogs(),
            repository.observeUnreadNoticeCount(profile.sectionKey),
            contentStreams,
            statusStream
        ) { summaries, logs, unreadCount, content, statuses ->
            val slots = content.first
            val notices = content.second
            val calendarEvents = content.third
            val targetPct = profile.targetAttendancePct
            val subjectInsights = summaries.map { summary ->
                SubjectWithInsight(
                    summary = summary,
                    insight = AttendanceCalculator.calculate(
                        attended = summary.attendedCount,
                        totalConducted = summary.totalClasses,
                        cancelled = summary.cancelledCount,
                        targetPercentage = targetPct
                    )
                )
            }
            val totalAttended = summaries.sumOf { it.attendedCount }
            val totalConducted = summaries.sumOf { it.totalClasses }
            val totalCancelled = summaries.sumOf { it.cancelledCount }
            val overall = AttendanceCalculator.calculate(
                attended = totalAttended,
                totalConducted = totalConducted,
                cancelled = totalCancelled,
                targetPercentage = targetPct
            )

            val now = LocalDateTime.now(CAMPUS_ZONE)
            val windowStartEpochDay = now.toLocalDate()
                .minusDays(AttendanceCheckIn.WINDOW_DAYS.toLong()).toEpochDay()
            val windowLogs = logs
                .filter { it.dateEpochDay >= windowStartEpochDay }
                .map { it.toLogItem() }
            val trackingSince = logs.minOfOrNull { it.dateEpochDay }
            val todayEval = TimetableEngine.evaluateTodaySchedule(slots, now)
            val nextClass = TimetableEngine.findNextOrOngoingClass(slots, now)
            val effectiveStatuses = ClassStatusEngine.effective(
                slots = slots.map { it.toStatusSlot(profile.sectionKey) },
                statuses = statuses,
                date = campusToday
            )

            CoreUiState(
                isLoading = false,
                isOnboarded = onboarded,
                profile = profile,
                languageTag = lang,
                overallInsight = overall,
                subjectInsights = subjectInsights,
                recentAttendanceLogs = logs.take(60),
                attendanceWindowLogs = windowLogs,
                attendanceTrackingSinceEpochDay = trackingSince,
                allTimetableSlots = slots,
                todaySchedule = todayEval,
                nextClass = nextClass,
                todayClassStatuses = effectiveStatuses,
                notices = notices,
                unreadNoticeCount = unreadCount,
                academicCalendarEvents = calendarEvents
            )
        }.combine(_avatarUrl) { state, avatarUrl ->
            state.copy(avatarUrl = avatarUrl)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CoreUiState()
    )

    fun completeOnboarding(
        name: String,
        email: String,
        collegeName: String,
        courseId: String,
        courseName: String,
        semester: Int,
        section: String,
        role: UserRole
    ) {
        val previous = _setupSaveState.value
        if (previous == SetupSaveState.SAVING ||
            !_setupSaveState.compareAndSet(previous, SetupSaveState.SAVING)) return
        viewModelScope.launch {
            val uid = authManager.currentUserId() ?: run {
                _setupSaveState.value = SetupSaveState.FAILED
                return@launch
            }
            val signedInEmail = authManager.currentUserEmail().orEmpty()
            val isOwner = uid == CoreCampusRepository.OWNER_UID
            val requestedRole = role
            val effectiveRole = if (isOwner) UserRole.ADMIN else UserRole.STUDENT
            val profileEmail = signedInEmail.ifBlank { email.trim() }
            val profile = UserProfile(
                uid = uid,
                name = name.ifBlank { "HNBGU Student" },
                email = profileEmail.ifBlank { "student@hnbgu.ac.in" },
                role = effectiveRole,
                verifiedRole = true,
                collegeId = "hnbgu",
                collegeName = collegeName,
                courseId = courseId,
                courseName = courseName,
                semester = semester,
                section = section,
                onboardingCompleted = false // Not yet persisted to server
            )
            try {
                // Save locally first (not yet onboarded) so data isn't lost if server fails.
                prefs.saveUserProfile(profile, markOnboarded = false)
                // The sync operation owns bootstrap. The first feed sync follows confirmation.
                // Sync full profile (including onboarding_completed = true) to cloud.
                // Only mark as onboarded locally once server persistence is confirmed.
                val cloudProfile = profile.copy(onboardingCompleted = true)
                val syncResult = repository.syncProfileToCloud(cloudProfile)
                if (syncResult.isFailure) {
                    _setupSaveState.value = SetupSaveState.FAILED
                    return@launch
                }

                // Only now mark as onboarded locally — server persistence succeeded.
                if (uid != authManager.currentUserId()) return@launch
                prefs.saveUserProfile(cloudProfile, markOnboarded = true)
                _tourOwner.value = uid
                _setupSaveState.value = SetupSaveState.READY
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                _setupSaveState.value = SetupSaveState.READY
                throw cancelled
            } catch (_: Exception) {
                _setupSaveState.value = SetupSaveState.FAILED
                return@launch
            }

            if (!isOwner && requestedRole != UserRole.STUDENT) {
                repository.requestRoleChange(requestedRole, "Requested during onboarding")
                    .onSuccess { _uiMessages.emit("Role request sent for admin approval.") }
                    .onFailure { _uiMessages.emit("Could not send role request.") }
            }
        }
    }

    fun markAttendance(subjectId: String, status: AttendanceStatus, slotId: String = "manual") {
        viewModelScope.launch {
            repository.markAttendance(
                subjectId = subjectId,
                date = LocalDate.now(),
                slotId = slotId,
                status = status
            )
        }
    }

    /**
     * Sets, switches or clears (status = null) the attendance of one class.
     * Old one-per-day "manual" logs that backed this class are replaced by the exact slot log.
     */
    fun setOccurrenceStatus(occurrence: ClassOccurrence, status: AttendanceStatus?) {
        viewModelScope.launch { applyOccurrenceStatus(listOf(occurrence), status) }
    }

    /** Marks many classes in one go (for example "all present" or a holiday). */
    fun markOccurrences(occurrences: List<ClassOccurrence>, status: AttendanceStatus) {
        if (occurrences.isEmpty()) return
        viewModelScope.launch { applyOccurrenceStatus(occurrences, status) }
    }

    private suspend fun applyOccurrenceStatus(
        occurrences: List<ClassOccurrence>,
        status: AttendanceStatus?
    ) {
        if (status == null) {
            repository.deleteAttendanceLogs(occurrences.mapNotNull { it.backingLogId })
            return
        }
        val ownIds = occurrences.map { it.logId }.toSet()
        val legacyIds = occurrences.mapNotNull { it.backingLogId }.filter { it !in ownIds }
        repository.deleteAttendanceLogs(legacyIds)
        repository.markAttendanceBatch(
            occurrences.map { AttendanceMark(it.subjectId, it.date, it.slotKey, status) }
        )
    }

    /** Records a class that is not on the timetable (extra lecture, makeup, past day). */
    fun addExtraClass(subjectId: String, date: LocalDate, status: AttendanceStatus) {
        viewModelScope.launch {
            repository.markAttendance(
                subjectId = subjectId,
                date = date,
                slotId = AttendanceCheckIn.extraSlotKey(System.currentTimeMillis()),
                status = status
            )
        }
    }

    /** Records an extra class when the student has no timetable subjects yet. */
    fun addExtraClassForNewSubject(subjectName: String, date: LocalDate, status: AttendanceStatus) {
        val name = subjectName.trim()
        if (name.isBlank()) return
        viewModelScope.launch {
            val subjectId = repository.addManualSubject(name)
            repository.markAttendance(
                subjectId = subjectId,
                date = date,
                slotId = AttendanceCheckIn.extraSlotKey(System.currentTimeMillis()),
                status = status
            )
        }
    }

    /** Changes the status of an existing log from the subject history. */
    fun updateAttendanceLog(log: AttendanceLogItem, status: AttendanceStatus) {
        val date = runCatching { LocalDate.parse(log.dateIso) }.getOrNull() ?: return
        viewModelScope.launch {
            repository.markAttendance(
                subjectId = log.subjectId,
                date = date,
                slotId = log.slotId,
                status = status
            )
        }
    }

    fun deleteAttendanceLog(log: AttendanceLogItem) {
        viewModelScope.launch { repository.deleteAttendanceLogs(listOf(log.id)) }
    }

    fun updateTargetPercentage(targetPct: Int) {
        viewModelScope.launch {
            prefs.updateTargetAttendance(targetPct)
        }
    }

    fun updateReminderLeadMinutes(minutes: Int) {
        viewModelScope.launch {
            prefs.updateReminderLeadTime(minutes)
        }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val nextLang = if (uiState.value.languageTag == "hi") "en" else "hi"
            prefs.switchLanguage(nextLang)
        }
    }

    fun updateAcademicProfile(candidate: UserProfile) {
        viewModelScope.launch {
            val current = prefs.userProfile.first()
            val signedInUid = authManager.currentUserId()
            if (signedInUid.isNullOrBlank() || current.uid != signedInUid || candidate.uid != signedInUid) {
                _uiMessages.emit("Profile update blocked: account verification failed.")
                return@launch
            }

            val name = candidate.name.trim()
            if (name.isBlank() || candidate.courseId.isBlank() ||
                candidate.semester !in 1..8 || candidate.section !in setOf("A", "B", "C")
            ) {
                _uiMessages.emit("Please check your name, course, semester and section.")
                return@launch
            }

            // Only editable academic fields are copied from the form. UID, email,
            // role, moderator scope and approval state remain unchanged.
            val updated = current.copy(
                name = name,
                collegeName = candidate.collegeName,
                courseId = candidate.courseId,
                courseName = candidate.courseName,
                semester = candidate.semester,
                section = candidate.section,
                onboardingCompleted = true
            )
            val result = repository.updateAcademicProfile(updated)
            if (result.isFailure) {
                _uiMessages.emit(result.exceptionOrNull()?.message ?: "Could not save profile. Check your connection.")
                return@launch
            }

            prefs.saveUserProfile(updated, markOnboarded = true)
            repository.ensureSeededForSection(updated.sectionKey, forceRefresh = true)
            _uiMessages.emit("Profile and academic details saved to your account.")
        }
    }

    fun updateDisplayName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val profile = prefs.userProfile.first().copy(name = trimmed)
            prefs.saveUserProfile(profile, markOnboarded = true)
            repository.syncProfileToCloud(profile)
            _uiMessages.emit("Profile updated.")
        }
    }

    suspend fun uploadNoticeAttachment(contentUri: String, mimeType: String): Result<String> =
        repository.uploadNoticeAttachment(contentUri, mimeType)

    suspend fun resolveNoticeAttachmentUrl(url: String): Result<String> =
        repository.resolveNoticeAttachmentUrl(url)

    suspend fun downloadNoticeAttachment(url: String): Result<ByteArray> =
        repository.downloadNoticeAttachment(url)

    private val _submission = MutableStateFlow(NoticeSubmission.IDLE)
    val submission = _submission.asStateFlow()
    private var pendingNotice: Pair<List<Any?>, String>? = null

    fun resetSubmission() {
        if (_submission.value == NoticeSubmission.POSTING) return
        pendingNotice = null
        _submission.value = NoticeSubmission.IDLE
    }

    fun postNotice(
        title: String,
        body: String,
        attachmentUrl: String?,
        attachmentType: AttachmentType,
        isPinned: Boolean,
        category: String = "GENERAL",
        priority: String = "NORMAL",
        isOfficial: Boolean = false,
        audienceTarget: AudienceTarget = AudienceTarget.forProfile(uiState.value.profile)
    ) {
        // The view model outlives a rotated editor. Reuse the ID only for an
        // unchanged retry, including the same account and recipient selection.
        if (_submission.value == NoticeSubmission.POSTING || _submission.value == NoticeSubmission.PUBLISHED) return
        val owner = uiState.value.profile
        val input = listOf(owner.uid, owner.role, title, body, attachmentUrl, attachmentType,
            isPinned, category, priority, isOfficial, audienceTarget)
        val id = pendingNotice?.takeIf { it.first == input }?.second ?: java.util.UUID.randomUUID().toString()
        pendingNotice = input to id
        _submission.value = NoticeSubmission.POSTING
        viewModelScope.launch {
            val result = repository.postNotice(
                profile = owner,
                noticeId = id,
                title = title,
                body = body,
                attachmentUrl = attachmentUrl,
                attachmentType = attachmentType,
                isPinned = isPinned,
                category = category,
                priority = priority,
                isOfficial = isOfficial,
                audienceTarget = audienceTarget
            )
            if (owner.uid != uiState.value.profile.uid) {
                pendingNotice = null
                _submission.value = NoticeSubmission.IDLE
            } else if (result.isSuccess) {
                pendingNotice = null
                _submission.value = NoticeSubmission.PUBLISHED
            } else {
                _submission.value = NoticeSubmission.FAILED
            }
        }
    }

    fun markNoticeRead(noticeId: String) {
        viewModelScope.launch {
            repository.markNoticeRead(noticeId)
        }
    }

    fun markNoticeUnread(noticeId: String) {
        viewModelScope.launch {
            repository.markNoticeUnread(noticeId)
        }
    }

    fun toggleSavedNotice(noticeId: String) {
        viewModelScope.launch {
            repository.toggleSavedNotice(noticeId)
        }
    }

    fun markAllNoticesRead() {
        viewModelScope.launch {
            repository.markAllNoticesRead(uiState.value.profile.sectionKey)
        }
    }

    fun refreshNotices() {
        if (_noticesRefreshing.value) return
        viewModelScope.launch {
            _noticesRefreshing.value = true
            try {
                val sectionKey = prefs.userProfile.first().sectionKey
                _noticesSyncError.value =
                    repository.ensureSeededForSection(sectionKey, forceRefresh = true).isFailure
            } finally {
                _noticesRefreshing.value = false
            }
        }
    }

    fun openNoticeFromNotification(noticeId: String) {
        _focusedNoticeId.value = noticeId
        viewModelScope.launch {
            val sectionKey = prefs.userProfile.first().sectionKey
            val cached = repository.observeNotices(sectionKey).first()
            if (cached.any { it.id == noticeId }) return@launch
            val result = repository.ensureSeededForSection(sectionKey, forceRefresh = true)
            _noticesSyncError.value = result.isFailure
            val found = repository.observeNotices(sectionKey).first().any { it.id == noticeId }
            if (found) return@launch
            if (_focusedNoticeId.value != noticeId) return@launch
            _focusedNoticeId.value = null
            _noticeNavigationError.value = if (result.isFailure) {
                NoticeNavigationError.LOAD_FAILED
            } else {
                NoticeNavigationError.NOT_FOUND
            }
        }
    }

    fun clearFocusedNotice() {
        _focusedNoticeId.value = null
    }

    fun consumeNoticeNavigationError() {
        _noticeNavigationError.value = null
    }

    /**
     * Publishes a CR status change for one class instance on today's campus
     * date. Role and "is today" are re-checked here so the action cannot be
     * reached from a stale or forged UI state. Offline publishes are queued by
     * [ClassStatusRepository] and reported as [ClassStatusPublishOutcome.QUEUED].
     */
    suspend fun publishClassStatus(
        slotId: String,
        kind: ClassStatusKind,
        newRoom: String?,
        newStartTime: String?,
        note: String?
    ): ClassStatusPublishOutcome {
        val profile = prefs.userProfile.first()
        val canPublish = profile.role == UserRole.CR ||
            profile.role == UserRole.MODERATOR ||
            profile.role == UserRole.ADMIN
        if (!canPublish) return ClassStatusPublishOutcome.FAILED
        val today = LocalDate.now(CAMPUS_ZONE)
        val isTodaySlot = uiState.value.allTimetableSlots.any {
            it.id == slotId && it.dayOfWeek == today.dayOfWeek.value
        }
        if (!isTodaySlot) return ClassStatusPublishOutcome.FAILED
        val result = classStatusRepository.publish(
            sectionKey = profile.sectionKey,
            slotId = slotId,
            date = today,
            kind = kind,
            newRoom = if (kind == ClassStatusKind.ROOM_CHANGED) {
                newRoom?.trim()?.takeIf { it.isNotEmpty() }
            } else null,
            newStartTime = if (kind == ClassStatusKind.DELAYED) {
                newStartTime?.trim()?.takeIf { it.isNotEmpty() }
            } else null,
            note = note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
        )
        if (result.isSuccess) return ClassStatusPublishOutcome.PUBLISHED
        val queued = runCatching {
            classStatusRepository.observe(profile.sectionKey, today).first()
                .firstOrNull { it.slotId == slotId }?.pendingSync == true
        }.getOrDefault(false)
        return if (queued) ClassStatusPublishOutcome.QUEUED else ClassStatusPublishOutcome.FAILED
    }

    fun refreshTimetable() {
        if (_timetableRefreshing.value) return
        viewModelScope.launch {
            _timetableRefreshing.value = true
            try {
                val sectionKey = prefs.userProfile.first().sectionKey
                val result = repository.ensureSeededForSection(sectionKey, forceRefresh = true)
                _noticesSyncError.value = result.isFailure
                if (result.isFailure) {
                    _uiMessages.emit("Could not refresh timetable. Check your connection.")
                }
            } finally {
                _timetableRefreshing.value = false
            }
        }
    }
}

private fun TimetableSlot.toStatusSlot(sectionKey: String) = TimetableSlotEntity(
    id = id,
    sectionKey = sectionKey,
    subjectId = subjectId,
    subjectName = subjectName,
    subjectCode = subjectCode,
    teacherName = teacherName,
    roomNumber = roomNumber,
    dayOfWeek = dayOfWeek,
    startTime = startTime,
    endTime = endTime,
    isElective = isElective
)

private fun AttendanceLogEntity.toLogItem() = AttendanceLogItem(
    id = id,
    subjectId = subjectId,
    dateEpochDay = dateEpochDay,
    dateIso = dateIso,
    slotId = slotId,
    status = status,
    note = note,
    synced = isSynced,
    timestampMillis = updatedAtMillis
)
