package `in`.campusone.app.ui.viewmodel

import android.content.Context
import `in`.campusone.app.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.CampusMapPlaceEntity
import `in`.campusone.app.data.local.entity.ClubEntity
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.local.entity.DirectorySuggestionEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.data.local.entity.LostFoundContactRequestEntity
import `in`.campusone.app.data.local.entity.LostFoundEntity
import `in`.campusone.app.data.local.entity.StudyResourceEntity
import `in`.campusone.app.data.local.entity.SyllabusTopicEntity
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.repository.StudyAndCampusRepository
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.EventRsvpStatus
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.CourseGradeInput
import `in`.campusone.app.domain.usecase.GpaCalculationResult
import `in`.campusone.app.domain.usecase.GpaCalculator
import `in`.campusone.app.domain.usecase.GradingScaleType
import `in`.campusone.app.domain.usecase.TargetCgpaRequirement
import `in`.campusone.app.util.StudyFileAndPdfHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StudyAndCampusUiState(
    val profile: UserProfile = UserProfile(),
    // Phase 2: Study
    val resources: List<StudyResourceEntity> = emptyList(),
    val moderationQueue: List<StudyResourceEntity> = emptyList(),
    val assignments: List<AssignmentEntity> = emptyList(),
    val nextThreeDeadlines: List<AssignmentEntity> = emptyList(),
    val exams: List<ExamEntity> = emptyList(),
    val nextUpcomingExam: ExamEntity? = null,
    val syllabusTopics: List<SyllabusTopicEntity> = emptyList(),
    val gpaScaleType: GradingScaleType = GradingScaleType.TEN_POINT_INDIAN,
    val gpaCourses: List<CourseGradeInput> = emptyList(),
    val gpaMultiplier: Double = 9.5,
    val gpaResult: GpaCalculationResult = GpaCalculator.calculateSgpaAndCgpa(currentSemesterCourses = emptyList()),
    val targetCgpaInput: Double = 8.5,
    val upcomingCreditsInput: Int = 20,
    val targetCgpaRequirement: TargetCgpaRequirement = GpaCalculator.calculateRequiredSgpaForTargetCgpa(0, 0.0, 20, 8.5),
    // Phase 3: Campus Life
    val clubs: List<ClubEntity> = emptyList(),
    val events: List<CampusEventEntity> = emptyList(),
    val lostFoundItems: List<LostFoundEntity> = emptyList(),
    val contactRequests: List<LostFoundContactRequestEntity> = emptyList(),
    val directoryContacts: List<DirectoryContactEntity> = emptyList(),
    val directorySuggestions: List<DirectorySuggestionEntity> = emptyList(),
    val campusMapPlaces: List<CampusMapPlaceEntity> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StudyAndCampusViewModel @Inject constructor(
    private val repository: StudyAndCampusRepository,
    private val prefs: UserPreferencesRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: Context
) : ViewModel() {

    private val _statusMessages = MutableSharedFlow<String>()
    val statusMessages = _statusMessages.asSharedFlow()

    private val _gpaScaleType = MutableStateFlow(GradingScaleType.TEN_POINT_INDIAN)
    private val _gpaCourses = MutableStateFlow<List<CourseGradeInput>>(emptyList())
    private val _gpaMultiplier = MutableStateFlow(9.5)
    private val _targetCgpa = MutableStateFlow(8.75)
    private val _upcomingCredits = MutableStateFlow(20)

    val uiState: StateFlow<StudyAndCampusUiState> = prefs.userProfile.flatMapLatest { profile ->
        viewModelScope.launch {
            repository.ensureStudyAndCampusSeeded(profile.sectionKey, profile.collegeId)
        }
        val studyFlows = combine(
            repository.observeResources(profile.sectionKey),
            repository.observeModerationQueue(profile.sectionKey),
            repository.observeAssignments(),
            repository.observeExams(),
            repository.observeSyllabusTopics()
        ) { resources, modQueue, assignments, exams, syllabus ->
            Quintuple(resources, modQueue, assignments, exams, syllabus)
        }

        val campusFlows1 = combine(
            repository.observeSavedGpaSemesters(),
            repository.observeClubs(profile.collegeId),
            repository.observeEvents(profile.collegeId),
            repository.observeLostFound(profile.collegeId),
            repository.observeContactRequests()
        ) { savedSems, clubs, events, lostFound, contactReqs ->
            Quintuple(savedSems, clubs, events, lostFound, contactReqs)
        }

        val campusFlows2 = combine(
            repository.observeDirectory(profile.collegeId),
            repository.observeDirectorySuggestions(profile.collegeId),
            repository.observeCampusMapPlaces(profile.collegeId)
        ) { directory, suggestions, mapPlaces ->
            Triple(directory, suggestions, mapPlaces)
        }

        val gpaInputFlows = combine(
            _gpaScaleType,
            _gpaCourses,
            _gpaMultiplier,
            _targetCgpa,
            _upcomingCredits
        ) { scale, courses, mult, targetCgpa, upCredits ->
            Quintuple(scale, courses, mult, targetCgpa, upCredits)
        }

        combine(studyFlows, campusFlows1, campusFlows2, gpaInputFlows) { studyPart, campus1, campus2, gpaInputs ->
            val scale = gpaInputs.a
            val courses = gpaInputs.b
            val mult = gpaInputs.c
            val targetCgpa = gpaInputs.d
            val upCredits = gpaInputs.e

            val gpaResult = GpaCalculator.calculateSgpaAndCgpa(
                currentSemesterNumber = profile.semester,
                currentSemesterCourses = courses,
                pastSemesters = campus1.a,
                scaleType = scale,
                percentageMultiplier = mult
            )
            val targetReq = GpaCalculator.calculateRequiredSgpaForTargetCgpa(
                completedCredits = gpaResult.totalCredits,
                currentCgpa = gpaResult.cgpa,
                upcomingSemesterCredits = upCredits,
                targetCgpa = targetCgpa,
                scaleType = scale
            )

            val now = System.currentTimeMillis()
            val pendingDeadlines = studyPart.c
                .filter { !it.isCompleted && it.isAddedToPersonalList }
                .sortedBy { it.dueDateEpochMillis }
                .take(3)
            val nextExam = studyPart.d
                .filter { it.examDateEpochMillis >= now - 86_400_000L }
                .minByOrNull { it.examDateEpochMillis }

            StudyAndCampusUiState(
                profile = profile,
                resources = studyPart.a,
                moderationQueue = studyPart.b,
                assignments = studyPart.c,
                nextThreeDeadlines = pendingDeadlines,
                exams = studyPart.d,
                nextUpcomingExam = nextExam,
                syllabusTopics = studyPart.e,
                gpaScaleType = scale,
                gpaCourses = courses,
                gpaMultiplier = mult,
                gpaResult = gpaResult,
                targetCgpaInput = targetCgpa,
                upcomingCreditsInput = upCredits,
                targetCgpaRequirement = targetReq,
                clubs = campus1.b,
                events = campus1.c,
                lostFoundItems = campus1.d,
                contactRequests = campus1.e,
                directoryContacts = campus2.first,
                directorySuggestions = campus2.second,
                campusMapPlaces = campus2.third
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudyAndCampusUiState()
    )

    // =========================================================================
    // Phase 2 Actions (Notes/PYQ, Assignments, Exams/Syllabus, GPA/PDF)
    // =========================================================================
    private var linkedRefresh: kotlinx.coroutines.Job? = null

    data class ContentLink(val kind: String, val id: String)
    private val requested = MutableStateFlow<ContentLink?>(null)
    val contentLink: StateFlow<ContentLink?> = requested
    private var expiry: kotlinx.coroutines.Job? = null

    fun consumeLink(link: ContentLink) {
        requested.compareAndSet(link, null)
    }

    fun refreshLinkedContent(type: String, id: String) {
        val link = ContentLink(type, id)
        requested.value = link
        expiry?.cancel()
        expiry = viewModelScope.launch {
            kotlinx.coroutines.delay(15000)
            consumeLink(link)
        }
        if (linkedRefresh?.isActive == true) return
        linkedRefresh = viewModelScope.launch {
            try {
                val profile = prefs.userProfile.first()
                if (profile.uid.isBlank()) return@launch
                if (type.uppercase() in setOf("EVENT", "CLUB")) {
                    if (!repository.syncCampusLife(profile.collegeId, force = true)) {
                        _statusMessages.emit(appContext.getString(`in`.campusone.app.R.string.link_sync_failed))
                    }
                } else repository.ensureStudyAndCampusSeeded(profile.sectionKey, profile.collegeId, checkNow = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _statusMessages.emit(appContext.getString(`in`.campusone.app.R.string.link_sync_failed))
            }
        }
    }

    fun uploadResource(
        subjectId: String,
        subjectName: String,
        semester: Int,
        title: String,
        category: String,
        examYear: Int,
        contentUri: String,
        fileType: String,
        showUploaderName: Boolean,
        audience: AudienceTarget? = null
    ) {
        val p = uiState.value.profile
        viewModelScope.launch {
            val result = repository.uploadStudyResourceWithProgress(
                sectionKey = p.sectionKey,
                subjectId = subjectId,
                subjectName = subjectName,
                semester = semester,
                title = title,
                category = category,
                examYear = examYear,
                contentUri = contentUri,
                fileType = fileType,
                uploaderUid = p.uid,
                uploaderName = p.name,
                showUploaderName = showUploaderName,
                audience = audience ?: if (p.role == UserRole.MODERATOR) AudienceTarget.forProfile(p) else null
            )
            if (result.isSuccess) {
                _statusMessages.emit("Upload complete & indexed offline!")
            } else {
                _statusMessages.emit(result.exceptionOrNull()?.message ?: "Upload failed")
            }
        }
    }

    fun retryUpload(id: String) = viewModelScope.launch { repository.retryFailedUpload(id) }

    suspend fun obtainViewerFile(resource: StudyResourceEntity): Pair<Int, java.io.File>? =
        repository.obtainViewerFile(resource)
    fun upvoteResource(id: String) = saveCampusAction(R.string.academic_saved) { repository.upvoteResource(id) }
    fun toggleBookmark(id: String, bookmarked: Boolean) =
        viewModelScope.launch { repository.toggleBookmarkOffline(id, bookmarked) }

    fun downloadResourceOffline(resource: StudyResourceEntity) {
        viewModelScope.launch {
            val path = try {
                repository.downloadResourceToLocalStorage(resource)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessages.emit(appContext.getString(`in`.campusone.app.R.string.material_download_failed))
                return@launch
            }
            _statusMessages.emit("Saved for offline access: ${path.substringAfterLast('/')}")
        }
    }

    fun reportResource(id: String) =
        saveCampusAction(R.string.campus_event_report_sent) { repository.reportResourceAbuse(id) }

    fun requestRole(role: UserRole, note: String) {
        viewModelScope.launch {
            repository.requestRole(role, note)
                .onSuccess { _statusMessages.emit("Role request sent for admin approval.") }
                .onFailure { _statusMessages.emit(it.message ?: "Could not send role request") }
        }
    }

    fun crHideResource(id: String, hide: Boolean) =
        viewModelScope.launch { repository.moderateHideResource(id, hide) }

    fun crDeleteResource(id: String) =
        viewModelScope.launch { repository.moderateDeleteResource(id) }

    fun crDismissReport(id: String) =
        viewModelScope.launch { repository.moderateDismissReport(id) }

    fun saveAssignment(
        id: String? = null,
        subjectId: String,
        subjectTag: String,
        title: String,
        description: String,
        priority: String,
        dueOffsetDays: Int,
        dueDateFormatted: String,
        remind1Day: Boolean,
        remind2Hours: Boolean,
        postToSection: Boolean,
        onSaved: () -> Unit = {}
    ) {
        val p = uiState.value.profile
        val dueMillis = System.currentTimeMillis() + (dueOffsetDays * 86_400_000L)
        saveCampusAction(R.string.academic_saved, onSaved) {
            repository.saveAssignment(
                id = id,
                sectionKey = p.sectionKey,
                subjectId = subjectId,
                subjectTag = subjectTag,
                title = title,
                description = description,
                priority = priority,
                dueDateEpochMillis = dueMillis,
                dueDateFormatted = dueDateFormatted,
                remind1Day = remind1Day,
                remind2Hours = remind2Hours,
                isSharedByCrOrTeacher = postToSection,
                authorName = if (postToSection) "${p.name} (${p.role.name})" else "Self"
            )
            true
        }
    }

    fun addSharedAssignmentToMyList(id: String) {
        viewModelScope.launch {
            repository.addSharedAssignmentToPersonalList(id)
            _statusMessages.emit("Added shared section assignment to your personal list!")
        }
    }

    fun toggleAssignment(id: String, completed: Boolean) =
        viewModelScope.launch { repository.toggleAssignmentCompleted(id, completed) }

    fun deleteAssignment(id: String) =
        viewModelScope.launch { repository.deleteAssignment(id) }

    fun addExam(
        subjectCode: String,
        subjectName: String,
        examTitle: String,
        examDateIso: String,
        examTime: String,
        venue: String,
        startMillis: Long,
        onSaved: () -> Unit = {}
    ) {
        val p = uiState.value.profile
        val isStaffPublisher = p.role != UserRole.STUDENT
        saveCampusAction(R.string.river_exam_saved, onSaved) {
            repository.addOrPublishExam(
                sectionKey = p.sectionKey,
                subjectId = subjectCode,
                subjectName = subjectName,
                subjectCode = subjectCode,
                examTitle = examTitle,
                examDateIso = examDateIso,
                examTimeFormatted = examTime,
                venue = venue,
                startMillis = startMillis,
                publishedByCr = isStaffPublisher
            )
            true
        }
    }

    fun addSyllabusTopic(
        subjectId: String,
        subjectName: String,
        unitNumber: Int,
        unitTitle: String,
        topicTitle: String,
        onSaved: () -> Unit = {}
    ) {
        val p = uiState.value.profile
        saveCampusAction(R.string.academic_saved, onSaved) {
            repository.addSyllabusTopic(
                sectionKey = p.sectionKey,
                subjectId = subjectId,
                subjectName = subjectName,
                unitNumber = unitNumber,
                unitTitle = unitTitle,
                topicTitle = topicTitle,
                publishedByCr = p.role != UserRole.STUDENT
            )
            true
        }
    }

    fun toggleSyllabusTopic(id: String, completed: Boolean) =
        viewModelScope.launch { repository.toggleSyllabusTopic(id, completed) }

    fun setGradingScale(scale: GradingScaleType) { _gpaScaleType.value = scale }

    fun updateCourseGradePoint(index: Int, newGradePoint: Double) {
        val maxPt = _gpaScaleType.value.maxScalePoint
        val current = _gpaCourses.value.toMutableList()
        if (index in current.indices) {
            current[index] = current[index].copy(gradePoint = newGradePoint.coerceIn(0.0, maxPt))
            _gpaCourses.value = current
        }
    }

    fun updateCourseCredits(index: Int, newCredits: Int) {
        val current = _gpaCourses.value.toMutableList()
        if (index in current.indices) {
            current[index] = current[index].copy(credits = newCredits.coerceIn(1, 10))
            _gpaCourses.value = current
        }
    }

    fun removeGpaCourse(index: Int) {
        val current = _gpaCourses.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            _gpaCourses.value = current
        }
    }

    fun addGpaCourse(code: String, name: String, credits: Int, gradePoint: Double) {
        val current = _gpaCourses.value.toMutableList()
        current.add(
            CourseGradeInput(
                id = "c_${System.currentTimeMillis()}",
                subjectCode = code.trim(),
                subjectName = name.trim(),
                credits = credits.coerceIn(1, 10),
                gradePoint = gradePoint
            )
        )
        _gpaCourses.value = current
    }

    fun updateTargetCgpa(target: Double, upcomingCredits: Int) {
        _targetCgpa.value = target
        _upcomingCredits.value = upcomingCredits.coerceAtLeast(1)
    }

    fun saveSemesterToHistory() {
        val s = uiState.value
        viewModelScope.launch {
            repository.saveCurrentSemesterGpaToHistory(
                semesterNumber = s.profile.semester,
                scaleName = s.gpaScaleType.name,
                courses = s.gpaCourses,
                sgpa = s.gpaResult.sgpa
            )
            _statusMessages.emit("Semester ${s.profile.semester} SGPA (${s.gpaResult.formattedSgpa}) saved to local history!")
        }
    }

    fun exportGpaPdf(context: Context) {
        val s = uiState.value
        viewModelScope.launch {
            val res = StudyFileAndPdfHelper.exportGpaReportToPdf(context, s.profile, s.gpaResult)
            if (res.isSuccess) {
                _statusMessages.emit("PDF exported: ${res.getOrNull()?.name}")
            } else {
                _statusMessages.emit("PDF export error: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    // =========================================================================
    // Phase 3 Actions (Clubs, 3-State Events RSVP, Privacy Lost & Found, Directory & Map)
    // =========================================================================
    private val _campusLifeLoading = MutableStateFlow(false)
    val campusLifeLoading = _campusLifeLoading.asStateFlow()
    private val _campusLifeError = MutableStateFlow(false)
    val campusLifeError = _campusLifeError.asStateFlow()

    fun refreshCampusLife(force: Boolean = false) {
        if (_campusLifeLoading.value) return
        _campusLifeLoading.value = true
        viewModelScope.launch {
            try {
                val profile = prefs.userProfile.first()
                _campusLifeError.value = !repository.syncCampusLife(profile.collegeId, force)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { _campusLifeError.value = true }
            finally { _campusLifeLoading.value = false }
        }
    }

    fun toggleFollowClub(clubId: String, follow: Boolean) {
        viewModelScope.launch {
            val ok = try { repository.toggleFollowClub(clubId, follow) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { false }
            _statusMessages.emit(appContext.getString(if (!ok) `in`.campusone.app.R.string.campus_mutation_failed
                else if (follow) `in`.campusone.app.R.string.following_club else `in`.campusone.app.R.string.follow_club))
        }
    }

    fun createOrProposeClub(
        name: String,
        logoEmoji: String,
        description: String,
        category: String,
        email: String,
        socialLink: String
    ) {
        val p = uiState.value.profile
        val isAutoApproved = p.role == UserRole.MODERATOR || p.role == UserRole.ADMIN
        viewModelScope.launch {
            val res = repository.createOrProposeClub(
                collegeId = p.collegeId,
                name = name,
                logoEmoji = logoEmoji,
                description = description,
                category = category,
                email = email,
                socialLink = socialLink,
                creatorUid = p.uid,
                creatorName = p.name,
                isAutoApproved = isAutoApproved
            )
            if (res.isSuccess) {
                _statusMessages.emit(
                    if (isAutoApproved) "Club published!"
                    else "Club submitted for Moderator approval."
                )
            } else {
                _statusMessages.emit(res.exceptionOrNull()?.message ?: "Could not create club")
            }
        }
    }

    fun updateClubPage(clubId: String, description: String, email: String, socialLink: String) {
        viewModelScope.launch {
            repository.updateClubPage(clubId, description, email, socialLink)
            _statusMessages.emit("Club page updated!")
        }
    }

    fun approveClub(clubId: String) {
        viewModelScope.launch {
            val synced = repository.approveClub(clubId)
            _statusMessages.emit(
                if (synced) "Club approved and now public!"
                else "Club approved on this device; server sync failed."
            )
        }
    }

    fun updateEventRsvp(eventId: String, newStatus: EventRsvpStatus) {
        viewModelScope.launch {
            val ok = try { repository.updateEventRsvp(eventId, newStatus) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { false }
            if (!ok) _statusMessages.emit(appContext.getString(`in`.campusone.app.R.string.campus_mutation_failed))
        }
    }

    fun createClubEvent(
        clubId: String,
        clubName: String,
        category: String,
        title: String,
        description: String,
        venue: String,
        dateFormatted: String,
        daysFromNow: Int
    ) {
        val p = uiState.value.profile
        val isAutoApproved = p.role == UserRole.CR ||
            p.role == UserRole.MODERATOR ||
            p.role == UserRole.ADMIN
        viewModelScope.launch {
            val res = repository.createClubEvent(
                collegeId = p.collegeId,
                clubId = clubId,
                clubName = clubName,
                category = category,
                title = title,
                description = description,
                venue = venue,
                dateFormatted = dateFormatted,
                daysFromNow = daysFromNow,
                isAutoApproved = isAutoApproved
            )
            if (res.isSuccess) {
                _statusMessages.emit(
                    if (isAutoApproved) "Event saved."
                    else "Event submitted for Moderator approval."
                )
            } else {
                _statusMessages.emit(res.exceptionOrNull()?.message ?: "Rate limit active")
            }
        }
    }

    fun approveEvent(eventId: String) {
        viewModelScope.launch {
            val synced = repository.approveEvent(eventId)
            _statusMessages.emit(
                if (synced) "Event approved & published to campus feed!"
                else "Event approved on this device; server sync failed."
            )
        }
    }

    fun reportEvent(eventId: String) {
        viewModelScope.launch {
            val ok = repository.reportEvent(eventId)
            _statusMessages.emit(appContext.getString(if (ok) `in`.campusone.app.R.string.campus_event_report_sent
                else `in`.campusone.app.R.string.campus_mutation_failed))
        }
    }

    private val _savingCampusAction = MutableStateFlow(false)
    val savingCampusAction = _savingCampusAction.asStateFlow()
    private val _campusActionFailed = MutableStateFlow(false)
    val campusActionFailed = _campusActionFailed.asStateFlow()

    private fun saveCampusAction(
        success: Int,
        onSaved: () -> Unit = {},
        operation: suspend () -> Boolean
    ) {
        if (!_savingCampusAction.compareAndSet(false, true)) return
        _campusActionFailed.value = false
        viewModelScope.launch {
            val saved = try {
                operation()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            } finally {
                _savingCampusAction.value = false
            }
            _campusActionFailed.value = !saved
            if (saved) onSaved()
            _statusMessages.emit(appContext.getString(if (saved) success else R.string.campus_mutation_failed))
        }
    }

    fun addLostFound(
        type: String,
        category: String,
        title: String,
        desc: String,
        location: String,
        preferredContactMethod: String,
        photoUri: String? = null,
        onSaved: () -> Unit = {}
    ) {
        val p = uiState.value.profile
        saveCampusAction(R.string.lf_posted, onSaved) {
            repository.addLostFoundItem(
                collegeId = p.collegeId,
                type = type,
                category = category,
                itemTitle = title,
                description = desc,
                location = location,
                posterUid = p.uid,
                posterName = p.name,
                preferredContactMethod = preferredContactMethod,
                photoUri = photoUri
            ).isSuccess
        }
    }

    fun sendClaimRequest(item: LostFoundEntity, message: String, onSaved: () -> Unit = {}) {
        val p = uiState.value.profile
        saveCampusAction(R.string.lf_sent, onSaved) {
            repository.sendLostFoundClaimRequest(item, p.uid, p.name, message).isSuccess
        }
    }

    fun respondToClaimRequest(request: LostFoundContactRequestEntity, accept: Boolean) =
        saveCampusAction(if (accept) R.string.lf_shared else R.string.lf_ignored) {
            repository.respondToContactRequest(request, accept)
        }

    fun resolveLostFound(id: String) =
        saveCampusAction(R.string.campus_badge_resolved) { repository.markLostFoundResolved(id) }

    fun reportLostFound(id: String) =
        saveCampusAction(R.string.campus_event_report_sent) { repository.reportLostFound(id) }

    fun hideLostFoundByCr(id: String) =
        viewModelScope.launch { repository.hideLostFoundByCr(id) }

    fun submitDirectoryCorrection(contactId: String, contactName: String, proposedChange: String, onSaved: () -> Unit = {}) {
        val p = uiState.value.profile
        saveCampusAction(R.string.directory_sent, onSaved) {
            repository.submitDirectorySuggestion(
                collegeId = p.collegeId,
                contactId = contactId,
                contactName = contactName,
                suggesterUid = p.uid,
                suggesterName = p.name,
                proposedChange = proposedChange
            )
        }
    }

    fun resolveDirectorySuggestion(id: String, approve: Boolean) {
        saveCampusAction(R.string.directory_review_saved) {
            repository.resolveDirectorySuggestion(id, approve)
        }
    }
}

private data class Quintuple<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
