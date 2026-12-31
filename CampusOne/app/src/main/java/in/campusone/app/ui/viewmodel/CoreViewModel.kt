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
import `in`.campusone.app.domain.model.RegistrationDraft
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.yearForSemester
import `in`.campusone.app.data.repository.AcademicEnrolmentRepository
import `in`.campusone.app.domain.academic.AcademicRegistrationData
import `in`.campusone.app.domain.academic.AcademicEnrolmentDraft
import `in`.campusone.app.domain.model.RegistrationPlan
import `in`.campusone.app.domain.model.hasCompletedRegistration
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.AttendanceCalculator
import `in`.campusone.app.domain.usecase.AttendanceCheckIn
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

enum class ProfileResolutionStatus { LOADING, READY, FAILED }
data class ProfileResolution(
    val uid: String = "",
    val status: ProfileResolutionStatus = ProfileResolutionStatus.LOADING,
    val profile: UserProfile? = null
)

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
    val studyChoices: Map<String, String> = emptyMap(),
    val subjectInsights: List<SubjectWithInsight> = emptyList(),
    val recentAttendanceLogs: List<AttendanceLogEntity> = emptyList(),
    /** Individual logs from the last [AttendanceCheckIn.WINDOW_DAYS] days, for check-in and history. */
    val attendanceWindowLogs: List<AttendanceLogItem> = emptyList(),
    val attendanceHistory: List<AttendanceLogItem> = emptyList(),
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
    private val academicEnrolments: AcademicEnrolmentRepository,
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

    private val _registrationDraft = MutableStateFlow<RegistrationDraft?>(null)
    val registrationDraft = _registrationDraft.asStateFlow()
    private val _academicData = MutableStateFlow<AcademicRegistrationData?>(null)
    val academicData = _academicData.asStateFlow()
    private val _academicDataFailed = MutableStateFlow(false)
    val academicDataFailed = _academicDataFailed.asStateFlow()

    fun loadAcademicData() {
        if (_academicData.value != null) return
        viewModelScope.launch {
            _academicDataFailed.value = false
            try {
                _academicData.value = academicEnrolments.data()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _academicDataFailed.value = true
            }
        }
    }
    private val draftMutex = Mutex()
    private val _profileResolution = MutableStateFlow(ProfileResolution())
    val profileResolution = _profileResolution.asStateFlow()
    private val profileRetry = MutableStateFlow(0)

    fun updateRegistrationDraft(draft: RegistrationDraft) {
        _registrationDraft.value = draft
        viewModelScope.launch { persistDraft() }
    }

    private suspend fun persistDraft() = draftMutex.withLock {
        prefs.saveRegistrationDraft(_registrationDraft.value ?: RegistrationDraft())
    }

    fun prepareGoogleSignIn(draft: RegistrationDraft, launch: () -> Unit) {
        updateRegistrationDraft(draft)
        viewModelScope.launch {
            persistDraft()
            if (authManager.currentUserId() == null) launch()
        }
    }

    fun retryProfileResolution() {
        profileRetry.value += 1
    }

    fun chooseLanguage(tag: String) {
        viewModelScope.launch { prefs.switchLanguage(tag) }
    }

    init {
        loadAcademicData()
        viewModelScope.launch {
            academicEnrolments.changes.collect { owner ->
                val profile = prefs.userProfile.first()
                if (profile.uid == owner && profile.onboardingCompleted && authManager.currentUserId() == owner) {
                    repository.ensureSeededForSection(profile.sectionKey, forceRefresh = true)
                }
            }
        }
        viewModelScope.launch {
            _registrationDraft.value = prefs.registrationDraft.first()
            val identity = authManager.session.map { session ->
                session?.user?.let { it.id to it.email }
            }.distinctUntilChanged()
            combine(identity, profileRetry) { account, _ -> account }.collectLatest { account ->
                _avatarUrl.value = authManager.currentUserAvatarUrl()
                _setupSaveState.value = SetupSaveState.READY
                val uid = account?.first
                if (uid.isNullOrBlank()) {
                    if (_profileResolution.value.uid.isNotBlank()) {
                        _registrationDraft.value = RegistrationDraft()
                        persistDraft()
                    }
                    _profileResolution.value = ProfileResolution()
                    return@collectLatest
                }
                _profileResolution.value = ProfileResolution(uid)
                try {
                    syncProfileOnSignIn(uid, account?.second)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (authManager.currentUserId() == uid) {
                        _profileResolution.value = ProfileResolution(uid, ProfileResolutionStatus.FAILED)
                    }
                }
            }
        }
    }

    private suspend fun syncProfileOnSignIn(uid: String, sessionEmail: String?) {
        var local = prefs.userProfile.first()
        if (local.uid.isNotBlank() && local.uid != uid) {
            repository.clearAccountScopedData()
            local = UserProfile()
        } else {
            repository.prepareLocalAttendance()
        }
        val localComplete = local.uid == uid && local.hasCompletedRegistration()
        val draft = (_registrationDraft.value ?: RegistrationDraft()).forAccount(uid)
        _registrationDraft.value = draft
        persistDraft()

        val remote = try {
            check(authManager.ensureFreshToken()) { "Session unavailable" }
            repository.fetchRemoteProfile(uid)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // A temporary network/read failure must never erase a completed
            // same-account cache or cause us to create/overwrite a remote row.
            if (localComplete && authManager.currentUserId() == uid) {
                acceptProfile(local)
                return
            }
            throw failure
        }

        check(authManager.currentUserId() == uid)
        val email = sessionEmail?.takeIf { it.isNotBlank() }
            ?: authManager.currentSession()?.user?.email.orEmpty()
        check(email.isNotBlank()) { "Authenticated email unavailable" }
        val server = remote ?: run {
            // Only a successful empty lookup may bootstrap. Empty name avoids
            // replacing a profile name if another caller just inserted the row.
            check(authManager.ensureUserProfile(uid, email, "").isSuccess)
            repository.fetchRemoteProfile(uid) ?: error("Profile unavailable after bootstrap")
        }
        var resolved = server.copy(email = email)
        // Repair a genuinely incomplete bootstrap row using the completed
        // same-account local cache. Never replace a server-completed profile.
        if (!resolved.onboardingCompleted && resolved.courseId.isBlank() && localComplete) {
            val repaired = resolved.copy(
                name = local.name, collegeName = local.collegeName,
                courseId = local.courseId, courseName = local.courseName,
                semester = local.semester, section = local.section,
                onboardingCompleted = true
            )
            if (repository.updateAcademicProfile(repaired, expectedProfile = resolved).isSuccess) {
                resolved = repository.fetchRemoteProfile(uid)?.copy(email = email)
                    ?: error("Saved profile unavailable")
            } else {
                // Another device may have won the update. Read before deciding.
                resolved = repository.fetchRemoteProfile(uid)?.copy(email = email)
                    ?: error("Profile unavailable")
            }
        }
        check(authManager.currentUserId() == uid)
        // Keep device-level settings when restoring academic/account fields.
        if (local.uid == uid) resolved = resolved.copy(
            targetAttendancePct = local.targetAttendancePct,
            reminderLeadMinutes = local.reminderLeadMinutes,
            syncAttendanceToCloud = local.syncAttendanceToCloud,
            selectedSubjectIds = local.selectedSubjectIds
        )
        if (!resolved.onboardingCompleted && resolved.courseId.isBlank()) {
            restoreConfirmedRegistration(uid)
        }
        acceptProfile(resolved)
    }

    // Recover after an enrolment was saved but profile completion was interrupted.
    private suspend fun restoreConfirmedRegistration(uid: String) {
        val saved = try {
            academicEnrolments.current(uid)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return
        } ?: return
        val campus = when (saved.answers.campusId) {
            "CAMPUS_BIRLA" -> HnbguAcademicCatalog.campuses[0]
            "CAMPUS_CHAURAS" -> HnbguAcademicCatalog.campuses[1]
            else -> return
        }
        val localDraft = _registrationDraft.value?.takeIf { it.ownerUid == uid } ?: return
        if (authManager.currentUserId() != uid) return
        _registrationDraft.value = localDraft.copy(
            campus = campus,
            courseId = saved.answers.programmeId,
            year = yearForSemester(saved.answers.semester),
            semester = saved.answers.semester,
            section = saved.answers.section,
            academic = AcademicEnrolmentDraft(saved.id, saved.answers)
        )
        persistDraft()
    }

    private suspend fun acceptProfile(profile: UserProfile) {
        check(authManager.currentUserId() == profile.uid)
        val complete = profile.hasCompletedRegistration()
        // Retain the actual server completion flag in the resolution snapshot;
        // an invalid legacy profile must not pass the local navigation gate.
        prefs.saveUserProfile(profile.copy(onboardingCompleted = complete), markOnboarded = complete)
        if (complete) {
            _registrationDraft.value = RegistrationDraft()
            persistDraft()
        }
        _profileResolution.value = ProfileResolution(profile.uid, ProfileResolutionStatus.READY, profile)
        if (complete) viewModelScope.launch {
            try {
                academicEnrolments.refreshAttendanceRoster(profile.uid, profile.sectionKey)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failed read leaves the last same-account roster available offline.
            }
        }
    }

    val uiState: StateFlow<CoreUiState> = combine(
        prefs.isOnboarded,
        prefs.userProfile,
        prefs.languageTag
    ) { onboarded, profile, lang ->
        Triple(onboarded, profile, lang)
    }.flatMapLatest { (onboarded, profile, lang) ->
        if (onboarded && profile.uid == authManager.currentUserId()) viewModelScope.launch {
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
            combine(repository.observeSubjectAttendanceSummaries(profile.sectionKey), prefs.studyChoices(profile)) {
                subjects, choices -> subjects to choices
            },
            repository.observeAllAttendanceLogs(),
            repository.observeUnreadNoticeCount(profile.sectionKey),
            contentStreams,
            statusStream
        ) { study, logs, unreadCount, content, statuses ->
            val (summaries, choices) = study
            val electives = summaries.filter { it.isElective && choices.containsKey("subject:" + it.subjectId) }
                .map { it.subjectId }.toSet()
            val slots = content.first.filter { !it.isElective || electives.isEmpty() || it.subjectId in electives }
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
                studyChoices = choices,
                subjectInsights = subjectInsights,
                recentAttendanceLogs = logs.take(60),
                attendanceWindowLogs = windowLogs,
                attendanceHistory = logs.map { it.toLogItem() },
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

    fun completeOnboarding(draft: RegistrationDraft) {
        val uid = authManager.currentUserId() ?: return
        val resolution = _profileResolution.value
        if (resolution.uid != uid || resolution.status != ProfileResolutionStatus.READY ||
            draft.ownerUid != uid || resolution.profile == null) return
        val previous = _setupSaveState.value
        if (previous == SetupSaveState.SAVING ||
            !_setupSaveState.compareAndSet(previous, SetupSaveState.SAVING)) return
        _registrationDraft.value = draft
        viewModelScope.launch {
            try {
                persistDraft()
                check(authManager.ensureFreshToken())
                // Re-read before any mutation: a completed profile on another
                // device wins, and retries cannot overwrite it with stale answers.
                val server = repository.fetchRemoteProfile(uid) ?: error("Profile unavailable")
                val email = authManager.currentSession()?.user?.email.orEmpty()
                check(authManager.currentUserId() == uid && email.isNotBlank())
                val base = server.copy(email = email)
                // If another device filled additional fields, render only the
                // still-missing questions on retry rather than a stale review.
                if (!base.hasCompletedRegistration()) {
                    _profileResolution.value = ProfileResolution(uid, ProfileResolutionStatus.READY, base)
                }
                val plan = RegistrationPlan(base, draft, checkNotNull(_academicData.value))
                val candidate = if (base.hasCompletedRegistration()) base
                    else plan.completedProfile() ?: error("Incomplete academic details")
                if (!base.hasCompletedRegistration()) {
                    if (plan.usesCatalogue) {
                        val enrolment = plan.displayAnswers.academicForScope()
                        academicEnrolments.confirm(uid, expectedPreviousId = null, draft = enrolment)
                    }
                    repository.updateAcademicProfile(
                        candidate, expectedProfile = base
                    ).getOrThrow()
                }
                val confirmed = repository.fetchRemoteProfile(uid)?.copy(email = email)
                    ?: error("Profile verification failed")
                check(confirmed.hasCompletedRegistration())
                check(authManager.currentUserId() == uid)
                val existing = prefs.userProfile.first()
                val hydrated = confirmed.copy(
                    targetAttendancePct = existing.targetAttendancePct,
                    reminderLeadMinutes = existing.reminderLeadMinutes,
                    syncAttendanceToCloud = existing.syncAttendanceToCloud,
                    selectedSubjectIds = existing.selectedSubjectIds
                )
                acceptProfile(hydrated)
                _setupSaveState.value = SetupSaveState.READY
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                _setupSaveState.value = SetupSaveState.READY
                throw cancelled
            } catch (_: Exception) {
                _setupSaveState.value = SetupSaveState.FAILED
            }
        }
    }

    fun markAttendance(subjectId: String, status: AttendanceStatus, slotId: String = "manual") {
        val ownerId = uiState.value.profile.uid
        viewModelScope.launch {
            repository.markAttendance(
                ownerId = ownerId,
                subjectId = subjectId,
                date = AttendanceCheckIn.campusDate(),
                slotId = slotId,
                status = status
            )
        }
    }

    /**
     * Sets, switches or clears (status = null) the attendance of one class.
     * A legacy manual entry keeps its record key when edited.
     */
    fun setOccurrenceStatus(occurrence: ClassOccurrence, status: AttendanceStatus?) {
        val ownerId = uiState.value.profile.uid
        viewModelScope.launch { applyOccurrenceStatus(ownerId, listOf(occurrence), status) }
    }

    /** Marks many classes in one go (for example "all present" or a holiday). */
    fun markOccurrences(occurrences: List<ClassOccurrence>, status: AttendanceStatus) {
        if (occurrences.isEmpty()) return
        val ownerId = uiState.value.profile.uid
        viewModelScope.launch { applyOccurrenceStatus(ownerId, occurrences, status) }
    }

    private suspend fun applyOccurrenceStatus(
        ownerId: String,
        occurrences: List<ClassOccurrence>,
        status: AttendanceStatus?
    ) {
        if (occurrences.any { it.date != AttendanceCheckIn.campusDate() }) return
        if (status == null) {
            repository.deleteAttendanceLogs(ownerId, occurrences.mapNotNull { it.backingLogId })
            return
        }
        repository.markAttendanceBatch(ownerId, occurrences.map { it.mark(status) })
    }

    /** Records a class that is not on the timetable (extra lecture, makeup). */
    fun addExtraClass(subjectId: String, date: LocalDate, status: AttendanceStatus) {
        val ownerId = uiState.value.profile.uid
        viewModelScope.launch {
            repository.markAttendance(
                ownerId = ownerId,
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
        if (name.isBlank() || date != AttendanceCheckIn.campusDate()) return
        val ownerId = uiState.value.profile.uid
        viewModelScope.launch {
            val subjectId = repository.addManualSubject(ownerId, name) ?: return@launch
            repository.markAttendance(
                ownerId = ownerId,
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
        val ownerId = uiState.value.profile.uid
        viewModelScope.launch {
            repository.markAttendance(
                ownerId = ownerId,
                subjectId = log.subjectId,
                date = date,
                slotId = log.slotId,
                status = status
            )
        }
    }

    fun deleteAttendanceLog(log: AttendanceLogItem) {
        val ownerId = uiState.value.profile.uid
        viewModelScope.launch { repository.deleteAttendanceLogs(ownerId, listOf(log.id)) }
    }

    fun setStudyChoice(key: String, value: String) {
        val profile = uiState.value.profile
        viewModelScope.launch {
            if (profile.uid == authManager.currentUserId()) prefs.setStudyChoice(profile, key, value)
        }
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
                candidate.semester !in 1..10 || candidate.section !in setOf("A", "B", "C")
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
    timestampMillis = updatedAtMillis,
    subjectName = subjectName
)
