package `in`.campusone.app.data.repository

import android.content.Context
import android.content.ContentResolver
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.campusone.app.data.local.dao.AttendanceDao
import `in`.campusone.app.data.local.dao.CampusLifeDao
import `in`.campusone.app.data.local.dao.StudyDao
import `in`.campusone.app.data.local.dao.TimetableDao
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.CampusMapPlaceEntity
import `in`.campusone.app.data.local.entity.ClubEntity
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.local.entity.DirectorySuggestionEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.data.local.entity.GpaSemesterEntity
import `in`.campusone.app.data.local.entity.LostFoundContactRequestEntity
import `in`.campusone.app.data.local.entity.LostFoundEntity
import `in`.campusone.app.data.local.entity.StudyResourceEntity
import `in`.campusone.app.data.local.entity.SyllabusTopicEntity
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.EventRsvpStatus
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.CampusLifeEngine
import `in`.campusone.app.domain.usecase.CourseGradeInput
import `in`.campusone.app.domain.usecase.SemesterGpaRecord
import `in`.campusone.app.util.StudyFileAndPdfHelper
import `in`.campusone.app.util.security.SecurityUtils
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.data.remote.FileStore
import `in`.campusone.app.data.remote.StorageBuckets
import `in`.campusone.app.data.remote.SupabaseClient
import `in`.campusone.app.data.remote.SupabaseSyncRepository
import `in`.campusone.app.data.sync.SyncPolicy
import `in`.campusone.app.data.sync.SyncStateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import `in`.campusone.app.R

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Singleton
class StudyAndCampusRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val studyDao: StudyDao,
    private val campusLifeDao: CampusLifeDao,
    private val attendanceDao: AttendanceDao,
    private val timetableDao: TimetableDao,
    private val prefs: UserPreferencesRepository,
    private val supabaseClient: SupabaseClient,
    private val supabaseSync: SupabaseSyncRepository,
    private val authManager: AuthManager,
    private val fileStore: FileStore,
    private val syncStateStore: SyncStateStore
) {
    private val campusLifeMutex = Mutex()
    private var lastCampusLifeRefresh: Pair<String, Long>? = null
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Rate-limiting guard (minimum 10 seconds between user-created posts to prevent spam)
    private var lastUserPostMillis: Long = 0L

    fun checkRateLimit(nowMillis: Long = System.currentTimeMillis()): Result<Unit> {
        val elapsed = nowMillis - lastUserPostMillis
        return if (elapsed < 10_000L && lastUserPostMillis > 0L) {
            val waitSec = ((10_000L - elapsed) / 1000L).coerceAtLeast(1L)
            Result.failure(IllegalStateException("Rate limit active: Please wait ${waitSec}s before posting again."))
        } else {
            lastUserPostMillis = nowMillis
            Result.success(Unit)
        }
    }

    suspend fun requestRole(role: UserRole, note: String): Result<Unit> {
        val profile = prefs.userProfile.first()
        val uid = authManager.currentUserId()
            ?: return Result.failure(IllegalStateException("Sign in to send a role request"))
        if (role == UserRole.STUDENT || role == UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Choose a staff role"))
        }
        val ok = supabaseSync.submitRoleRequest(uid, profile.email, role.name, note)
        return if (ok) Result.success(Unit)
        else Result.failure(IllegalStateException("Could not send role request"))
    }

    suspend fun ensureStudyAndCampusSeeded(
        sectionKey: String,
        collegeId: String = "hnbgu",
        forceRefresh: Boolean = false,
        checkNow: Boolean = false
    ) {
        val profile = prefs.userProfile.first()
        // Local bootstrap is allowed for every role; scope checks guard moderator
        // writes only (see SecurityUtils.requireScopeMatch at write call sites).
        if (profile.role == UserRole.MODERATOR || profile.role == UserRole.ADMIN) {
            SecurityUtils.requireScopeMatch(
                moderatorScope = profile.moderatorScope,
                targetScope = profile.courseId,
                role = profile.role
            ).getOrElse { }
        }

        // Curated official HNBGU directory is available offline on every fresh install.
        if (collegeId == "hnbgu") seedOfficialDirectory(collegeId)

        // Sync from Supabase if user is signed in (permanent backend).
        // Gated: persisted check interval -> fingerprint RPC -> 24 h safety net.
        val studyGateKey = authManager.currentUserId()?.let { "study:$it:$sectionKey:$collegeId" }
        val studyGate = if (supabaseSync.isSyncedEnabled() && studyGateKey != null) {
            evaluateStudySyncGate(studyGateKey, sectionKey, collegeId, forceRefresh, checkNow)
        } else {
            null
        }
        if (studyGate != null && studyGate.shouldDownload) {
            // Snapshot local user state before remote upserts so completion,
            // bookmarks and offline files are not reset by a sync.
            val localAssignments = studyDao.getAllAssignmentsSnapshot().associateBy { it.id }
            val localSyllabus = studyDao.getAllSyllabusSnapshot().associateBy { it.id }
            val localResources = studyDao.getAllResourcesSnapshot().associateBy { it.id }
            val localLostFound = campusLifeDao.getAllLostFoundSnapshot().associateBy { it.id }
            val failuresBefore = supabaseSync.downloadFailureCount()
            val remoteExams = supabaseSync.downloadExams(sectionKey)
                .distinctBy { it["id"] }
                .filter { map ->
                    val audience = AudienceTarget.fromRemote(map["audience"])
                    if (audience?.isValid() == true) audience.matches(profile)
                    else (map["section_key"] as? String) in setOf(sectionKey, "global")
                }
            if (remoteExams.isNotEmpty()) {
                studyDao.upsertExams(remoteExams.mapNotNull { map ->
                    val date = (map["exam_date_epoch_millis"] as? Number)?.toLong()?.takeIf { it > 0 }
                        ?: return@mapNotNull null
                    ExamEntity(
                        id = map["id"] as? String ?: "exam_${System.currentTimeMillis()}",
                        sectionKey = sectionKey,
                        subjectId = map["subject_id"] as? String ?: "",
                        subjectName = map["subject_name"] as? String ?: "",
                        subjectCode = map["subject_code"] as? String ?: "",
                        examTitle = map["exam_title"] as? String ?: "",
                        examDateEpochMillis = date,
                        examDateIso = map["exam_date_iso"] as? String ?: "",
                        examTimeFormatted = map["exam_time_formatted"] as? String ?: "",
                        examDateFormatted = map["exam_date_formatted"] as? String ?: "",
                        roomOrCenter = map["room_or_center"] as? String ?: "",
                        reminderEnabled = map["reminder_enabled"] as? Boolean ?: true,
                        publishedByCrOrTeacher = map["published_by_cr_or_teacher"] as? Boolean ?: true,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                })
            }
            val remoteSyllabus = supabaseSync.downloadSyllabusTopics(sectionKey)
                .distinctBy { it["id"] }
                .filter { map ->
                    val audience = AudienceTarget.fromRemote(map["audience"])
                    if (audience?.isValid() == true) audience.matches(profile)
                    else (map["section_key"] as? String) in setOf(sectionKey, "global")
                }
            if (remoteSyllabus.isNotEmpty()) {
                studyDao.upsertSyllabusTopics(remoteSyllabus.map { map ->
                    val id = map["id"] as? String ?: "syllabus_${System.currentTimeMillis()}"
                    SyllabusTopicEntity(
                        id = id,
                        sectionKey = sectionKey,
                        subjectId = map["subject_id"] as? String ?: "",
                        subjectName = map["subject_name"] as? String ?: "",
                        unitNumber = (map["unit_number"] as? Number)?.toInt() ?: 1,
                        unitTitle = map["unit_title"] as? String ?: "Unit ${map["unit_number"] ?: 1}",
                        topicTitle = map["topic_title"] as? String ?: "",
                        isCompleted = localSyllabus[id]?.isCompleted ?: false,
                        publishedByCrOrTeacher = map["is_official"] as? Boolean ?: true,
                        updatedAtMillis = (map["updated_at"] as? Number)?.toLong() ?: System.currentTimeMillis()
                    )
                })
            }

            val remoteResources = (supabaseSync.downloadStudyResources(sectionKey) +
                supabaseSync.downloadStudyResources("global"))
                .distinctBy { it["id"] }
                .filter { map ->
                    val audience = AudienceTarget.fromRemote(map["audience"])
                    if (audience?.isValid() == true) audience.matches(profile)
                    else {
                        val remoteSection = map["section_key"] as? String
                        remoteSection == "global" || remoteSection == sectionKey
                    }
                }
            if (remoteResources.isNotEmpty()) {
                studyDao.upsertResources(remoteResources.map { map ->
                    val id = map["id"] as? String ?: "res_${System.currentTimeMillis()}"
                    val local = localResources[id]
                    StudyResourceEntity(
                        id = id,
                        sectionKey = sectionKey,
                        subjectId = map["subject_id"] as? String ?: "",
                        subjectName = map["subject_name"] as? String ?: "",
                        semester = (map["semester"] as? Number)?.toInt() ?: 1,
                        title = map["title"] as? String ?: "",
                        category = map["category"] as? String ?: "NOTES",
                        examYear = (map["exam_year"] as? Number)?.toInt() ?: 2025,
                        fileUrl = map["file_url"] as? String ?: "",
                        fileHash = map["file_hash"] as? String ?: "",
                        localFilePath = local?.localFilePath,
                        fileType = map["file_type"] as? String ?: "PDF",
                        fileSizeBytes = (map["file_size_bytes"] as? Number)?.toLong() ?: 0L,
                        uploaderUid = map["uploader_uid"] as? String ?: "",
                        uploaderName = map["uploader_name"] as? String ?: "Student",
                        showUploaderName = map["show_uploader_name"] as? Boolean ?: true,
                        upvotes = (map["vote_total"] as? Number)?.toInt() ?: 0,
                        isUpvotedByMe = map["voted_by_me"] == true,
                        isBookmarkedOffline = local?.isBookmarkedOffline ?: false,
                        reportCount = (map["report_count"] as? Number)?.toInt() ?: 0,
                        isFlagged = map["is_flagged"] as? Boolean ?: false,
                        isHidden = map["is_hidden"] as? Boolean ?: false,
                        isPinned = map["is_pinned"] as? Boolean ?: false,
                        isApprovedByCr = map["is_approved_by_cr"] as? Boolean ?: true,
                        uploadStatus = map["upload_status"] as? String ?: "PUBLISHED",
                        createdAtMillis = (map["created_at"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                        updatedAtMillis = System.currentTimeMillis(),
                        audienceJson = AudienceTarget.fromRemote(map["audience"])?.toJson()
                    )
                })
            }
            val campusLifeSynced = syncCampusLife(collegeId, force = forceRefresh)
            val remoteDirectory = supabaseSync.downloadDirectory(collegeId)
                .distinctBy { it["id"] }
            if (remoteDirectory.isNotEmpty()) {
                val localDirectory = campusLifeDao.observeDirectory(collegeId).first()
                    .associateBy { it.id }
                campusLifeDao.upsertDirectory(remoteDirectory.mapNotNull { row ->
                    val id = row["id"] as? String ?: return@mapNotNull null
                    val local = localDirectory[id]
                    val role = row.textOrNull("role")
                    DirectoryContactEntity(
                        id = id,
                        collegeId = row.textOrNull("college_id") ?: collegeId,
                        category = row.textOrNull("category") ?: local?.category ?: "FACULTY",
                        department = row.textOrNull("department")
                            ?: local?.department?.takeIf { it.isNotBlank() }
                            ?: role
                            ?: "",
                        name = row.textOrNull("name")
                            ?: local?.name?.takeIf { it.isNotBlank() }
                            ?: "",
                        designation = row.textOrNull("designation")
                            ?: local?.designation?.takeIf { it.isNotBlank() }
                            ?: role
                            ?: "",
                        phone = row.textOrNull("phone")
                            ?: local?.phone?.takeIf { it.isNotBlank() }
                            ?: "",
                        email = row.textOrNull("email")
                            ?: local?.email?.takeIf { it.isNotBlank() }
                            ?: "",
                        officeLocation = row.textOrNull("location")
                            ?: local?.officeLocation?.takeIf { it.isNotBlank() }
                            ?: "",
                        officeHours = row.textOrNull("office_hours")
                            ?: local?.officeHours?.takeIf { it.isNotBlank() }
                            ?: "",
                        isEmergencyOrImportant = row["is_emergency_or_important"] as? Boolean
                            ?: local?.isEmergencyOrImportant
                            ?: false
                    )
                })
            }
            val remoteLostFound = supabaseClient.from("lost_found_items")
                .select("*")
                .eq("college_id", collegeId)
                .order("created_at", ascending = false)
                .limit(1000)
                .execute()
            if (remoteLostFound.isSuccess) {
                val lostFoundRows = remoteLostFound.data as? List<Map<String, Any>> ?: emptyList()
                val syncedLostFound = lostFoundRows.mapNotNull { row ->
                    val itemId = row["id"] as? String ?: return@mapNotNull null
                    val createdAt = (row["created_at"] as? Number)?.toLong() ?: System.currentTimeMillis()
                    val resolved = row["is_resolved"] as? Boolean ?: false
                    val local = localLostFound[itemId]
                    LostFoundEntity(
                        id = itemId,
                        collegeId = row["college_id"] as? String ?: collegeId,
                        type = row["type"] as? String ?: "LOST",
                        category = row["category"] as? String ?: "OTHER",
                        itemTitle = row["title"] as? String ?: "",
                        description = row["description"] as? String ?: "",
                        photoUri = (row["photo_url"] as? String)?.takeIf { it.isNotBlank() } ?: local?.photoUri,
                        location = row["location"] as? String ?: "",
                        dateFormatted = local?.dateFormatted ?: "Posted recently",
                        posterUid = row["poster_uid"] as? String ?: "",
                        posterName = row["poster_name"] as? String ?: "Campus member",
                        preferredContactMethod = "",
                        status = if (resolved) "RESOLVED" else "OPEN",
                        isResolved = resolved,
                        isArchived = local?.isArchived ?: false,
                        isHidden = row["is_hidden"] as? Boolean ?: false,
                        reportCount = (row["report_count"] as? Number)?.toInt() ?: 0,
                        isFlagged = local?.isFlagged ?: false,
                        createdAtMillis = createdAt
                    )
                }
                // Remove locally cached rows that were deleted or hidden remotely.
                // On a failed request, keep the cache intact and retry next sync.
                campusLifeDao.replaceLostFoundForCollege(collegeId, syncedLostFound)
            }

            val remoteContactRequests = supabaseSync.downloadLostFoundContactRequests()
            if (remoteContactRequests.isNotEmpty()) {
                campusLifeDao.upsertContactRequests(remoteContactRequests.mapNotNull { row ->
                    val id = row["id"] as? String ?: return@mapNotNull null
                    val itemId = row["item_id"] as? String ?: return@mapNotNull null
                    val localItem = localLostFound[itemId]
                    LostFoundContactRequestEntity(
                        id = id,
                        itemId = itemId,
                        itemTitle = row["item_title"] as? String ?: localItem?.itemTitle.orEmpty(),
                        posterUid = row["poster_uid"] as? String ?: localItem?.posterUid.orEmpty(),
                        requesterUid = row["requester_uid"] as? String ?: "",
                        requesterName = row["requester_name"] as? String ?: "",
                        message = row["message"] as? String ?: "",
                        status = row["status"] as? String ?: "PENDING",
                        revealedContactInfo = row["revealed_contact_info"] as? String,
                        createdAtMillis = (row["created_at"] as? Number)?.toLong()
                            ?: System.currentTimeMillis()
                    )
                })
            }

            val remoteAssignments = supabaseSync.downloadAssignments(sectionKey)
                .distinctBy { it["id"] }
                .filter { map ->
                    val audience = AudienceTarget.fromRemote(map["audience"])
                    if (audience?.isValid() == true) audience.matches(profile)
                    else {
                        val remoteSection = map["section_key"] as? String
                        remoteSection == "global" || remoteSection == sectionKey
                    }
                }
            if (remoteAssignments.isNotEmpty()) {
                studyDao.upsertAssignments(remoteAssignments.mapNotNull { map ->
                    val date = (map["due_date_epoch_millis"] as? Number)?.toLong()?.takeIf { it > 0 }
                        ?: return@mapNotNull null
                    val id = map["id"] as? String ?: "assign_${System.currentTimeMillis()}"
                    val local = localAssignments[id]
                    AssignmentEntity(
                        id = id,
                        sectionKey = sectionKey,
                        subjectId = map["subject_id"] as? String ?: "",
                        subjectTag = map["subject_tag"] as? String ?: "",
                        title = map["title"] as? String ?: "",
                        description = map["description"] as? String ?: "",
                        priority = map["priority"] as? String ?: "MEDIUM",
                        dueDateEpochMillis = date,
                        dueDateFormatted = map["due_date_formatted"] as? String ?: "",
                        reminderEnabled = local?.reminderEnabled ?: (map["reminder_enabled"] as? Boolean ?: true),
                        remind1DayBefore = map["remind_1_day_before"] as? Boolean ?: true,
                        remind2HoursBefore = map["remind_2_hours_before"] as? Boolean ?: true,
                        isCompleted = local?.isCompleted ?: (map["is_completed"] as? Boolean ?: false),
                        isSharedByCrOrTeacher = map["is_shared_by_cr_or_teacher"] as? Boolean ?: false,
                        isAddedToPersonalList = local?.isAddedToPersonalList
                            ?: (map["is_added_to_personal_list"] as? Boolean ?: true),
                        sharedSourceId = map["shared_source_id"] as? String?,
                        authorName = map["author_name"] as? String ?: "Self",
                        isSynced = map["is_synced"] as? Boolean ?: false,
                        createdAtMillis = local?.createdAtMillis ?: System.currentTimeMillis(),
                        updatedAtMillis = System.currentTimeMillis(),
                        audienceJson = AudienceTarget.fromRemote(map["audience"])?.toJson()
                    )
                })
            }

            // Remove rows deleted on another device, including while this device
            // was offline. Delete triggers write the tombstone server-side.
            supabaseSync.downloadDeletedContentTombstones(sectionKey, collegeId).forEach { marker ->
                val id = marker["target_id"] as? String ?: return@forEach
                when ((marker["target_type"] as? String)?.uppercase()) {
                    "ASSIGNMENT" -> studyDao.deleteAssignment(id)
                    "EXAM" -> studyDao.deleteExam(id)
                    "SYLLABUS_TOPIC" -> studyDao.deleteSyllabusTopic(id)
                    "SUBJECT" -> attendanceDao.deleteSubject(id)
                    "RESOURCE" -> studyDao.deleteResourceByCr(id)
                    "CLUB" -> campusLifeDao.deleteClub(id)
                    "EVENT" -> campusLifeDao.deleteEvent(id)
                    "DIRECTORY_CONTACT" -> campusLifeDao.deleteDirectoryContacts(listOf(id))
                    "LOST_FOUND" -> campusLifeDao.deleteLostFoundById(id)
                    "TIMETABLE_SLOT" -> timetableDao.deleteSlot(id)
                }
            }

            // Record success only if no download failed (the helpers return an
            // empty list on failure, which must not look like "nothing changed").
            if (supabaseSync.downloadFailureCount() == failuresBefore && remoteLostFound.isSuccess && campusLifeSynced) {
                syncStateStore.markFullSync(studyGate.key, studyGate.fingerprint)
            }
        }

        // No hardcoded demo content: the app starts empty and is populated from
        // Supabase (admin-published data) and user-created records.
        val cutoff = System.currentTimeMillis() - CampusLifeEngine.AUTO_ARCHIVE_WINDOW_MILLIS
        campusLifeDao.autoArchiveOldLostFound(cutoff)
    }

    private data class StudySyncGate(
        val key: String,
        val shouldDownload: Boolean,
        val fingerprint: String?
    )

    private suspend fun evaluateStudySyncGate(
        key: String,
        sectionKey: String,
        collegeId: String,
        forceRefresh: Boolean,
        checkNow: Boolean
    ): StudySyncGate {
        val now = System.currentTimeMillis()
        if (!checkNow && !forceRefresh && SyncPolicy.withinCheckInterval(now, syncStateStore.lastCheckAt(key))) {
            return StudySyncGate(key, shouldDownload = false, fingerprint = null)
        }
        runCatching { authManager.ensureFreshToken() }
        val fingerprint = SyncPolicy.fingerprintOf(
            supabaseSync.fetchSyncFingerprint(sectionKey, collegeId),
            SyncPolicy.STUDY_FINGERPRINT_KEYS
        )
        val action = SyncPolicy.decide(
            now = now,
            lastFullAt = syncStateStore.lastFullAt(key),
            storedFingerprint = syncStateStore.fingerprint(key),
            serverFingerprint = fingerprint,
            force = forceRefresh
        )
        if (action == SyncPolicy.Action.SKIP) {
            syncStateStore.markChecked(key, now)
            return StudySyncGate(key, shouldDownload = false, fingerprint = fingerprint)
        }
        return StudySyncGate(key, shouldDownload = true, fingerprint = fingerprint)
    }

    private suspend fun seedOfficialDirectory(collegeId: String) {
        // Remove retired seed records from Room on existing installs as well as fresh installs.
        campusLifeDao.deleteDirectoryContacts(
            listOf(
                "official_hnbgu_bgr_director",
                "official_hnbgu_srt_director",
                "campus_bgr",
                "campus_srt"
            )
        )
        val existingIds = campusLifeDao.observeDirectory(collegeId).first().map { it.id }.toSet()
        val missing = HnbguDirectorySeed.contacts(collegeId).filter { it.id !in existingIds }
        if (missing.isNotEmpty()) campusLifeDao.upsertDirectory(missing)
    }

    // =========================================================================
    // Phase 2 Repository Methods (Kept 100% Working)
    // =========================================================================
    fun observeResources(sectionKey: String): Flow<List<StudyResourceEntity>> =
        studyDao.observeVisibleResources(sectionKey)

    fun observeModerationQueue(sectionKey: String): Flow<List<StudyResourceEntity>> =
        studyDao.observeModerationQueueForCr(sectionKey)

    suspend fun uploadStudyResourceWithProgress(
        sectionKey: String,
        subjectId: String,
        subjectName: String,
        semester: Int,
        title: String,
        category: String,
        examYear: Int,
        contentUri: String,
        fileType: String,
        uploaderUid: String,
        uploaderName: String,
        showUploaderName: Boolean,
        audience: AudienceTarget? = null
    ): Result<Unit> {
        val publisher = prefs.userProfile.first()
        if (publisher.role == UserRole.STUDENT || publisher.uid != uploaderUid) {
            return Result.failure(IllegalStateException("Publisher access required"))
        }
        val targetAudience = audience?.takeIf { it.isValid() } ?: when (publisher.role) {
            UserRole.ADMIN -> AudienceTarget(isEntireUniversity = true)
            else -> AudienceTarget.forProfile(publisher)
        }
        if (publisher.role == UserRole.MODERATOR) {
            val target = audience ?: AudienceTarget.forProfile(publisher)
            if (!target.canBePublishedBy(publisher)) {
                return Result.failure(IllegalArgumentException("Only approved Moderators can upload resources, and the selected HNBGU audience must be valid."))
            }
        }
        checkRateLimit().getOrThrow()
        val resId = "res_${System.currentTimeMillis()}"
        val initialEntity = StudyResourceEntity(
            id = resId,
            sectionKey = sectionKey,
            subjectId = subjectId,
            subjectName = subjectName,
            semester = semester,
            title = title.trim(),
            category = category,
            examYear = examYear,
            fileUrl = contentUri.trim(),
            fileType = fileType,
            fileSizeBytes = 0L,
            uploaderUid = uploaderUid,
            uploaderName = uploaderName,
            showUploaderName = showUploaderName,
            audienceJson = targetAudience.toJson(),
            uploadStatus = "UPLOADING",
            uploadProgressPct = 5
        )
        studyDao.upsertResources(listOf(initialEntity))
        return try {
            val bytes = readContentBytes(context.contentResolver, contentUri).getOrThrow()
            StudyFileAndPdfHelper.validateFileSize(bytes.size.toLong()).getOrThrow()
            val hash = sha256Hex(bytes)
            val remoteUrl = obtainRemoteFileUrl(resId, hash, bytes, fileType)
            studyDao.finishResourceUpload(resId, remoteUrl, hash, bytes.size.toLong(), "COMPLETED", 100)
            val saved = studyDao.getResourceById(resId) ?: initialEntity
            if (supabaseSync.isSyncedEnabled() && remoteUrl.startsWith("http")) {
                val isAdmin = publisher.role == UserRole.ADMIN
                // Targeted Moderator resources must enter the shared feed so every
                // selected semester/section can retrieve and audience-filter them.
                val syncSectionKey = if (isAdmin || (publisher.role == UserRole.MODERATOR)) "global" else sectionKey
                val published = supabaseSync.uploadStudyResources(
                    syncSectionKey,
                    listOf(studyResourceSyncMap(saved, syncSectionKey))
                )
                check(published) { "Study material could not be published" }
                if (saved.isApprovedByCr && isAdmin) {
                    supabaseSync.sendPushNotification(
                        title = context.getString(R.string.notif_new_study_material, saved.title),
                        body = "${saved.subjectName} • ${saved.category}",
                        category = "study_material",
                        targetType = "STUDY_MATERIAL",
                        targetId = saved.id,
                        sectionKey = syncSectionKey
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            studyDao.markResourceUploadFailed(resId)
            Result.failure(e)
        }
    }

    private suspend fun obtainRemoteFileUrl(
        resId: String,
        hash: String,
        bytes: ByteArray,
        fileType: String
    ): String {
        val existing = studyDao.findResourceByHash(hash)
        if (existing != null && existing.uploaderUid == prefs.userProfile.first().uid && existing.fileUrl.startsWith("http")) {
            return existing.fileUrl
        }
        val ext = if (fileType == "IMAGE") "jpg" else "pdf"
        val contentType = if (fileType == "IMAGE") "image/jpeg" else "application/pdf"
        return fileStore.upload(
            bucket = StorageBuckets.STUDY_RESOURCES,
            path = "resources/$hash.$ext",
            bytes = bytes,
            contentType = contentType
        ) { pct ->
            studyDao.updateUploadProgress(resId, "UPLOADING", pct.coerceIn(5, 95))
        }.getOrThrow()
    }

    suspend fun retryFailedUpload(id: String) {
        val resource = studyDao.getResourceById(id) ?: return
        if (!resource.fileUrl.startsWith("content://")) return
        studyDao.deleteResourceByCr(id)
        uploadStudyResourceWithProgress(
            sectionKey = resource.sectionKey,
            subjectId = resource.subjectId,
            subjectName = resource.subjectName,
            semester = resource.semester,
            title = resource.title,
            category = resource.category,
            examYear = resource.examYear,
            contentUri = resource.fileUrl,
            fileType = resource.fileType,
            uploaderUid = resource.uploaderUid,
            uploaderName = resource.uploaderName,
            showUploaderName = resource.showUploaderName,
            audience = AudienceTarget.fromJson(resource.audienceJson)
        )
    }

    suspend fun toggleBookmarkOffline(id: String, bookmarked: Boolean) =
        studyDao.setResourceBookmark(id, bookmarked)

    suspend fun downloadResourceToLocalStorage(resource: StudyResourceEntity): String {
        val offlineDir = File(context.filesDir, "offline_study_vault").apply { mkdirs() }
        val ext = if (resource.fileType == "PDF") "pdf" else "jpg"
        val targetFile = File(offlineDir, "${resource.id}.$ext")
        if (!targetFile.exists() || targetFile.length() == 0L) {
            val bytes = resolveResourceBytes(resource)
            if (bytes != null) {
                withContext(Dispatchers.IO) { targetFile.writeBytes(bytes) }
            } else {
                throw IllegalStateException("File source unavailable")
            }
        }
        studyDao.setResourceLocalPath(resource.id, targetFile.absolutePath)
        return targetFile.absolutePath
    }

    suspend fun obtainViewerFile(resource: StudyResourceEntity): Pair<Int, File>? = withContext(Dispatchers.IO) {
        runCatching {
            val file = when {
                resource.localFilePath != null && File(resource.localFilePath).exists() -> File(resource.localFilePath)
                resource.fileUrl.startsWith("http") || resource.fileUrl.startsWith("content://") ->
                    resourceFileForViewing(resource)
                else -> null
            } ?: return@runCatching null
            if (resource.fileType == "PDF") {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer -> Pair(renderer.pageCount, file) }
                }
            } else {
                Pair(1, file)
            }
        }.getOrNull()
    }

    private suspend fun resourceFileForViewing(resource: StudyResourceEntity): File {
        val cacheDir = File(context.cacheDir, "study_view_cache").apply { mkdirs() }
        val ext = if (resource.fileType == "PDF") "pdf" else "jpg"
        val suffix = resource.fileHash.take(8).ifBlank { "raw" }
        val cached = File(cacheDir, "${resource.id}.$suffix.$ext")
        if (!cached.exists() || cached.length() == 0L) {
            val bytes = resolveResourceBytes(resource)
                ?: throw IllegalStateException("File source unavailable")
            cached.writeBytes(bytes)
        }
        return cached
    }

    private suspend fun resolveResourceBytes(resource: StudyResourceEntity): ByteArray? {
        return when {
            resource.fileUrl.startsWith("http") ->
                fileStore.download(resource.fileUrl).getOrThrow().also { bytes ->
                    if (resource.fileHash.isNotBlank()) {
                        check(sha256Hex(bytes) == resource.fileHash) { "Study file checksum mismatch" }
                    }
                }
            resource.fileUrl.startsWith("content://") ->
                readContentBytes(context.contentResolver, resource.fileUrl).getOrThrow()
            resource.localFilePath != null && File(resource.localFilePath).exists() ->
                File(resource.localFilePath).readBytes()
            else -> null
        }
    }

    private suspend fun readContentBytes(resolver: ContentResolver, uriString: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                resolver.openInputStream(Uri.parse(uriString))?.use { it.readBytes() }
                    ?: throw IllegalStateException("Selected file could not be read")
            }
        }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun studyResourceSyncMap(
        r: StudyResourceEntity,
        sectionKeyOverride: String? = null
    ): Map<String, Any> {
        val values = mutableMapOf<String, Any>(
            "id" to r.id,
            "section_key" to (sectionKeyOverride ?: r.sectionKey),
            "subject_id" to r.subjectId,
            "subject_name" to r.subjectName,
            "semester" to r.semester,
            "title" to r.title,
            "category" to r.category,
            "exam_year" to r.examYear,
            "file_url" to r.fileUrl,
            "file_type" to r.fileType,
            "file_size_bytes" to r.fileSizeBytes,
            "file_hash" to r.fileHash,
            "uploader_uid" to r.uploaderUid,
            "uploader_name" to r.uploaderName,
            "show_uploader_name" to r.showUploaderName,
            "upvotes" to r.upvotes,
            "report_count" to r.reportCount,
            "is_flagged" to r.isFlagged,
            "is_hidden" to r.isHidden,
            "is_pinned" to r.isPinned,
            "is_approved_by_cr" to r.isApprovedByCr,
            "upload_status" to r.uploadStatus,
            "created_at" to r.createdAtMillis,
            "updated_at" to r.updatedAtMillis
        )
        AudienceTarget.fromJson(r.audienceJson)?.takeIf { it.isValid() }?.let {
            values["audience"] = it.toRemoteObject()
        }
        Regex("/v1/objects/([0-9a-fA-F-]{36})/download")
            .find(r.fileUrl)
            ?.groupValues
            ?.getOrNull(1)
            ?.let { values["storage_object_id"] = it }
        return values
    }

    suspend fun upvoteResource(id: String): Boolean {
        val uid = authManager.currentUserId() ?: return false
        val total = supabaseSync.voteResource(id) ?: return false
        if (authManager.currentUserId() != uid) return false
        studyDao.confirmResourceVote(id, total)
        return true
    }

    suspend fun reportResourceAbuse(id: String): Boolean {
        if (!supabaseSync.submitContentReport("RESOURCE", id, "")) return false
        studyDao.reportResourceAbuse(id)
        return true
    }

    suspend fun moderateHideResource(id: String, hidden: Boolean) = studyDao.setResourceHiddenByCr(id, hidden)
    suspend fun moderateDeleteResource(id: String) = studyDao.deleteResourceByCr(id)
    suspend fun moderateDismissReport(id: String) = studyDao.dismissReportByCr(id)

    fun observeAssignments(): Flow<List<AssignmentEntity>> =
        prefs.userProfile
            .map { it.sectionKey }
            .distinctUntilChanged()
            .flatMapLatest { sectionKey -> studyDao.observeAssignments(sectionKey) }

    suspend fun saveAssignment(
        id: String? = null,
        sectionKey: String,
        subjectId: String,
        subjectTag: String,
        title: String,
        description: String,
        priority: String,
        dueDateEpochMillis: Long,
        dueDateFormatted: String,
        remind1Day: Boolean,
        remind2Hours: Boolean,
        isSharedByCrOrTeacher: Boolean,
        authorName: String
    ) {
        val actualId = id ?: "assign_${System.currentTimeMillis()}"
        val entity = AssignmentEntity(
            id = actualId,
            sectionKey = sectionKey,
            subjectId = subjectId,
            subjectTag = subjectTag,
            title = title.trim(),
            description = description.trim(),
            priority = priority,
            dueDateEpochMillis = dueDateEpochMillis,
            dueDateFormatted = dueDateFormatted.trim(),
            reminderEnabled = remind1Day || remind2Hours,
            remind1DayBefore = remind1Day,
            remind2HoursBefore = remind2Hours,
            isCompleted = false,
            isSharedByCrOrTeacher = isSharedByCrOrTeacher,
            isAddedToPersonalList = true,
            sharedSourceId = if (isSharedByCrOrTeacher) actualId else null,
            authorName = authorName
        )
        if (isSharedByCrOrTeacher) {
            val target = AudienceTarget.forProfile(prefs.userProfile.first())
            check(target.isValid())
            check(supabaseSync.uploadAssignments(sectionKey, listOf(mapOf<String, Any>(
                "audience" to target.toRemoteObject(),
                "id" to entity.id,
                "section_key" to entity.sectionKey,
                "subject_id" to entity.subjectId,
                "subject_tag" to entity.subjectTag,
                "title" to entity.title,
                "description" to entity.description,
                "priority" to entity.priority,
                "due_date_epoch_millis" to entity.dueDateEpochMillis,
                "due_date_formatted" to entity.dueDateFormatted,
                "reminder_enabled" to entity.reminderEnabled,
                "remind_1_day_before" to entity.remind1DayBefore,
                "remind_2_hours_before" to entity.remind2HoursBefore,
                "is_completed" to entity.isCompleted,
                "is_shared_by_cr_or_teacher" to entity.isSharedByCrOrTeacher,
                "is_added_to_personal_list" to entity.isAddedToPersonalList,
                "shared_source_id" to (entity.sharedSourceId ?: ""),
                "author_name" to entity.authorName,
                "is_synced" to entity.isSynced,
                "created_at" to entity.createdAtMillis,
                "updated_at" to entity.updatedAtMillis
            ))))
        }
        studyDao.upsertAssignments(listOf(entity))
    }

    suspend fun addSharedAssignmentToPersonalList(id: String) =
        studyDao.addSharedAssignmentToMyList(id)

    suspend fun toggleAssignmentCompleted(id: String, completed: Boolean) =
        studyDao.setAssignmentCompleted(id, completed)

    suspend fun deleteAssignment(id: String) =
        studyDao.deleteAssignment(id)

    fun observeExams(): Flow<List<ExamEntity>> =
        prefs.userProfile
            .map { it.sectionKey }
            .distinctUntilChanged()
            .flatMapLatest { sectionKey -> studyDao.observeExams(sectionKey) }

    fun observeSyllabusTopics(): Flow<List<SyllabusTopicEntity>> =
        prefs.userProfile
            .map { it.sectionKey }
            .distinctUntilChanged()
            .flatMapLatest { sectionKey -> studyDao.observeSyllabusTopics(sectionKey) }

    suspend fun addOrPublishExam(
        sectionKey: String,
        subjectId: String,
        subjectName: String,
        subjectCode: String,
        examTitle: String,
        examDateIso: String,
        examTimeFormatted: String,
        venue: String,
        startMillis: Long,
        publishedByCr: Boolean
    ) {
        val entity = ExamEntity(
            id = "exam_${System.currentTimeMillis()}",
            sectionKey = sectionKey,
            subjectId = subjectId.trim(),
            subjectName = subjectName.trim(),
            subjectCode = subjectCode.trim(),
            examTitle = examTitle.trim(),
            examDateEpochMillis = startMillis,
            examDateIso = examDateIso.trim(),
            examTimeFormatted = examTimeFormatted.trim(),
            examDateFormatted = listOf(examDateIso.trim(), examTimeFormatted.trim()).filter(String::isNotBlank).joinToString(" · "),
            roomOrCenter = venue.trim(),
            reminderEnabled = true,
            publishedByCrOrTeacher = publishedByCr
        )
        if (publishedByCr) {
            check(supabaseSync.uploadExams(sectionKey, listOf(mapOf(
                "id" to entity.id,
                "section_key" to entity.sectionKey,
                "subject_id" to entity.subjectId,
                "subject_name" to entity.subjectName,
                "subject_code" to entity.subjectCode,
                "exam_title" to entity.examTitle,
                "exam_date_epoch_millis" to entity.examDateEpochMillis,
                "exam_date_iso" to entity.examDateIso,
                "exam_time_formatted" to entity.examTimeFormatted,
                "exam_date_formatted" to entity.examDateFormatted,
                "room_or_center" to entity.roomOrCenter,
                "reminder_enabled" to entity.reminderEnabled,
                "published_by_cr_or_teacher" to entity.publishedByCrOrTeacher,
                "updated_at" to entity.updatedAtMillis
            ))))
        }
        studyDao.upsertExams(listOf(entity))
    }

    suspend fun addSyllabusTopic(
        sectionKey: String,
        subjectId: String,
        subjectName: String,
        unitNumber: Int,
        unitTitle: String,
        topicTitle: String,
        publishedByCr: Boolean
    ) {
        val entity = SyllabusTopicEntity(
            id = "syl_${System.currentTimeMillis()}",
            sectionKey = sectionKey,
            subjectId = subjectId.trim(),
            subjectName = subjectName.trim(),
            unitNumber = unitNumber,
            unitTitle = unitTitle.trim(),
            topicTitle = topicTitle.trim(),
            isCompleted = false,
            publishedByCrOrTeacher = publishedByCr
        )
        if (publishedByCr) {
            require(unitNumber > 0 && entity.topicTitle.isNotBlank() && entity.subjectName.isNotBlank())
            check(supabaseSync.uploadSyllabusTopics(listOf(mapOf(
                "id" to entity.id,
                "section_key" to sectionKey,
                "subject_id" to entity.subjectId,
                "subject_name" to entity.subjectName,
                "unit_number" to entity.unitNumber,
                "unit_title" to entity.unitTitle,
                "topic_title" to entity.topicTitle,
                "updated_at" to entity.updatedAtMillis
            ))))
        }
        studyDao.upsertSyllabusTopics(listOf(entity))
    }

    suspend fun toggleSyllabusTopic(id: String, completed: Boolean) =
        studyDao.setSyllabusTopicCompleted(id, completed)

    fun observeSavedGpaSemesters(): Flow<List<SemesterGpaRecord>> =
        studyDao.observeGpaSemesters().map { list ->
            list.map { entity ->
                val courses = runCatching {
                    json.decodeFromString<List<CourseGradeInput>>(entity.coursesJson)
                }.getOrDefault(emptyList())
                SemesterGpaRecord(
                    semesterNumber = entity.semesterNumber,
                    totalCredits = entity.totalCredits,
                    sgpa = entity.sgpa,
                    courses = courses,
                    updatedAtMillis = entity.updatedAtMillis
                )
            }
        }

    suspend fun saveCurrentSemesterGpaToHistory(
        semesterNumber: Int,
        scaleName: String,
        courses: List<CourseGradeInput>,
        sgpa: Double
    ) {
        val credits = courses.sumOf { it.credits.coerceAtLeast(0) }
        val entity = GpaSemesterEntity(
            semesterNumber = semesterNumber,
            scaleType = scaleName,
            totalCredits = credits,
            sgpa = sgpa,
            coursesJson = json.encodeToString(courses),
            updatedAtMillis = System.currentTimeMillis()
        )
        studyDao.upsertGpaSemesters(listOf(entity))
    }

    // =========================================================================
    // Phase 3 Repository Methods (Clubs, 3-State Events RSVP, Privacy Lost & Found, Directory & Map)
    // =========================================================================
    /** Feed refresh is independent of the academic fingerprint: attendance/notes are never fetched on an RSVP tap. */
    suspend fun syncCampusLife(collegeId: String, force: Boolean = false): Boolean = campusLifeMutex.withLock {
        val uid = authManager.currentUserId() ?: return@withLock false
        val key = "$uid:$collegeId"
        val now = android.os.SystemClock.elapsedRealtime()
        val recent = lastCampusLifeRefresh
        if (!force && recent != null && recent.first == key && now - recent.second < 30_000L) return@withLock true
        val data = supabaseSync.downloadCampusLifeFeed(collegeId) ?: return@withLock false
        if (authManager.currentUserId() != uid) return@withLock false
        val remoteEvents = (data["events"] as? List<*>)?.mapNotNull { it as? Map<String, Any> } ?: return@withLock false
        val remoteClubs = (data["clubs"] as? List<*>)?.mapNotNull { it as? Map<String, Any> } ?: return@withLock false
        val localEvents = campusLifeDao.getAllEventsSnapshot().associateBy { it.id }
        val localClubs = campusLifeDao.observeClubs(collegeId).first().associateBy { it.id }
        val events = remoteEvents.mapNotNull { map ->
                    val epoch = (map["event_epoch_millis"] as? Number)?.toLong()
                        ?: System.currentTimeMillis()
                    val id = map["id"] as? String ?: return@mapNotNull null
                    val local = localEvents[id]
                    val clubId = map["club_id"] as? String ?: ""
                    CampusEventEntity(
                        id = id,
                        collegeId = map["college_id"] as? String ?: collegeId,
                        clubId = clubId,
                        clubName = map["club_name"] as? String
                            ?: (remoteClubs.firstOrNull { it["id"] == clubId }?.get("name") as? String)
                            ?: "",
                        category = map["category"] as? String ?: local?.category ?: "OTHER",
                        title = map["title"] as? String ?: "",
                        description = map["description"] as? String ?: "",
                        venue = map["venue"] as? String ?: "",
                        eventDateFormatted = (map["event_date_formatted"] as? String)?.takeIf { it.isNotBlank() } ?: java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(epoch)),
                        eventEpochMillis = epoch,
                        goingCount = (map["going_count"] as? Number)?.toInt() ?: 0,
                        interestedCount = (map["interested_count"] as? Number)?.toInt() ?: 0,
                        notGoingCount = (map["not_going_count"] as? Number)?.toInt() ?: 0,
                        myRsvpStatus = map["my_rsvp_status"] as? String ?: "NONE",
                        reminderLeadMinutes = local?.reminderLeadMinutes ?: 60,
                        isApproved = map["is_approved"] as? Boolean ?: true,
                        isFlagged = map["is_flagged"] as? Boolean ?: false,
                        reportCount = (map["report_count"] as? Number)?.toInt() ?: 0,
                        updatedAtMillis = (map["updated_at"] as? Number)?.toLong() ?: epoch,
                        audienceJson = AudienceTarget.fromRemote(map["audience"])?.toJson()
                    )
        }

        val clubs = remoteClubs.mapNotNull { map ->
                    val id = map["id"] as? String ?: return@mapNotNull null
                    val local = localClubs[id]
                    ClubEntity(
                        id = id,
                        collegeId = map["college_id"] as? String ?: collegeId,
                        name = map["name"] as? String ?: "",
                        logoEmojiOrUrl = map["logo_emoji_or_url"] as? String ?: local?.logoEmojiOrUrl ?: "🌟",
                        description = map["description"] as? String ?: "",
                        category = map["category"] as? String ?: "OTHER",
                        memberCount = (map["member_count"] as? Number)?.toInt() ?: 0,
                        contactEmail = map["contact_email"] as? String ?: "",
                        socialLink = map["social_link"] as? String ?: "",
                        adminUid = map["admin_uid"] as? String ?: "",
                        adminName = map["admin_name"] as? String ?: "",
                        isFollowedByMe = map["is_followed_by_me"] as? Boolean ?: false,
                        isApproved = map["is_approved"] as? Boolean ?: false,
                        reportCount = (map["report_count"] as? Number)?.toInt() ?: 0,
                        isFlagged = map["is_flagged"] as? Boolean ?: false,
                        updatedAtMillis = (map["updated_at"] as? Number)?.toLong()
                            ?: System.currentTimeMillis()
                    )
        }

        campusLifeDao.applyCampusLifeFeed(collegeId, clubs, events,
            data["clubs_complete"] == true, data["events_complete"] == true)
        lastCampusLifeRefresh = key to now
        true
    }

    fun observeClubs(collegeId: String): Flow<List<ClubEntity>> =
        campusLifeDao.observeClubs(collegeId)

    /**
     * Follows/unfollows a club and subscribes/unsubscribes to FCM topic `club_{clubId}`
     * so students get a push notification whenever a followed club posts a new event.
     */
    suspend fun toggleFollowClub(clubId: String, follow: Boolean): Boolean = campusLifeMutex.withLock {
        val uid = authManager.currentUserId() ?: return@withLock false
        val result = supabaseSync.setClubFollow(clubId, follow) ?: return@withLock false
        if (authManager.currentUserId() != uid) return@withLock false
        val count = (result["member_count"] as? Number)?.toInt() ?: return@withLock false
        campusLifeDao.setClubFollowSnapshot(clubId, result["is_followed_by_me"] == true, count)
        true
    }

    suspend fun createOrProposeClub(
        collegeId: String,
        name: String,
        logoEmoji: String,
        description: String,
        category: String,
        email: String,
        socialLink: String,
        creatorUid: String,
        creatorName: String,
        isAutoApproved: Boolean
    ): Result<Unit> = runCatching {
        checkRateLimit().getOrThrow()
        val club = ClubEntity(
            id = java.util.UUID.randomUUID().toString(),
            collegeId = collegeId,
            name = name.trim(),
            logoEmojiOrUrl = logoEmoji.ifBlank { "🌟" },
            description = description.trim(),
            category = category,
            memberCount = 1,
            contactEmail = email.trim(),
            socialLink = socialLink.trim(),
            adminUid = creatorUid,
            adminName = creatorName,
            isFollowedByMe = true,
            isApproved = isAutoApproved
        )
        require(club.name.isNotBlank()) { "Enter a club name" }
        check(supabaseSync.uploadClubs(collegeId, listOf(mapOf(
            "id" to club.id, "college_id" to collegeId, "name" to club.name,
            "logo_emoji_or_url" to club.logoEmojiOrUrl, "description" to club.description,
            "category" to club.category, "member_count" to club.memberCount,
            "contact_email" to club.contactEmail, "social_link" to club.socialLink,
            "admin_uid" to club.adminUid, "admin_name" to club.adminName,
            "is_approved" to club.isApproved, "is_flagged" to false,
            "updated_at" to club.updatedAtMillis
        )))) { "Club was not published; check permissions and connection" }
        campusLifeDao.upsertClubs(listOf(club))
    }

    suspend fun updateClubPage(clubId: String, description: String, email: String, socialLink: String): Boolean {
        val uid = authManager.currentUserId() ?: return false
        val response = supabaseClient.from("clubs")
                .eq("id", clubId)
                .update(
                    mapOf(
                        "description" to description.trim(),
                        "contact_email" to email.trim(),
                        "social_link" to socialLink.trim(),
                        "updated_at" to System.currentTimeMillis()
                    )
                )
        val row = (response.data as? List<*>)?.singleOrNull() as? Map<*, *> ?: return false
        if (!response.isSuccess || row["id"] != clubId || authManager.currentUserId() != uid) return false
        campusLifeDao.updateClubDetails(clubId, description.trim(), email.trim(), socialLink.trim())
        return true
    }

    suspend fun approveClub(clubId: String): Boolean {
        val ok = supabaseSync.approveClubRemote(clubId)
        if (ok) campusLifeDao.approveClubByCr(clubId)
        return ok
    }

    fun observeEvents(collegeId: String): Flow<List<CampusEventEntity>> =
        campusLifeDao.observeEvents(collegeId)

    /**
     * Uses `CampusLifeEngine.transitionRsvp` to compute exact Going / Interested / Not Going counts.
     */
    suspend fun updateEventRsvp(eventId: String, newStatus: EventRsvpStatus): Boolean = campusLifeMutex.withLock {
        val uid = authManager.currentUserId() ?: return@withLock false
        val result = supabaseSync.setEventRsvp(eventId, newStatus.name) ?: return@withLock false
        if (authManager.currentUserId() != uid) return@withLock false
        val going = (result["going_count"] as? Number)?.toInt() ?: return@withLock false
        val interested = (result["interested_count"] as? Number)?.toInt() ?: return@withLock false
        val notGoing = (result["not_going_count"] as? Number)?.toInt() ?: return@withLock false
        val status = result["my_rsvp_status"] as? String ?: return@withLock false
        campusLifeDao.updateEventRsvpCounts(eventId,going,interested,notGoing,status)
        true
    }

    suspend fun createClubEvent(
        collegeId: String,
        clubId: String,
        clubName: String,
        category: String,
        title: String,
        description: String,
        venue: String,
        dateFormatted: String,
        daysFromNow: Int,
        isAutoApproved: Boolean
    ): Result<Unit> = runCatching {
        checkRateLimit().getOrThrow()
        val publisher = prefs.userProfile.first()
        val audience = when (publisher.role) {
            UserRole.ADMIN -> AudienceTarget(isEntireUniversity = true)
            else -> AudienceTarget.forProfile(publisher)
        }.takeIf { it.isValid() } ?: AudienceTarget.forProfile(publisher)
        val now = System.currentTimeMillis()
        val epoch = now + daysFromNow.coerceAtLeast(0) * 86_400_000L + 3_600_000L * 4
        val event = CampusEventEntity(
            id = "evt_$now",
            collegeId = collegeId,
            clubId = clubId,
            clubName = clubName,
            category = category,
            title = title.trim(),
            description = description.trim(),
            venue = venue.trim(),
            eventDateFormatted = dateFormatted.trim(),
            eventEpochMillis = epoch,
            goingCount = 1,
            interestedCount = 0,
            notGoingCount = 0,
            myRsvpStatus = EventRsvpStatus.GOING.name,
            isApproved = isAutoApproved,
            audienceJson = audience.toJson()
        )
        check(supabaseSync.isSyncedEnabled()) { "Connect and sign in to publish an event" }
        run {
            val published = supabaseSync.uploadEvents(
                collegeId,
                listOf(
                    mapOf(
                        "id" to event.id,
                        "college_id" to collegeId,
                        "club_id" to clubId,
                        "club_name" to event.clubName,
                        "category" to event.category,
                        "event_date_formatted" to event.eventDateFormatted,
                        "title" to event.title,
                        "description" to event.description,
                        "event_epoch_millis" to epoch,
                        "venue" to event.venue,
                        "going_count" to event.goingCount,
                        "interested_count" to 0,
                        "not_going_count" to 0,
                        "my_rsvp_status" to event.myRsvpStatus,
                        "is_approved" to event.isApproved,
                        "is_flagged" to false,
                        "report_count" to 0,
                        "created_at" to now,
                        "updated_at" to now,
                        "audience" to audience.toRemoteObject()
                    )
                )
            )
            check(published) { "Event was not published to the campus feed. Retry." }
        }
        campusLifeDao.upsertEvents(listOf(event))
    }

    suspend fun approveEvent(eventId: String): Boolean {
        val ok = supabaseSync.approveEventRemote(eventId)
        if (ok) campusLifeDao.approveEventByCr(eventId)
        return ok
    }

    suspend fun reportEvent(eventId: String): Boolean = supabaseSync.submitContentReport("EVENT", eventId, "")
    suspend fun deleteEvent(eventId: String) = campusLifeDao.deleteEvent(eventId)

    // Phase 3.2: Privacy-First Lost & Found
    fun observeLostFound(collegeId: String): Flow<List<LostFoundEntity>> =
        campusLifeDao.observeLostFound(collegeId)

    fun observeContactRequests(): Flow<List<LostFoundContactRequestEntity>> =
        prefs.userProfile
            .map { it.uid }
            .distinctUntilChanged()
            .flatMapLatest { uid -> campusLifeDao.observeContactRequests(uid) }

    suspend fun addLostFoundItem(
        collegeId: String,
        type: String,
        category: String,
        itemTitle: String,
        description: String,
        location: String,
        posterUid: String,
        posterName: String,
        preferredContactMethod: String,
        photoUri: String? = null
    ): Result<Unit> = runCatching {
        checkRateLimit().getOrThrow()
        // Never trust the profile's display UID or a client-provided poster UID.
        val verifiedUid = authManager.currentUserId()
            ?: throw IllegalStateException("Sign in before posting a Lost & Found item")
        val now = System.currentTimeMillis()
        val itemId = "lf_${java.util.UUID.randomUUID()}"
        val title = itemTitle.trim()
        val details = description.trim()
        val place = location.trim()
        val contact = preferredContactMethod.trim()
        require(title.isNotBlank() && details.isNotBlank() && place.isNotBlank()) {
            "Add the item name, description and location"
        }

        val photoUrl = withContext(Dispatchers.IO) {
            val source = photoUri?.takeIf { it.isNotBlank() } ?: return@withContext ""
            val bytes = readContentBytes(context.contentResolver, source).getOrThrow()
            StudyFileAndPdfHelper.validateFileSize(bytes.size.toLong()).getOrThrow()
            val hash = sha256Hex(bytes)
            fileStore.upload(
                bucket = StorageBuckets.LOST_FOUND,
                path = "lost-found/$verifiedUid/$hash.jpg",
                bytes = bytes,
                contentType = "image/jpeg"
            ) { }.getOrThrow()
        }

        val remote = supabaseClient.from("lost_found_items").insert(mapOf(
            "id" to itemId,
            "college_id" to collegeId,
            "type" to type,
            "category" to category,
            "title" to title,
            "description" to details,
            "location" to place,
            "photo_url" to photoUrl,
            "poster_uid" to verifiedUid,
            "poster_name" to posterName,
            "poster_phone" to if (contact.contains("@")) "" else contact,
            "poster_email" to if (contact.contains("@")) contact else "",
            "is_resolved" to false,
            "is_hidden" to false,
            "report_count" to 0,
            "created_at" to now,
            "updated_at" to now
        ))
        check(remote.isSuccess) { remote.error ?: "Could not publish item to CampusOne server" }

        val entity = LostFoundEntity(
            id = itemId,
            collegeId = collegeId,
            type = type,
            category = category,
            itemTitle = title,
            description = details,
            photoUri = photoUrl.ifBlank { photoUri },
            location = place,
            dateFormatted = "Just now",
            posterUid = verifiedUid,
            posterName = posterName,
            preferredContactMethod = "",
            status = "OPEN",
            isResolved = false,
            isArchived = false,
            createdAtMillis = now
        )
        campusLifeDao.upsertLostFound(listOf(entity))
    }

    suspend fun sendLostFoundClaimRequest(
        item: LostFoundEntity,
        requesterUid: String,
        requesterName: String,
        message: String
    ): Result<Unit> = runCatching {
        val verifiedUid = authManager.currentUserId()
            ?: throw IllegalStateException("Sign in before requesting contact")
        val now = System.currentTimeMillis()
        val req = LostFoundContactRequestEntity(
            id = "req_${item.id}_$verifiedUid",
            itemId = item.id,
            itemTitle = item.itemTitle,
            posterUid = item.posterUid,
            requesterUid = verifiedUid,
            requesterName = requesterName,
            message = message.trim(),
            status = "PENDING",
            revealedContactInfo = null,
            createdAtMillis = now
        )
        require(verifiedUid != item.posterUid && message.isNotBlank())
        check(supabaseSync.uploadLostFoundContactRequest(
            mapOf(
                "id" to req.id,
                "item_id" to req.itemId,
                "item_title" to req.itemTitle,
                "poster_uid" to req.posterUid,
                "requester_uid" to verifiedUid,
                "requester_name" to requesterName,
                "requester_contact" to "",
                "message" to req.message,
                "status" to "PENDING",
                "created_at" to now
            )
        ))
        check(authManager.currentUserId() == verifiedUid)
        campusLifeDao.upsertContactRequest(req)
    }

    suspend fun respondToContactRequest(
        request: LostFoundContactRequestEntity,
        accept: Boolean
    ): Boolean {
        val uid = authManager.currentUserId() ?: return false
        if (uid != request.posterUid) return false
        val status = if (accept) "ACCEPTED" else "IGNORED"
        val row = supabaseSync.updateLostFoundContactRequest(request.id, status) ?: return false
        if (authManager.currentUserId() != uid) return false
        val contact = row["revealed_contact_info"] as? String
        if (accept && contact.isNullOrBlank()) return false
        campusLifeDao.updateContactRequestStatus(request.id, status, null)
        return true
    }

    suspend fun markLostFoundResolved(id: String): Boolean {
        val uid = authManager.currentUserId() ?: return false
        if (!supabaseSync.updateLostFoundResolved(id) || uid != authManager.currentUserId()) return false
        campusLifeDao.markLostFoundResolved(id)
        return true
    }

    suspend fun reportLostFound(id: String) = supabaseSync.submitContentReport("LOST_FOUND", id, "")

    suspend fun hideLostFoundByCr(id: String): Boolean {
        if (!supabaseSync.adminModerateContent("LOST_FOUND", id, "HIDE")) return false
        campusLifeDao.hideLostFoundByCr(id)
        return true
    }

    // Phase 3.3: Campus Directory, Suggestions & Map
    fun observeDirectory(collegeId: String): Flow<List<DirectoryContactEntity>> =
        campusLifeDao.observeDirectory(collegeId)

    fun observeDirectorySuggestions(collegeId: String): Flow<List<DirectorySuggestionEntity>> =
        campusLifeDao.observePendingDirectorySuggestions(collegeId)

    fun observeCampusMapPlaces(collegeId: String): Flow<List<CampusMapPlaceEntity>> =
        campusLifeDao.observeCampusMapPlaces(collegeId)

    suspend fun submitDirectorySuggestion(
        collegeId: String,
        contactId: String,
        contactName: String,
        suggesterUid: String,
        suggesterName: String,
        proposedChange: String
    ): Boolean {
        val now = System.currentTimeMillis()
        val id = "sug_${java.util.UUID.randomUUID()}"
        val change = proposedChange.trim()
        val verifiedUid = authManager.currentUserId() ?: return false
        if (verifiedUid != suggesterUid || change.isBlank()) return false
        if (!supabaseSync.uploadDirectorySuggestion(
            mapOf(
                "id" to id,
                "college_id" to collegeId,
                "field" to contactId,
                "current_value" to contactName,
                "suggested_value" to change,
                "submitted_by" to verifiedUid,
                "status" to "PENDING",
                "created_at" to now
            )
        ) || authManager.currentUserId() != verifiedUid) return false
        campusLifeDao.insertDirectorySuggestion(
            DirectorySuggestionEntity(
                id = id,
                collegeId = collegeId,
                contactId = contactId,
                contactName = contactName,
                suggesterUid = verifiedUid,
                suggesterName = suggesterName,
                proposedChange = change,
                status = "PENDING"
            )
        )
        return true
    }

    suspend fun resolveDirectorySuggestion(id: String, approve: Boolean): Boolean {
        val status = if (approve) "APPROVED" else "REJECTED"
        if (!supabaseSync.updateDirectorySuggestion(id, mapOf("status" to status))) return false
        campusLifeDao.updateDirectorySuggestionStatus(id, status)
        return true
    }

    private fun Map<String, Any>.textOrNull(key: String): String? =
        (this[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }
}
