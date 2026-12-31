package `in`.campusone.app.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.ClubEntity
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.data.local.entity.LostFoundEntity
import `in`.campusone.app.data.local.entity.NoticeEntity
import `in`.campusone.app.data.local.entity.StudyResourceEntity
import `in`.campusone.app.data.local.entity.SubjectEntity
import `in`.campusone.app.data.local.entity.SyllabusTopicEntity
import `in`.campusone.app.data.local.entity.TimetableSlotEntity
import `in`.campusone.app.data.remote.SupabaseSession
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.data.remote.AcademicReviewPage
import `in`.campusone.app.data.remote.OwnerOverview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import `in`.campusone.app.data.repository.AdminIdentity
import `in`.campusone.app.data.repository.CoreCampusRepository
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.data.repository.AdminRepository
import `in`.campusone.app.data.repository.AdminUserRecord
import `in`.campusone.app.data.repository.AuditEntry
import `in`.campusone.app.data.repository.ContentReportRecord
import `in`.campusone.app.data.repository.ReportPreview
import `in`.campusone.app.data.repository.FlaggedItem
import `in`.campusone.app.data.repository.PlatformSettings
import `in`.campusone.app.data.repository.RoleRequestRecord
import `in`.campusone.app.data.repository.UserAttendanceRow
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AdminViewModel @Inject constructor(
    val repository: AdminRepository,
    private val authManager: AuthManager,
    private val coreCampusRepository: CoreCampusRepository
) : ViewModel() {

    private val _messages = MutableSharedFlow<String>()
    val messages = _messages.asSharedFlow()

    fun emitMessage(message: String) {
        viewModelScope.launch { _messages.emit(message) }
    }

    data class AdminUiState(
        val isAdmin: Boolean = false,
        val profile: UserProfile = UserProfile(),
        val sectionKey: String = "",
        val collegeId: String = "hnbgu",
        // Server-verified identity. Everything privileged is gated on this.
        val identity: AdminIdentity = AdminIdentity.Anonymous,
        val identityLoaded: Boolean = false,
        val sessionExpired: Boolean = false,
        // Stats
        val subjectCount: Int = 0,
        val noticeCount: Int = 0,
        val assignmentCount: Int = 0,
        val examCount: Int = 0,
        val clubCount: Int = 0,
        val eventCount: Int = 0,
        // Lists
        val subjects: List<SubjectEntity> = emptyList(),
        val timetableSlots: List<TimetableSlotEntity> = emptyList(),
        val notices: List<NoticeEntity> = emptyList(),
        val assignments: List<AssignmentEntity> = emptyList(),
        val exams: List<ExamEntity> = emptyList(),
        val syllabusTopics: List<SyllabusTopicEntity> = emptyList(),
        val studyResources: List<StudyResourceEntity> = emptyList(),
        val clubs: List<ClubEntity> = emptyList(),
        val events: List<CampusEventEntity> = emptyList(),
        val lostFound: List<LostFoundEntity> = emptyList(),
        val directory: List<DirectoryContactEntity> = emptyList(),
        // Remote admin data
        val users: List<AdminUserRecord> = emptyList(),
        val roleRequests: List<RoleRequestRecord> = emptyList(),
        val flaggedContent: List<FlaggedItem> = emptyList(),
        val contentReports: List<ContentReportRecord> = emptyList(),
        val reportPreview: ReportPreview? = null,
        val auditLogs: List<AuditEntry> = emptyList(),
        val settings: PlatformSettings = PlatformSettings(),
        val selectedUserAttendance: List<UserAttendanceRow> = emptyList(),
        val attendanceUserId: String = "",
        val overview: OwnerOverview? = null,
        val overviewLoading: Boolean = false,
        val overviewFailed: Boolean = false,
        val remoteLoading: Boolean = false,
        val remoteError: String? = null,
        // Owner-only HNBGU monitor terminal telemetry.
        val monitorRuns: List<Map<String, Any>> = emptyList(),
        val monitorEvents: List<Map<String, Any>> = emptyList(),
        val monitorItems: List<Map<String, Any>> = emptyList(),
        val ownerReviewPage: AcademicReviewPage? = null,
        val ownerReviewLoading: Boolean = false,
        val ownerReviewError: Boolean = false,
        val academicReviewModerators: List<Map<String, Any>> = emptyList(),
        val assignedReviewPage: AcademicReviewPage? = null,
        val academicReviewTasksLoading: Boolean = false,
        val academicReviewTasksError: String? = null,
        val monitorSelectedRunId: String = "",
        val monitorLoading: Boolean = false,
        val monitorError: String? = null,
        val monitorLastRefreshAt: Long = 0L
    ) {
        val academicReviewQueue: List<Map<String, Any>> get() = ownerReviewPage?.rows.orEmpty()
        val assignedAcademicReviews: List<Map<String, Any>> get() = assignedReviewPage?.rows.orEmpty()
        fun can(permission: AdminPermission): Boolean = identity.can(permission)
    }

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    private var remoteLoaded = false
    private var localCollectorsScope: Triple<String, String, String>? = null
    private var localCollectorsJob: Job? = null
    private var lastSessionId: String? = null
    private var reviewAccount: String? = null
    private var overviewJob: Job? = null
    private var ownerReviewJob: Job? = null
    private var assignedReviewJob: Job? = null
    private var ownerReviewGeneration = 0
    private var assignedReviewGeneration = 0

    init {
        viewModelScope.launch {
            authManager.session.collect { session ->
                val sessionId = session?.accessToken?.take(24)
                val account = session?.user?.id
                if (account != reviewAccount) {
                    reviewAccount = account
                    overviewJob?.cancel()
                    lastSessionId = null
                    remoteLoaded = false
                    ownerReviewGeneration++
                    assignedReviewGeneration++
                    ownerReviewJob?.cancel()
                    assignedReviewJob?.cancel()
                    _uiState.update { it.copy(identity = AdminIdentity.Anonymous, identityLoaded = false,
                        overview = null, overviewFailed = false, overviewLoading = false,
                        users = emptyList(), roleRequests = emptyList(), auditLogs = emptyList(),
                        contentReports = emptyList(), flaggedContent = emptyList(), reportPreview = null,
                        selectedUserAttendance = emptyList(), attendanceUserId = "",
                        monitorRuns = emptyList(), monitorEvents = emptyList(), monitorItems = emptyList(),
                        settings = PlatformSettings(), remoteLoading = false, remoteError = null,
                        ownerReviewPage = null, ownerReviewLoading = false, ownerReviewError = false,
                        academicReviewModerators = emptyList(), assignedReviewPage = null,
                        academicReviewTasksLoading = false, academicReviewTasksError = null) }
                }
                if (session == null) {
                    lastSessionId = null
                    _uiState.update {
                        it.copy(
                            identity = AdminIdentity.Anonymous,
                            identityLoaded = false,
                            sessionExpired = false,
                            users = emptyList(),
                            roleRequests = emptyList(),
                            flaggedContent = emptyList(),
                            contentReports = emptyList(),
                            auditLogs = emptyList(),
                            monitorRuns = emptyList(),
                            monitorEvents = emptyList(),
                            monitorItems = emptyList(),
                            ownerReviewPage = null,
                            ownerReviewLoading = false,
                            ownerReviewError = false,
                            academicReviewModerators = emptyList(),
                            assignedReviewPage = null,
                            academicReviewTasksLoading = false,
                            academicReviewTasksError = null,
                            monitorSelectedRunId = "",
                            monitorLoading = false,
                            monitorError = null
                        )
                    }
                    remoteLoaded = false
                    return@collect
                }
                if (sessionId != lastSessionId) {
                    lastSessionId = sessionId
                    remoteLoaded = false
                    refreshIdentity()
                }
                if (isSessionExpired(session)) {
                    _uiState.update { it.copy(sessionExpired = true) }
                }
            }
        }
    }

    private fun isSessionExpired(session: SupabaseSession): Boolean =
        session.expiresAt > 0L && System.currentTimeMillis() >= session.expiresAt

    fun init(profile: UserProfile) {
        val sectionKey = profile.sectionKey
        val collegeId = profile.collegeId
        val isAdmin = profile.role == UserRole.ADMIN || profile.role == UserRole.MODERATOR

        _uiState.update {
            it.copy(
                isAdmin = isAdmin,
                profile = profile,
                sectionKey = sectionKey,
                collegeId = collegeId
            )
        }

        val scope = Triple(profile.uid, sectionKey, collegeId)
        if (scope != localCollectorsScope) {
            localCollectorsJob?.cancel()
            localCollectorsScope = scope
            _uiState.update { it.copy(subjects = emptyList(), timetableSlots = emptyList(), notices = emptyList(),
                studyResources = emptyList(), clubs = emptyList(), events = emptyList(), lostFound = emptyList(),
                directory = emptyList(), subjectCount = 0, noticeCount = 0, clubCount = 0, eventCount = 0) }
            startLocalCollectors(sectionKey, collegeId)
        }

        viewModelScope.launch {
            refreshIdentity()
            if (profile.role == UserRole.MODERATOR && profile.isModeratorApproved) {
                refreshAssignedAcademicReviews()
            }
        }
    }

    private fun startLocalCollectors(sectionKey: String, collegeId: String) {
        localCollectorsJob = viewModelScope.launch {
        launch {
            repository.observeSubjects(sectionKey).collect { subjects ->
                _uiState.update { it.copy(subjects = subjects, subjectCount = subjects.size) }
            }
        }
        launch {
            repository.observeTimetableSlots(sectionKey).collect { slots ->
                _uiState.update { it.copy(timetableSlots = slots) }
            }
        }
        launch {
            repository.observeNotices(sectionKey).collect { notices ->
                _uiState.update { it.copy(notices = notices, noticeCount = notices.size) }
            }
        }
        launch {
            repository.observeAssignments().collect { assignments ->
                _uiState.update { it.copy(assignments = assignments, assignmentCount = assignments.size) }
            }
        }
        launch {
            repository.observeExams().collect { exams ->
                _uiState.update { it.copy(exams = exams, examCount = exams.size) }
            }
        }
        launch {
            repository.observeSyllabusTopics().collect { topics ->
                _uiState.update { it.copy(syllabusTopics = topics) }
            }
        }
        launch {
            repository.observeStudyResources(sectionKey).collect { resources ->
                _uiState.update { it.copy(studyResources = resources) }
            }
        }
        launch {
            repository.observeClubs(collegeId).collect { clubs ->
                _uiState.update { it.copy(clubs = clubs, clubCount = clubs.size) }
            }
        }
        launch {
            repository.observeEvents(collegeId).collect { events ->
                _uiState.update { it.copy(events = events, eventCount = events.size) }
            }
        }
        launch {
            repository.observeLostFound(collegeId).collect { lostFound ->
                _uiState.update { it.copy(lostFound = lostFound) }
            }
        }
        launch {
            repository.observeDirectory(collegeId).collect { directory ->
                _uiState.update { it.copy(directory = directory) }
            }
        }
        }
    }

    // =========================================================================
    // IDENTITY
    // =========================================================================
    fun refreshIdentity() {
        viewModelScope.launch {
            val session = authManager.currentSession()
            if (session == null) {
                _uiState.update { it.copy(identity = AdminIdentity.Anonymous, identityLoaded = true) }
                return@launch
            }
            if (isSessionExpired(session)) {
                // Try a refresh first; a revoked session fails here and the
                // privileged UI collapses to the anonymous state.
                val refreshed = runCatching { authManager.ensureFreshToken() }.getOrDefault(false)
                if (!refreshed) {
                    _uiState.update {
                        it.copy(
                            identity = AdminIdentity.Anonymous,
                            identityLoaded = true,
                            sessionExpired = true,
                            users = emptyList(),
                            roleRequests = emptyList(),
                            flaggedContent = emptyList(),
                            contentReports = emptyList(),
                            auditLogs = emptyList()
                        )
                    }
                    remoteLoaded = false
                    return@launch
                }
            }
            val identity = runCatching { repository.loadIdentity() }
                .getOrDefault(AdminIdentity.Anonymous)
            if (authManager.currentUserId() != session.user?.id) return@launch
            if (!identity.isOwner || identity.isSuspended) overviewJob?.cancel()
            _uiState.update {
                it.copy(
                    identity = if (identity.isSuspended) AdminIdentity.Anonymous else identity,
                    overview = it.overview.takeIf { identity.isOwner && !identity.isSuspended },
                    overviewLoading = it.overviewLoading && identity.isOwner && !identity.isSuspended,
                    identityLoaded = true,
                    sessionExpired = false
                )
            }
            if (identity.isSuspended || (identity.permissions.isEmpty() && !identity.isOwner)) {
                _uiState.update { it.copy(users = emptyList(), auditLogs = emptyList()) }
                return@launch
            }
            if (!remoteLoaded) {
                remoteLoaded = true
                loadRemoteData()
            }
        }
    }

    private suspend fun deleteSharedContent(
        targetType: String,
        targetId: String,
        successMessage: String,
        localDelete: suspend () -> Unit
    ) {
        val outcome = repository.deleteSharedContentRemote(targetType, targetId)
        if (!outcome.success) {
            _messages.emit(outcome.message)
            return
        }
        localDelete()
        _messages.emit(successMessage)
    }

    // =========================================================================
    // SUBJECTS
    // =========================================================================
    fun saveSubject(subject: SubjectEntity, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val saved = try {
                subject.sectionKey == _uiState.value.sectionKey && repository.saveSectionSubject(subject)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            onComplete(saved)
            _messages.emit(repository.subjectResult(saved))
        }
    }

    fun deleteSubject(subjectId: String) {
        viewModelScope.launch {
            try {
                val result = repository.deleteSubject(subjectId, _uiState.value.sectionKey)
                _messages.emit(if (result.success) "Subject removed" else result.message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _messages.emit("Could not delete subject; retry")
            }
        }
    }

    // =========================================================================
    // TIMETABLE
    // =========================================================================

    fun publishTimetable(
        courseCode: String,
        courseName: String,
        semester: Int,
        section: String,
        academicYear: String,
        fileName: String,
        rows: List<Map<String, Any>>,
        audienceTarget: AudienceTarget = AudienceTarget.forProfile(_uiState.value.profile),
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val profile = _uiState.value.profile
            if (!audienceTarget.canBePublishedBy(profile)) {
                _messages.emit("Choose a valid HNBGU timetable audience")
                onComplete(false)
                return@launch
            }
            try {
                val outcome = repository.publishTimetable(courseCode, courseName, semester, section, academicYear, fileName, rows, audienceTarget)
                onComplete(outcome.success)
                _messages.emit(outcome.message)
                if (outcome.success) refreshPublishedTimetable()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                onComplete(false)
                _messages.emit(error.message ?: "Timetable could not be published")
            }
        }
    }


    fun deleteTimetableSlot(slotId: String, sectionKey: String) {
        viewModelScope.launch {
            try {
                val result = repository.deleteTimetableSlot(slotId, sectionKey)
                _messages.emit(if (result.success) "Timetable slot deleted" else result.message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _messages.emit("Could not delete timetable slot; retry")
            }
        }
    }

    private suspend fun refreshPublishedTimetable() {
        val key = _uiState.value.sectionKey
        if (key.isBlank()) return
        try {
            coreCampusRepository.ensureSeededForSection(key, forceRefresh = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The write is already confirmed. The regular sync will retry the read.
        }
    }

    fun deleteTimetableImport(importId: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val result = try {
                repository.deleteTimetableImport(importId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            onComplete(result?.success == true)
            _messages.emit(result?.message ?: repository.subjectResult(false))
            if (result?.success == true) refreshPublishedTimetable()
        }
    }

    // =========================================================================
    // NOTICES
    // =========================================================================
    suspend fun uploadNoticeAttachment(contentUri: String, mimeType: String): Result<String> =
        coreCampusRepository.uploadNoticeAttachment(contentUri, mimeType)


    /**
     * All notice composers (main Notice Board and Admin Panel) publish through
     * CoreCampusRepository so UUIDs, moderator audience and Supabase payloads
     * stay consistent. Existing IDs are preserved when editing a notice.
     */
    private var noticePublishing = false

    fun publishNotice(notice: NoticeEntity, onSaved: () -> Unit = {}) {
        if (noticePublishing) return
        noticePublishing = true
        viewModelScope.launch {
            try {
                val result = coreCampusRepository.postNotice(
                    profile = _uiState.value.profile,
                    title = notice.title,
                    body = notice.body,
                    attachmentUrl = notice.attachmentUrl,
                    attachmentType = notice.attachmentType,
                    isPinned = notice.isPinned,
                    category = notice.category,
                    priority = notice.priority,
                    isOfficial = notice.isOfficial,
                    noticeId = notice.id,
                    audienceTarget = AudienceTarget.fromJson(notice.audienceJson) ?: AudienceTarget.forProfile(_uiState.value.profile),
                    originalCreatedAt = notice.createdAtMillis
                )
                if (result.isSuccess) onSaved()
                _messages.emit(
                    if (result.isSuccess) "Notice published successfully"
                    else result.exceptionOrNull()?.message ?: "Notice could not be published"
                )
            } finally {
                noticePublishing = false
            }
        }
    }

    fun saveNoticeRemote(notice: NoticeEntity, shouldNotify: Boolean = true) {
        viewModelScope.launch {
            val (synced, pushed) = repository.saveNoticeRemote(notice, shouldNotify)
            if (synced) repository.upsertNotices(listOf(notice))
            _messages.emit(
                when {
                    !synced -> "Notice could not be saved to cloud"
                    shouldNotify && pushed -> "Notice published and push notification sent"
                    shouldNotify -> "Notice saved, but push notification failed. Check FCM setup."
                    else -> "Notice changes synced to cloud"
                }
            )
        }
    }

    /**
     * Shared content moderation is restricted to Admins, Super Admin and approved Moderators.
     * Remote authorization is authoritative; local cache changes happen only after confirmation.
     */
    fun moderateSharedContent(targetType: String, targetId: String, action: String) {
        val state = _uiState.value
        val allowed = state.identity.isSuperAdmin ||
            (state.profile.role == UserRole.ADMIN &&
                state.identity.can(AdminPermission.MODERATE_REPORTS)) ||
            (state.profile.role == UserRole.MODERATOR &&
                state.profile.isModeratorApproved &&
                state.identity.can(AdminPermission.MODERATE_REPORTS))
        if (!allowed) {
            viewModelScope.launch {
                _messages.emit("Only Admin, Super Admin or an approved Moderator can manage shared content.")
            }
            return
        }
        if (targetType !in setOf("NOTICE", "RESOURCE") ||
            action !in setOf("HIDE", "RESTORE", "PIN", "UNPIN", "DELETE", "DISMISS")) {
            viewModelScope.launch { _messages.emit("Unsupported content action.") }
            return
        }
        viewModelScope.launch {
            val ok = repository.adminModerateContent(targetType, targetId, action)
            if (!ok) {
                _messages.emit("The server rejected this action. No local changes were made.")
                return@launch
            }
            when (targetType) {
                "NOTICE" -> repository.moderateNoticeLocally(targetId, action)
                "RESOURCE" -> repository.moderateResourceLocally(targetId, action)
            }
            _messages.emit(
                when (action) {
                    "HIDE" -> "Content put on hold and hidden from students."
                    "RESTORE" -> "Content released and visible to its audience."
                    "PIN" -> "Content pinned."
                    "UNPIN" -> "Content unpinned."
                    "DELETE" -> "Content deleted for everyone."
                    else -> "Content updated."
                }
            )
            loadAuditLogs()
        }
    }

    fun deleteNoticeRemote(noticeId: String) {
        viewModelScope.launch {
            // Cloud is the source of truth: only remove local cache after the
            // server confirms deletion so every device converges on the same feed.
            val ok = repository.deleteNoticeRemote(noticeId)
            if (ok) {
                repository.deleteNotice(noticeId)
                _messages.emit("Notice deleted for everyone")
            } else {
                _messages.emit("Server rejected notice deletion. Check moderator permission and retry.")
            }
        }
    }

    // =========================================================================
    // ASSIGNMENTS
    // =========================================================================
    fun saveAssignment(assignment: AssignmentEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            val audience = AudienceTarget.fromJson(assignment.audienceJson)
            if (audience?.canBePublishedBy(_uiState.value.profile) != true) {
                _messages.emit("Choose a valid HNBGU audience")
                return@launch
            }
            val (synced, pushed) = try {
                repository.publishAssignmentRemote(assignment)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false to false
            }
            if (synced) {
                repository.upsertAssignments(listOf(assignment))
                onSaved()
            }
            _messages.emit(
                when {
                    !synced -> "Assignment was not published. Retry when connected"
                    pushed -> "Assignment published to its section and push notification sent"
                    else -> "Assignment published to its section; push not delivered (check FCM setup/devices)"
                }
            )
        }
    }

    fun deleteAssignment(id: String) {
        viewModelScope.launch {
            deleteSharedContent("ASSIGNMENT", id, "Assignment deleted") {
                repository.deleteAssignment(id)
            }
        }
    }

    // =========================================================================
    // EXAMS
    // =========================================================================
    fun saveExam(exam: ExamEntity) {
        viewModelScope.launch {
            val (synced, pushed) = repository.publishExamRemote(exam)
            if (synced) repository.upsertExams(listOf(exam))
            _messages.emit(
                when {
                    !synced -> "Exam was not published. Retry when connected"
                    pushed -> "Exam published to its section and push notification sent"
                    else -> "Exam published to its section; push not delivered (check FCM setup/devices)"
                }
            )
        }
    }

    fun deleteExam(id: String) {
        viewModelScope.launch {
            deleteSharedContent("EXAM", id, "Exam deleted") {
                repository.deleteExam(id)
            }
        }
    }

    // =========================================================================
    // SYLLABUS
    // =========================================================================
    fun saveSyllabusTopic(topic: SyllabusTopicEntity) {
        viewModelScope.launch {
            val ok = repository.publishSyllabusTopicRemote(topic)
            if (ok) repository.upsertSyllabusTopics(listOf(topic))
            _messages.emit(if (ok) "Syllabus topic saved" else "Syllabus publishing failed; retry")
        }
    }

    fun deleteSyllabusTopic(id: String) {
        viewModelScope.launch {
            deleteSharedContent("SYLLABUS_TOPIC", id, "Syllabus topic removed") {
                repository.deleteSyllabusTopic(id)
            }
        }
    }

    // =========================================================================
    // STUDY RESOURCES
    // =========================================================================
    fun saveStudyResource(resource: StudyResourceEntity) {
        viewModelScope.launch {
            val audience = AudienceTarget.fromJson(resource.audienceJson)
            if (audience?.canBePublishedBy(_uiState.value.profile) != true) {
                _messages.emit("Choose a valid HNBGU audience")
                return@launch
            }
            val synced = resource.fileUrl.startsWith("http") && repository.publishStudyResourceRemote(resource)
            if (synced) repository.upsertStudyResources(listOf(resource))
            _messages.emit(
                if (synced) "Resource published: ${resource.title}"
                else "Resource was not published; verify the file link and connection"
            )
        }
    }

    fun deleteStudyResource(id: String) {
        viewModelScope.launch {
            deleteSharedContent("RESOURCE", id, "Resource removed") {
                repository.deleteStudyResource(id)
            }
        }
    }

    // =========================================================================
    // CLUBS
    // =========================================================================
    fun saveClub(club: ClubEntity, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = try {
                val state = _uiState.value
                val published = club.name.isNotBlank() && state.identityLoaded && !state.sessionExpired &&
                    state.can(AdminPermission.MANAGE_EVENTS) && club.collegeId == state.collegeId &&
                    repository.publishClubRemote(club)
                if (published) repository.upsertClubs(listOf(club))
                published
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { false }
            onResult(ok)
            _messages.emit(if (ok) "Club saved: ${club.name}" else "Club was not published. Check permissions and connection.")
        }
    }

    fun approveClub(clubId: String) {
        viewModelScope.launch {
            val synced = repository.approveClub(clubId)
            _messages.emit(
                if (synced) "Club approved"
                else "Club approval failed; retry"
            )
        }
    }

    fun deleteClub(clubId: String) {
        viewModelScope.launch {
            deleteSharedContent("CLUB", clubId, "Club deleted") {
                repository.deleteClub(clubId)
            }
        }
    }

    // =========================================================================
    // EVENTS
    // =========================================================================
    fun saveEvent(event: CampusEventEntity, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val state = _uiState.value
            val audience = AudienceTarget.fromJson(event.audienceJson)
            val linkedClub = event.clubId.isBlank() || state.clubs.any {
                it.id == event.clubId && it.collegeId == event.collegeId && it.isApproved && !it.isFlagged
            }
            val synced = try {
                val valid = state.identityLoaded && !state.sessionExpired && state.can(AdminPermission.MANAGE_EVENTS) &&
                    event.collegeId == state.collegeId && linkedClub && event.title.isNotBlank() && event.venue.isNotBlank() &&
                    event.eventEpochMillis > 0 && audience != null && audience.isValid() &&
                    (state.identity.isOwner || audience.canBePublishedBy(state.profile))
                val ok = valid && repository.publishEventRemote(event)
                if (ok) repository.upsertEvents(listOf(event))
                ok
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { false }
            onResult(synced)
            _messages.emit(if (synced) "Event published: ${event.title}" else "Event was not published; check audience, organizer and connection")
        }
    }

    fun approveEvent(eventId: String) {
        viewModelScope.launch {
            val synced = repository.approveEvent(eventId)
            _messages.emit(
                if (synced) "Event approved"
                else "Event approval failed; retry"
            )
        }
    }

    fun deleteEvent(eventId: String) {
        viewModelScope.launch {
            deleteSharedContent("EVENT", eventId, "Event deleted") {
                repository.deleteEvent(eventId)
            }
        }
    }

    // =========================================================================
    // LOST & FOUND
    // =========================================================================
    fun saveLostFound(item: LostFoundEntity) {
        viewModelScope.launch {
            val ok = repository.publishLostFoundRemote(item)
            if (ok) repository.upsertLostFound(listOf(item))
            _messages.emit(if (ok) "Lost & Found item saved" else "Lost & Found item was not published; retry")
        }
    }

    fun resolveLostFound(id: String) {
        viewModelScope.launch {
            _messages.emit(if (repository.resolveLostFound(id)) "Item marked resolved" else "Server rejected resolve; retry")
        }
    }

    fun hideLostFound(id: String) {
        viewModelScope.launch {
            _messages.emit(if (repository.hideLostFound(id)) "Item hidden" else "Server rejected hide; retry")
        }
    }

    fun deleteLostFound(id: String) {
        viewModelScope.launch {
            val ok = repository.deleteLostFoundRemote(id)
            if (ok) {
                repository.deleteLostFound(id)
                _messages.emit("Lost & Found item deleted")
            } else {
                _messages.emit("Server rejected deletion. Check admin moderation permission and retry.")
            }
        }
    }

    // =========================================================================
    // DIRECTORY
    // =========================================================================
    fun saveDirectoryContact(contact: DirectoryContactEntity, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.publishDirectoryRemote(contact)
            if (ok) repository.upsertDirectory(listOf(contact))
            _messages.emit(if (ok) "Directory contact saved" else "Directory contact was not published; retry")
            onResult(ok)
        }
    }

    fun deleteDirectoryContact(id: String) {
        viewModelScope.launch {
            deleteSharedContent("DIRECTORY_CONTACT", id, "Directory contact deleted") {
                repository.deleteDirectoryContact(id)
            }
        }
    }

    // =========================================================================
    // PROFILE / ROLE
    // =========================================================================
    fun saveProfile(profile: UserProfile) {
        viewModelScope.launch {
            repository.saveProfile(profile)
            _messages.emit("Profile updated")
        }
    }

    // =========================================================================
    // REMOTE USERS / ROLE REQUESTS / MODERATION
    // =========================================================================
    fun refreshRemoteData() {
        remoteLoaded = false
        refreshIdentity()
    }

    /** Load only when an owner opens the dashboard. Never expose a prior account's snapshot. */
    suspend fun loadOwnerSecurityPage(before: Long? = null, id: String? = null): `in`.campusone.app.data.remote.OwnerSecurityPage {
        val uid = authManager.currentUserId() ?: error("Sign in required")
        val state = _uiState.value
        check(state.identityLoaded && state.identity.isOwner && !state.identity.isSuspended && !state.sessionExpired)
        val page = repository.loadOwnerSecurityPage(uid, before, id)
        check(authManager.currentUserId() == uid && _uiState.value.identity.isOwner)
        return page
    }

    suspend fun markOwnerSecurityRead(id: String): Boolean {
        val uid = authManager.currentUserId() ?: return false
        val state = _uiState.value
        if (!state.identityLoaded || !state.identity.isOwner || state.identity.isSuspended || state.sessionExpired) return false
        return repository.markOwnerSecurityRead(uid, id)
    }

    private fun deliveryOwnerId(): String {
        val state = _uiState.value
        check(state.identityLoaded && state.identity.isOwner && !state.identity.isSuspended && !state.sessionExpired)
        return authManager.currentUserId() ?: error("Session expired")
    }

    suspend fun deliveryDashboard() = repository.deliveryDashboard(deliveryOwnerId())
    suspend fun requestStudyDraft(url: String, topic: String) =
        repository.requestStudyDraft(deliveryOwnerId(), url, topic)
    suspend fun deliveryAction(action: String, id: String?) =
        repository.deliveryAction(deliveryOwnerId(), action, id)

    fun refreshOwnerOverview() {
        val uid = authManager.currentUserId() ?: return
        val state = _uiState.value
        if (!state.identityLoaded || !state.identity.isOwner || state.identity.isSuspended ||
            state.sessionExpired || overviewJob?.isActive == true) return
        overviewJob = viewModelScope.launch {
            _uiState.update { it.copy(overviewLoading = true, overviewFailed = false) }
            try {
                val overview = repository.loadOwnerOverview(uid)
                _uiState.update {
                    if (uid == authManager.currentUserId() && it.identity.isOwner && !it.sessionExpired)
                        it.copy(overview = overview, overviewLoading = false)
                    else it
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (uid == authManager.currentUserId()) {
                    _uiState.update { it.copy(overviewLoading = false, overviewFailed = true) }
                }
            }
        }
    }

    private var monitorRefreshInFlight = false

    /** Fetch the latest durable monitor run and its trace; RLS independently enforces owner access. */
    fun refreshMonitorTerminal(runId: String? = null) {
        if (!_uiState.value.identity.isOwner || monitorRefreshInFlight) return
        viewModelScope.launch {
            monitorRefreshInFlight = true
            _uiState.update { it.copy(monitorLoading = it.monitorRuns.isEmpty(), monitorError = null) }
            try {
                val runs = repository.loadHnbguMonitorRuns()
                // No explicit selection means follow the newest run on refresh.
                val requested = runId.orEmpty()
                val selectedId = requested.takeIf { id -> id.isNotBlank() && runs.any { it["id"] == id } }
                    ?: runs.firstOrNull()?.get("id")?.toString().orEmpty()

                // Publish the fresh run before loading its potentially slow details.
                _uiState.update { current ->
                    current.copy(
                        monitorRuns = runs,
                        monitorSelectedRunId = selectedId,
                        monitorEvents = if (current.monitorSelectedRunId == selectedId) current.monitorEvents else emptyList(),
                        monitorItems = if (current.monitorSelectedRunId == selectedId) current.monitorItems else emptyList(),
                        monitorLoading = false,
                        monitorLastRefreshAt = System.currentTimeMillis()
                    )
                }

                // These panels are independent. A slow item trace must not blank the
                // runner status or block event history from rendering.
                val (eventsResult, itemsResult) = supervisorScope {
                    val events = async {
                        runCatching {
                            if (selectedId.isNotBlank()) repository.loadHnbguMonitorEvents(selectedId)
                            else emptyList()
                        }
                    }
                    val items = async {
                        runCatching {
                            if (selectedId.isNotBlank()) repository.loadHnbguMonitorItems(selectedId)
                            else emptyList()
                        }
                    }
                    events.await() to items.await()
                }
                val warnings = listOfNotNull(
                    eventsResult.exceptionOrNull()?.message?.let { "Event history: $it" },
                    itemsResult.exceptionOrNull()?.message?.let { "Document traces: $it" }
                )
                _uiState.update { current ->
                    current.copy(
                        monitorRuns = runs,
                        monitorEvents = eventsResult.getOrElse {
                            if (current.monitorSelectedRunId == selectedId) current.monitorEvents else emptyList()
                        },
                        monitorItems = itemsResult.getOrElse {
                            if (current.monitorSelectedRunId == selectedId) current.monitorItems else emptyList()
                        },
                        monitorSelectedRunId = selectedId,
                        monitorLoading = false,
                        monitorError = warnings.takeIf { it.isNotEmpty() }
                            ?.joinToString(" · ")?.let { "Details unavailable: $it" },
                        monitorLastRefreshAt = System.currentTimeMillis()
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        monitorLoading = false,
                        monitorError = error.message ?: "Could not load monitor telemetry."
                    )
                }
            } finally {
                monitorRefreshInFlight = false
            }
        }
    }

    fun refreshOwnerAcademicReviews(loadMore: Boolean = false) {
        val uid = authManager.currentUserId() ?: return
        if (!_uiState.value.identity.isOwner) return
        val current = _uiState.value.ownerReviewPage
        val cursor = if (loadMore) current?.next ?: return else null
        if (loadMore && _uiState.value.ownerReviewLoading) return
        ownerReviewJob?.cancel()
        val generation = ++ownerReviewGeneration
        _uiState.update { it.copy(ownerReviewLoading = true, ownerReviewError = false) }
        ownerReviewJob = viewModelScope.launch {
            try {
                val page = repository.loadAcademicReviewQueue(uid, cursor)
                var rosterError = false
                val roster = if (!loadMore) try {
                    repository.loadAcademicReviewModerators()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    rosterError = true
                    emptyList()
                } else null
                if (generation != ownerReviewGeneration || uid != authManager.currentUserId() || !_uiState.value.identity.isOwner) return@launch
                _uiState.update { state ->
                    state.copy(ownerReviewPage = if (loadMore) current?.append(page) ?: page else page,
                        academicReviewModerators = roster ?: state.academicReviewModerators,
                        ownerReviewLoading = false, ownerReviewError = rosterError)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (generation == ownerReviewGeneration && uid == authManager.currentUserId())
                    _uiState.update { it.copy(ownerReviewLoading = false, ownerReviewError = true) }
            }
        }
    }

    fun refreshAssignedAcademicReviews(loadMore: Boolean = false) {
        val profile = _uiState.value.profile
        if (profile.role != UserRole.MODERATOR || !profile.isModeratorApproved || profile.uid.isBlank() ||
            profile.uid != authManager.currentUserId()) {
            assignedReviewJob?.cancel()
            assignedReviewGeneration++
            _uiState.update { it.copy(assignedReviewPage = null, academicReviewTasksLoading = false) }
            return
        }
        val current = _uiState.value.assignedReviewPage
        val cursor = if (loadMore) current?.next ?: return else null
        if (loadMore && _uiState.value.academicReviewTasksLoading) return
        assignedReviewJob?.cancel()
        val generation = ++assignedReviewGeneration
        _uiState.update { it.copy(academicReviewTasksLoading = true, academicReviewTasksError = null) }
        assignedReviewJob = viewModelScope.launch {
            try {
                val page = repository.loadAssignedAcademicReviews(profile.uid, cursor)
                if (generation != assignedReviewGeneration || profile.uid != authManager.currentUserId() ||
                    _uiState.value.profile.role != UserRole.MODERATOR || !_uiState.value.profile.isModeratorApproved) return@launch
                _uiState.update {
                    it.copy(assignedReviewPage = if (loadMore) current?.append(page) ?: page else page,
                        academicReviewTasksLoading = false, academicReviewTasksError = null)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (generation == assignedReviewGeneration && profile.uid == authManager.currentUserId())
                    _uiState.update { it.copy(academicReviewTasksLoading = false, academicReviewTasksError = "Could not load assigned academic reviews.") }
            }
        }
    }

    fun startAcademicReview(id: String) {
        val assigned = _uiState.value.assignedAcademicReviews.any { it["id"]?.toString() == id }
        if (!assigned) return
        viewModelScope.launch {
            if (repository.startAcademicReview(id)) {
                refreshAssignedAcademicReviews()
            } else {
                _uiState.update { it.copy(academicReviewTasksError = "Could not start this review task.") }
            }
        }
    }

    fun submitAcademicReview(id: String, note: String) {
        val assigned = _uiState.value.assignedAcademicReviews.any { it["id"]?.toString() == id }
        if (!assigned || note.trim().length < 8) {
            _uiState.update { it.copy(academicReviewTasksError = "Add a useful verification note before submitting.") }
            return
        }
        viewModelScope.launch {
            if (repository.submitAcademicReview(id, note.trim())) {
                val pushSent = runCatching {
                    repository.pushAcademicReviewSubmissionToOwner(id, note.trim())
                }.getOrDefault(false)
                refreshAssignedAcademicReviews()
                _messages.emit(
                    if (pushSent) "Findings sent to Super Admin."
                    else "Findings saved. Super Admin inbox updated; push could not be delivered."
                )
            } else {
                _uiState.update { it.copy(academicReviewTasksError = "Review could not be submitted. Please retry.") }
            }
        }
    }

    fun assignAcademicReview(id: String, moderatorId: String) {
        if (!_uiState.value.identity.isOwner || id.isBlank() || moderatorId.isBlank()) return
        viewModelScope.launch {
            if (repository.assignAcademicReview(id, moderatorId)) {
                val moderatorName = _uiState.value.academicReviewModerators
                    .firstOrNull { it["id"]?.toString() == moderatorId }
                    ?.get("full_name")?.toString().orEmpty()
                val pushSent = runCatching {
                    repository.pushAcademicReviewAssignment(moderatorId, id)
                }.getOrDefault(false)
                refreshOwnerAcademicReviews()
                _messages.emit(
                    if (pushSent) "Review assigned to ${moderatorName.ifBlank { "moderator" }}."
                    else "Review assigned. In-app notification saved; push could not be delivered."
                )
            } else {
                _uiState.update { it.copy(monitorError = "Moderator assignment was rejected by the server.") }
            }
        }
    }

    fun resolveAcademicReview(id: String, ownerFeedback: String = "") {
        if (!_uiState.value.identity.isOwner || id.isBlank()) return
        viewModelScope.launch {
            val moderatorId = _uiState.value.academicReviewQueue
                .firstOrNull { it["id"]?.toString() == id }
                ?.get("assigned_to")?.toString().orEmpty()
            if (repository.resolveAcademicReview(id, ownerFeedback)) {
                val pushSent = if (moderatorId.isNotBlank()) {
                    runCatching {
                        repository.pushAcademicReviewResolutionToModerator(moderatorId, id, ownerFeedback)
                    }.getOrDefault(false)
                } else false
                refreshOwnerAcademicReviews()
                _messages.emit(
                    if (pushSent) "Review closed and feedback sent to Moderator."
                    else "Review closed. In-app notification saved; push could not be delivered."
                )
            } else {
                _uiState.update { it.copy(monitorError = "Could not resolve this academic review.") }
            }
        }
    }

    fun dismissAcademicReview(id: String) {
        if (!_uiState.value.identity.isOwner) return
        viewModelScope.launch {
            runCatching { repository.dismissAcademicReview(id) }
                .onSuccess { dismissed ->
                    if (dismissed) {
                        refreshOwnerAcademicReviews()
                    } else {
                        _uiState.update { it.copy(monitorError = "Could not dismiss this review item.") }
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(monitorError = error.message ?: "Academic review action failed.") }
                }
        }
    }

    private suspend fun loadRemoteData() {
        val uid = authManager.currentUserId() ?: return
        val identity = _uiState.value.identity
        if (!identity.isOwner && identity.permissions.isEmpty()) {
            _uiState.update { it.copy(remoteLoading = false, remoteError = "Admin access required") }
            return
        }
        _uiState.update { it.copy(remoteLoading = true, remoteError = null) }

        val users = if (identity.can(AdminPermission.VIEW_USERS)) {
            runCatching { repository.loadAllUsers() }.getOrElse { emptyList() }
        } else {
            emptyList()
        }
        val requests = if (identity.can(AdminPermission.MANAGE_ROLES)) {
            runCatching { repository.loadRoleRequests() }.getOrElse { emptyList() }
        } else {
            emptyList()
        }
        val flagged = if (identity.can(AdminPermission.MODERATE_REPORTS)) {
            runCatching { repository.loadFlaggedContent() }.getOrElse { emptyList() }
        } else {
            emptyList()
        }
        val reports = if (identity.can(AdminPermission.MODERATE_REPORTS)) {
            runCatching { repository.loadContentReports() }.getOrElse { emptyList() }
        } else {
            emptyList()
        }
        val logs = if (identity.can(AdminPermission.VIEW_AUDIT_LOGS)) {
            runCatching { repository.loadAuditLogs() }.getOrElse { emptyList() }
        } else {
            emptyList()
        }
        val settings = if (identity.can(AdminPermission.MANAGE_SYSTEM_SETTINGS)) {
            runCatching { repository.loadPlatformSettings() }.getOrDefault(PlatformSettings())
        } else {
            _uiState.value.settings
        }

        if (uid != authManager.currentUserId() || _uiState.value.identity != identity) return
        _uiState.update {
            it.copy(
                users = users,
                roleRequests = requests,
                flaggedContent = flagged,
                contentReports = reports,
                auditLogs = logs,
                settings = settings,
                remoteLoading = false
            )
        }
    }

    /** Fetch only on an explicit owner search. Reuse the same account records for audited actions. */
    suspend fun searchOwnerDirectory(
        term: String, role: UserRole?, status: String?, after: String
    ): Pair<List<String>, Boolean>? {
        val caller = authManager.currentUserId() ?: return null
        fun permitted(state: AdminUiState) = state.identityLoaded && state.identity.isOwner &&
            !state.identity.isSuspended && !state.sessionExpired && !state.remoteLoading &&
            caller == authManager.currentUserId()
        if (!permitted(_uiState.value)) return null
        val (records, more) = try {
            repository.searchOwnerDirectory(caller, term, role, status, after)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        if (!permitted(_uiState.value)) return null
        val updates = records.associateBy { it.uid }
        _uiState.update { state ->
            if (!permitted(state)) state else {
                val combined = state.users.associateByTo(linkedMapOf()) { it.uid }
                combined.putAll(updates)
                state.copy(users = combined.values.toList())
            }
        }
        return updates.keys.toList() to more
    }

    suspend fun saveModeratorScope(uid: String, scope: String): Boolean {
        val state = _uiState.value
        val caller = authManager.currentUserId() ?: return false
        if (!state.identity.isOwner || state.identity.isSuspended || state.sessionExpired ||
            caller == uid || scope.isBlank() || state.users.none { it.uid == uid && it.role == UserRole.MODERATOR }
        ) return false
        val saved = try {
            repository.saveModeratorScope(uid, scope.trim())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
        if (!saved || authManager.currentUserId() != caller || !_uiState.value.identity.isOwner) return false
        _uiState.update { current ->
            current.copy(users = current.users.map { if (it.uid == uid) it.copy(moderatorScope = scope.trim()) else it })
        }
        loadAuditLogs()
        return true
    }

    fun changeUserRole(uid: String, role: UserRole) {
        val identity = _uiState.value.identity
        if (!identity.can(AdminPermission.MANAGE_ROLES)) {
            viewModelScope.launch { _messages.emit("You do not have permission to change roles.") }
            return
        }
        val target = _uiState.value.users.firstOrNull { it.uid == uid }
        if (target != null && target.role == UserRole.ADMIN && !identity.isOwner) {
            viewModelScope.launch { _messages.emit("Only the platform owner can change an admin role.") }
            return
        }
        if (role == UserRole.ADMIN && !identity.isOwner) {
            viewModelScope.launch { _messages.emit("ADMIN can only be granted by the platform owner.") }
            return
        }
        viewModelScope.launch {
            val result = repository.updateUserRole(uid, role)
            if (result.success) {
                _uiState.update { state ->
                    state.copy(users = state.users.map { if (it.uid == uid) it.copy(role = role) else it })
                }
                _messages.emit("Role updated to ${role.name}")
                loadAuditLogs()
            } else {
                _messages.emit(result.message)
            }
        }
    }

    fun setUserSuspended(uid: String, suspended: Boolean) {
        viewModelScope.launch {
            val result = repository.setUserSuspended(uid, suspended)
            if (result.success) {
                _uiState.update { state ->
                    state.copy(users = state.users.map {
                        if (it.uid == uid) {
                            it.copy(
                                isSuspended = suspended,
                                role = if (suspended) UserRole.STUDENT else it.role
                            )
                        } else {
                            it
                        }
                    })
                }
                _messages.emit(if (suspended) "Account suspended" else "Account reactivated")
                loadAuditLogs()
            } else {
                _messages.emit(result.message)
            }
        }
    }

    fun removeUser(uid: String) {
        viewModelScope.launch {
            val result = repository.removeUser(uid)
            if (result.success) {
                _uiState.update { state -> state.copy(users = state.users.filterNot { it.uid == uid }) }
                _messages.emit("User removed")
                loadAuditLogs()
            } else {
                _messages.emit(result.message)
            }
        }
    }

    fun loadUserAttendance(uid: String) {
        viewModelScope.launch {
            val rows = runCatching { repository.loadUserAttendance(uid) }.getOrDefault(emptyList())
            _uiState.update { it.copy(attendanceUserId = uid, selectedUserAttendance = rows) }
        }
    }

    fun approveRequest(request: RoleRequestRecord) {
        viewModelScope.launch {
            val result = repository.approveRoleRequest(request)
            if (result.success) {
                _uiState.update { state ->
                    state.copy(
                        roleRequests = state.roleRequests.filterNot { it.id == request.id },
                        users = state.users.map {
                            if (it.uid == request.userId) it.copy(role = request.requestedRole) else it
                        }
                    )
                }
                _messages.emit("Approved ${request.email} as ${request.requestedRole.name}")
                loadAuditLogs()
            } else {
                _messages.emit(result.message)
            }
        }
    }

    fun rejectRequest(request: RoleRequestRecord) {
        viewModelScope.launch {
            val result = repository.rejectRoleRequest(request)
            if (result.success) {
                _uiState.update { state ->
                    state.copy(roleRequests = state.roleRequests.filterNot { it.id == request.id })
                }
                _messages.emit("Request rejected")
                loadAuditLogs()
            } else {
                _messages.emit(result.message)
            }
        }
    }

    fun moderateFlagged(item: FlaggedItem, action: String) {
        viewModelScope.launch {
            val result = repository.moderateFlagged(item, action)
            if (result.success) {
                _uiState.update { state ->
                    state.copy(
                        flaggedContent = state.flaggedContent.filterNot {
                            it.id == item.id && it.kind == item.kind
                        }
                    )
                }
                _messages.emit(moderationMessage(action))
                loadAuditLogs()
            } else {
                _messages.emit(result.message)
            }
        }
    }

    fun moderateReport(report: ContentReportRecord, action: String) {
        viewModelScope.launch {
            val result = repository.moderateReport(report, action)
            if (result.success) {
                _uiState.update { state ->
                    state.copy(
                        contentReports = state.contentReports.filterNot { it.id == report.id },
                        flaggedContent = state.flaggedContent.filterNot {
                            it.id == report.targetId
                        },
                        reportPreview = state.reportPreview?.takeUnless { it.reportId == report.id }
                    )
                }
                _messages.emit(moderationMessage(action))
                loadAuditLogs()
            } else {
                _messages.emit(result.message)
            }
        }
    }

    fun loadReportPreview(report: ContentReportRecord) {
        viewModelScope.launch {
            val preview = runCatching { repository.loadReportPreview(report) }.getOrNull()
            if (preview == null) {
                _messages.emit("Could not load this content preview.")
            } else {
                _uiState.update { it.copy(reportPreview = preview) }
            }
        }
    }

    fun clearReportPreview() {
        _uiState.update { it.copy(reportPreview = null) }
    }

    private fun moderationMessage(action: String): String = when (action) {
        "HIDE" -> "Content hidden"
        "RESTORE" -> "Content restored"
        "DELETE" -> "Content deleted"
        else -> "Report dismissed"
    }

    fun saveSettings(settings: PlatformSettings) {
        viewModelScope.launch {
            val result = repository.savePlatformSettings(settings)
            if (result.success) {
                _uiState.update { it.copy(settings = settings) }
                _messages.emit("Platform settings saved")
                loadAuditLogs()
            } else {
                _messages.emit(result.message)
            }
        }
    }

    fun recoverOwnerAccess() {
        viewModelScope.launch {
            val result = repository.recoverOwnerAccess()
            _messages.emit(result.message)
            if (result.success) refreshIdentity()
        }
    }

    private fun loadAuditLogs() {
        viewModelScope.launch {
            val logs = runCatching { repository.loadAuditLogs() }.getOrDefault(emptyList())
            _uiState.update { it.copy(auditLogs = logs) }
        }
    }

    // Context helper for PDF export (kept minimal)
    fun contextString(context: Context): String = context.packageName
}
