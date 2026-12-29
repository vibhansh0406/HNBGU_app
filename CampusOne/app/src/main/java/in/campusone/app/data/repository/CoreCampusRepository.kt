package `in`.campusone.app.data.repository

import android.content.Context
import `in`.campusone.app.BuildConfig
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.campusone.app.data.local.dao.AcademicCalendarDao
import `in`.campusone.app.data.local.dao.AttendanceDao
import `in`.campusone.app.data.local.dao.NoticeDao
import `in`.campusone.app.data.local.dao.NoticeReadStateDao
import `in`.campusone.app.data.local.dao.TimetableDao
import `in`.campusone.app.data.local.CampusOneDatabase
import `in`.campusone.app.data.remote.SyncHttpException
import `in`.campusone.app.data.remote.runIndependentSyncSteps
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.data.remote.FileStore
import `in`.campusone.app.data.remote.StorageBuckets
import `in`.campusone.app.data.remote.SupabaseClient
import `in`.campusone.app.data.attendance.BinaryAttendanceSyncAdapter
import `in`.campusone.app.data.remote.HttpSupabaseClient
import `in`.campusone.app.data.remote.SupabaseSyncRepository
import `in`.campusone.app.data.sync.SyncPolicy
import `in`.campusone.app.data.sync.SyncStateStore
import `in`.campusone.app.data.sync.TimetableSnapshotValidator
import `in`.campusone.app.data.local.entity.AcademicCalendarEventEntity
import `in`.campusone.app.data.local.entity.AttendanceLogEntity
import `in`.campusone.app.data.local.entity.NoticeEntity
import `in`.campusone.app.data.local.entity.NoticeReadStateEntity
import `in`.campusone.app.data.local.entity.SubjectEntity
import `in`.campusone.app.data.local.entity.TimetableSlotEntity
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.domain.model.AttachmentType
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.NoticeItem
import `in`.campusone.app.domain.model.SubjectAttendanceSummary
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.AttendanceCheckIn
import `in`.campusone.app.domain.usecase.AttendanceMark
import `in`.campusone.app.util.TimestampUtils
import `in`.campusone.app.util.security.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Singleton
class CoreCampusRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val attendanceDao: AttendanceDao,
    private val timetableDao: TimetableDao,
    private val academicCalendarDao: AcademicCalendarDao,
    private val noticeDao: NoticeDao,
    private val noticeReadStateDao: NoticeReadStateDao,
    private val prefs: UserPreferencesRepository,
    private val supabaseClient: SupabaseClient,
    private val supabaseSync: SupabaseSyncRepository,
    private val authManager: AuthManager,
    private val fileStore: FileStore,
    private val syncStateStore: SyncStateStore,
    private val database: CampusOneDatabase,
    private val binaryAttendanceSync: BinaryAttendanceSyncAdapter
) {

    companion object {
        /**
         * Immutable owner identity from Supabase Auth. The same UUID is pinned
         * in `supabase/schema.sql`; it is not a secret and cannot be spoofed
         * because it comes from the verified session.
         */
        const val OWNER_UID = "b2b52ade-0fcc-4e1d-9c39-ca284789c960"
        private const val SYNC_THROTTLE_MILLIS = 60_000L
    }

    private val syncMutex = Mutex()
    private val attendanceMutex = Mutex()
    private val pendingNoticePushSync = java.util.concurrent.atomic.AtomicBoolean(false)
    private var lastSyncAtMillis = 0L
    private var lastSyncSectionKey = ""

    suspend fun syncProfileToCloud(profile: UserProfile): Result<Unit> {
        if (!supabaseSync.isSyncedEnabled()) return Result.success(Unit)
        return runCatching {
            // The row must exist before it can be updated: a plain UPDATE on a
            // missing row silently matches nothing. bootstrap_profile is
            // SECURITY DEFINER so it can insert even without an INSERT policy.
            val bootstrapped = supabaseSync.bootstrapProfile(profile.name, profile.email)
            if (!bootstrapped) {
                throw IllegalStateException("Profile bootstrap failed on server")
            }
            val uploaded = supabaseSync.updateAcademicProfile(
                uid = profile.uid,
                name = profile.name,
                collegeName = profile.collegeName,
                courseId = profile.courseId,
                courseName = profile.courseName,
                semester = profile.semester,
                section = profile.section
            )
            if (!uploaded) {
                throw IllegalStateException("Profile update failed on server")
            }
            Unit
        }
    }

    suspend fun requestRoleChange(role: UserRole, note: String): Result<Unit> {
        val profile = prefs.userProfile.first()
        val uid = authManager.currentUserId()
            ?: return Result.failure(IllegalStateException("Sign in to send a role request"))
        if (role == UserRole.STUDENT || role == UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Choose a staff role"))
        }
        return if (supabaseSync.submitRoleRequest(uid, profile.email, role.name, note)) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Could not send role request"))
        }
    }

    suspend fun fetchRemoteProfile(uid: String): UserProfile? {
        val remote = supabaseSync.downloadProfile(uid) ?: return null
        val courseId = remote["course_id"] as? String ?: ""
        // Supabase enum/text values may arrive with different casing. Normalize
        // before resolving the role so an approved MODERATOR is never hydrated
        // locally as STUDENT and hidden from the Admin Panel.
        val remoteRole = (remote["role"] as? String).orEmpty().trim().uppercase()
        val isOwner = uid == OWNER_UID
        val role = when {
            isOwner || remoteRole == "SUPER_ADMIN" -> UserRole.ADMIN
            remoteRole == "TEACHER" || remoteRole == "CLUB_ADMIN" -> UserRole.MODERATOR
            else -> UserRole.entries.firstOrNull { it.name == remoteRole } ?: UserRole.STUDENT
        }
        return UserProfile(
            uid = uid,
            name = remote["full_name"] as? String ?: "",
            email = remote["email"] as? String ?: "",
            role = role,
            verifiedRole = true,
            collegeId = (remote["college_id"] as? String).orEmpty().ifBlank { "hnbgu" },
            collegeName = (remote["college_name"] as? String).orEmpty().ifBlank { "HNB Garhwal University (A Central University)" },
            courseId = courseId,
            courseName = remote["course_name"] as? String ?: "",
            semester = (remote["semester"] as? Number)?.toInt() ?: 3,
            section = remote["section"] as? String ?: "A",
            moderatorScope = remote["moderator_scope"] as? String ?: "",
            isModeratorApproved = remote["is_moderator_approved"] as? Boolean ?: false,
            onboardingCompleted = remote["onboarding_completed"] as? Boolean ?: false
        )
    }

    /**
     * Saves only editable student profile fields. Permissions and account identity
     * remain server-controlled and cannot be changed by this profile form.
     */
    suspend fun updateAcademicProfile(profile: UserProfile): Result<Unit> {
        val uid = authManager.currentUserId()
            ?: return Result.failure(IllegalStateException("Sign in to update your profile"))
        if (profile.uid != uid) {
            return Result.failure(IllegalStateException("Profile does not belong to the signed-in account"))
        }
        return runCatching {
            val updated = supabaseSync.updateAcademicProfile(
                uid = uid,
                name = profile.name,
                collegeName = profile.collegeName,
                courseId = profile.courseId,
                courseName = profile.courseName,
                semester = profile.semester,
                section = profile.section
            )
            if (!updated) throw IllegalStateException("Could not save profile to server")
        }
    }

    suspend fun ensureSeededForSection(
        sectionKey: String,
        forceRefresh: Boolean = false
    ): Result<Unit> {
        if (!supabaseSync.isSyncedEnabled()) return Result.success(Unit)
        return syncMutex.withLock {
            val now = System.currentTimeMillis()
            // The throttle is account-scoped as well as section-scoped. Switching
            // students in the same section must still restore that student's
            // read history immediately.
            val syncIdentityKey = "${authManager.currentUserId().orEmpty()}:$sectionKey"
            if (!forceRefresh &&
                syncIdentityKey == lastSyncSectionKey &&
                now - lastSyncAtMillis < SYNC_THROTTLE_MILLIS
            ) {
                return@withLock Result.success(Unit)
            }
            runCatching { seedSectionData(sectionKey, forceRefresh) }.also {
                lastSyncAtMillis = System.currentTimeMillis()
                lastSyncSectionKey = syncIdentityKey
            }
        }
    }

    /**
     * Three layers keep this cheap for thousands of devices (see
     * data/sync/SyncState.kt): a persisted 20 min check interval (no request),
     * a tiny fingerprint RPC (no download when nothing changed) and a 24 h
     * full-refresh safety net. [forceRefresh] (pull-to-refresh, profile edit)
     * bypasses all of them.
     */

    /**
     * Notice-only incremental sync for FCM push notifications.
     * Reuses the SHA-256 notice manifest delta (p_known) and reconciles
     * persistent notice_reads without triggering unrelated timetable,
     * academic calendar, or attendance full syncs.
     */
    suspend fun syncNoticesIncrementalFromPush(
        sectionKey: String,
        noticeIdHint: String? = null
    ): Result<Unit> {
        if (!supabaseSync.isSyncedEnabled()) return Result.success(Unit)
        // If another sync already holds the lock, mark a dirty flag so the active
        // holder runs one coalesced follow-up notice delta pass instead of dropping
        // a push that arrived mid-sync.
        if (!syncMutex.tryLock()) {
            pendingNoticePushSync.set(true)
            return Result.success(Unit)
        }
        return try {
            var currentHint = noticeIdHint
            var lastResult: Result<Unit> = Result.success(Unit)
            do {
                pendingNoticePushSync.set(false)
                lastResult = runCatching {
                    val profile = prefs.userProfile.first()
                    if (profile.sectionKey != sectionKey) return@runCatching
                    val uid = authManager.currentUserId() ?: return@runCatching
                    val coreKey = SyncPolicy.coreKey(uid, sectionKey)
                    val now = System.currentTimeMillis()

                    // Short-circuit if the pushed notice is already present in Room
                    if (!currentHint.isNullOrBlank() &&
                        noticeDao.getNoticeById(currentHint) != null
                    ) {
                        return@runCatching
                    }

                    runCatching { authManager.ensureFreshToken() }
                    if (!supabaseSync.isSyncedEnabled()) return@runCatching

                    val serverFingerprint = SyncPolicy.fingerprintOf(
                        supabaseSync.fetchSyncFingerprint(sectionKey, profile.collegeId),
                        SyncPolicy.CORE_FINGERPRINT_KEYS
                    )
                    if (serverFingerprint != null && serverFingerprint == syncStateStore.fingerprint(coreKey)) {
                        syncStateStore.markChecked(coreKey, now)
                        return@runCatching
                    }

                    if (syncNotices(sectionKey)) {
                        syncStateStore.markFullSync(coreKey, serverFingerprint, now)
                    }
                    syncNoticeReadStates(uid)
                }
                // Clear hint on coalesced follow-up pass so a newly arrived push is fetched.
                currentHint = null
            } while (pendingNoticePushSync.compareAndSet(true, false))
            lastResult
        } finally {
            syncMutex.unlock()
        }
    }

    private suspend fun seedSectionData(sectionKey: String, forceRefresh: Boolean = false) {
        val profile = prefs.userProfile.first()
        if (profile.sectionKey != sectionKey) return
        if (!supabaseSync.isSyncedEnabled()) return

        val uid = authManager.currentUserId() ?: return
        val coreKey = SyncPolicy.coreKey(uid, sectionKey)
        val timetableKey = SyncPolicy.timetableKey(uid, sectionKey)
        val now = System.currentTimeMillis()

        runCatching { authManager.ensureFreshToken() }
        if (!supabaseSync.isSyncedEnabled()) return

        if (!forceRefresh &&
            SyncPolicy.withinCheckInterval(now, syncStateStore.lastCheckAt(coreKey))
        ) return

        // Allow forced refresh and account changes, coalesce repeat opens.
        syncNoticeReadStates(uid)
        val serverFingerprint = SyncPolicy.fingerprintOf(
            supabaseSync.fetchSyncFingerprint(sectionKey, profile.collegeId),
            SyncPolicy.CORE_FINGERPRINT_KEYS
        )
        val noticesAction = SyncPolicy.decide(
            now = now,
            lastFullAt = syncStateStore.lastFullAt(coreKey),
            storedFingerprint = syncStateStore.fingerprint(coreKey),
            serverFingerprint = serverFingerprint,
            force = forceRefresh
        )
        val timetableDue = forceRefresh || SyncPolicy.isOlderThan(
            now, syncStateStore.lastFullAt(timetableKey), SyncPolicy.TIMETABLE_MAX_AGE_MILLIS
        )

        // Timetable is independent — its failure must not block notices.
        if (timetableDue && syncTimetable(profile, sectionKey)) {
            syncStateStore.markFullSync(timetableKey, null, now)
        }

        val calendarKey = SyncPolicy.calendarKey(uid, sectionKey)
        val calendarDue = forceRefresh || SyncPolicy.isOlderThan(
            now, syncStateStore.lastFullAt(calendarKey), SyncPolicy.ACADEMIC_CALENDAR_MAX_AGE_MILLIS
        )
        if (calendarDue && syncAcademicCalendar(profile)) {
            syncStateStore.markFullSync(calendarKey, null, now)
        }
        if (noticesAction == SyncPolicy.Action.DOWNLOAD) {
            if (syncNotices(sectionKey)) {
                syncStateStore.markFullSync(coreKey, serverFingerprint, now)
            }
        } else {
            syncStateStore.markChecked(coreKey, now)
        }

        restoreAttendanceFromCloud()
    }

    /** @return true when the download succeeded and local rows were replaced. */
    private suspend fun syncTimetable(profile: UserProfile, sectionKey: String, strict: Boolean = false): Boolean {
        // Download timetable independently — failure should not block notices sync
        // A failed request must not be mistaken for "not published": keep the
        // cached timetable and report failure so the caller retries later.
        val timetableResult = supabaseSync.downloadStudentTimetable(
            courseId = profile.courseId,
            courseName = profile.courseName,
            semester = profile.semester,
            section = profile.section
        )
        if (timetableResult.isFailure) {
            if (strict) throw timetableResult.exceptionOrNull()!!
            return false
        }
        val remoteTimetable: List<Map<String, Any>> = timetableResult.getOrThrow()

        val visibleTimetable = remoteTimetable.filter { map ->
            val audience = AudienceTarget.fromRemote(map["audience"])
            if (audience?.isValid() == true) audience.matches(profile)
            else (map["section_key"] as? String) != "global"
        }
        if (visibleTimetable.any { !TimetableSnapshotValidator.isValid(it) }) {
            // Incomplete upstream data is not an empty timetable. Keep Room
            // intact and retry instead of showing made-up day or class times.
            if (strict) throw IllegalStateException("Published timetable contains incomplete class data")
            return false
        }
        val slots = visibleTimetable.map { map ->
            TimetableSlotEntity(
                id = map["id"] as String,
                sectionKey = sectionKey,
                subjectId = map["subject_id"] as? String ?: "",
                subjectName = map["subject_name"] as? String ?: "",
                subjectCode = map["subject_code"] as? String ?: "",
                teacherName = "",
                roomNumber = map["room_number"] as? String ?: "",
                dayOfWeek = (map["day_of_week"] as Number).toInt(),
                startTime = map["start_time"] as String,
                endTime = map["end_time"] as String,
                isElective = map["is_elective"] == true,
                updatedAtMillis = System.currentTimeMillis(),
                audienceJson = AudienceTarget.fromRemote(map["audience"])?.toJson()
            )
        }
        // A successful empty response means the administrator has not published
        // this course yet: clear stale rows instead of showing a hardcoded table.
        timetableDao.replaceSectionTimetable(sectionKey, slots)
        prefs.updateSyncTimestamps(timetableSync = System.currentTimeMillis())

        val subjects = slots
            .filter { it.subjectId.isNotBlank() }
            .distinctBy { it.subjectId }
            .map { slot ->
                SubjectEntity(
                    subjectId = slot.subjectId,
                    sectionKey = sectionKey,
                    subjectName = slot.subjectName,
                    subjectCode = slot.subjectCode,
                    teacherName = "",
                    isElective = slot.isElective,
                    isEnrolled = true
                )
            }
        if (subjects.isNotEmpty()) attendanceDao.upsertSubjects(subjects)
        return true
    }

    fun observeAcademicCalendarEvents(sectionKey: String): Flow<List<AcademicCalendarEventEntity>> =
        academicCalendarDao.observeEvents(sectionKey)

    /** Failed downloads leave the last known official calendar intact. */
    private suspend fun syncAcademicCalendar(profile: UserProfile): Boolean {
        val result = supabaseSync.downloadAcademicCalendarEvents()
        if (result.isFailure) return false
        val now = System.currentTimeMillis()
        val events = result.getOrThrow().mapNotNull { map ->
            val eventDate = map["event_date"] as? String ?: return@mapNotNull null
            val audience = AudienceTarget.fromRemote(map["audience"])
            // Calendar rows must carry a valid audience. Missing or malformed
            // scope is withheld rather than shown across unrelated programmes.
            if (audience?.isValid() != true || !audience.matches(profile)) return@mapNotNull null
            AcademicCalendarEventEntity(
                id = map["source_key"] as? String ?: map["id"] as? String ?: return@mapNotNull null,
                sectionKey = profile.sectionKey,
                sourceDocumentKey = map["source_document_key"] as? String ?: "",
                title = map["title"] as? String ?: return@mapNotNull null,
                description = map["description"] as? String ?: "",
                eventDateIso = eventDate,
                eventType = map["event_type"] as? String ?: "ACADEMIC_ACTIVITY",
                courseCode = map["course_code"] as? String ?: "",
                courseName = map["course_name"] as? String ?: "",
                semester = (map["semester"] as? Number)?.toInt(),
                audienceJson = AudienceTarget.fromRemote(map["audience"])?.toJson(),
                sourceUrl = map["source_url"] as? String ?: "",
                sourcePageUrl = map["source_page_url"] as? String ?: "",
                confidence = (map["confidence"] as? Number)?.toDouble() ?: 0.8,
                isOfficial = map["is_official"] as? Boolean ?: true,
                updatedAtMillis = (map["updated_at"] as? Number)?.toLong() ?: now
            )
        }
        academicCalendarDao.replaceSectionEvents(profile.sectionKey, events)
        return true
    }

    /**
     * Reconcile a student's cloud and local read states independently of notice
     * downloads. Cloud reads restore state after reinstall; local reads are
     * retried after offline periods without resetting the notice feed.
     */
    private suspend fun syncNoticeReadStates(userId: String) {
        val cloudResult = supabaseSync.downloadReadNoticeIds(userId)
        if (cloudResult.isFailure) return

        val cloudReadIds = cloudResult.getOrThrow()
        val localReadIds = noticeReadStateDao.getReadNoticeIds(userId).toSet()
        val missingLocally = cloudReadIds - localReadIds
        if (missingLocally.isNotEmpty()) {
            val now = System.currentTimeMillis()
            noticeReadStateDao.upsertReadStates(
                missingLocally.map { NoticeReadStateEntity(it, userId, now) }
            )
        }

        val missingInCloud = localReadIds - cloudReadIds
        if (missingInCloud.isNotEmpty()) {
            // If the network is still unavailable, the local rows remain and
            // will be retried during the next sync opportunity.
            supabaseSync.uploadReadNoticeIds(userId, missingInCloud)
        }
    }

    /** @return true when the download succeeded and the local feed was replaced. */
    private suspend fun syncNotices(sectionKey: String, strict: Boolean = false): Boolean {
        // Replace the local notice feed only when BOTH cloud snapshots succeeded.
        // A network/RLS failure must never be mistaken for an empty feed, otherwise
        // a device could wipe its cached notices even though nothing was deleted.
        val noticesResult = supabaseSync.downloadSectionAndGlobalNotices(sectionKey)
        if (noticesResult.isFailure) {
            if (strict) throw noticesResult.exceptionOrNull()!!
            return false
        }
        val userId = authManager.currentUserId()?.takeIf { it.isNotBlank() } ?: run {
            if (strict) throw IllegalStateException("Session missing")
            return false
        }
        val readIds = noticeReadStateDao.getReadNoticeIds(userId).toSet()
        run {
            val profile = prefs.userProfile.first()
            val remoteNotices = noticesResult.getOrThrow()
                .distinctBy { it["id"] }
                .filter { map ->
                    val audience = AudienceTarget.fromRemote(map["audience"])
                    if (audience?.isValid() == true) audience.matches(profile)
                    else {
                        val remoteSection = map["section_key"] as? String
                        remoteSection == "global" || remoteSection == sectionKey
                    }
                }
            val sources = context.getSharedPreferences("official_sources", Context.MODE_PRIVATE).edit().clear()
            for (row in remoteNotices) {
                if (row["source_origin"] != "HNBGU_AUTO") continue
                val attachment = row["attachment_url"] as? String ?: continue
                val source = row["source_url"] as? String ?: continue
                if (attachment.contains("/hnbgu-official-documents/official/")) sources.putString(attachment, source)
            }
            sources.apply()
            noticeDao.replaceSectionNotices(sectionKey, remoteNotices.map { map ->
                NoticeEntity(
                    id = map["id"] as? String ?: "notice_${System.currentTimeMillis()}",
                    sectionKey = sectionKey,
                    title = map["title"] as? String ?: "",
                    body = map["body"] as? String ?: "",
                    attachmentUrl = map["attachment_url"] as? String?,
                    attachmentType = runCatchingDefault({
                        AttachmentType.valueOf(map["attachment_type"] as? String ?: "NONE")
                    }, AttachmentType.NONE),
                    isPinned = map["is_pinned"] == true,
                    isHidden = map["is_hidden"] == true,
                    category = map["category"] as? String ?: "GENERAL",
                    priority = map["priority"] as? String ?: "NORMAL",
                    isOfficial = map["is_official"] == true,
                    authorUid = map["author_uid"] as? String ?: "",
                    authorName = map["author_name"] as? String ?: "CampusOne",
                    authorRole = when ((map["author_role"] as? String)?.uppercase()) {
                        "TEACHER", "CLUB_ADMIN" -> UserRole.MODERATOR
                        "SUPER_ADMIN" -> UserRole.ADMIN
                        else -> runCatchingDefault({
                            UserRole.valueOf(map["author_role"] as? String ?: "CR")
                        }, UserRole.CR)
                    },
                    createdAtMillis = TimestampUtils.toEpochMillis(map["created_at"]) ?: System.currentTimeMillis(),
                    // Read state is per-user and comes from notice_reads, never the
                    // shared notices.is_read column.
                    isRead = map["id"] in readIds,
                    audienceJson = AudienceTarget.fromRemote(map["audience"])?.toJson()
                )
            })
        }
        prefs.updateSyncTimestamps(noticeSync = System.currentTimeMillis())
        return true
    }

    private suspend fun restoreAttendanceFromCloud() {
        val uid = authManager.currentUserId() ?: return
        val profile = prefs.userProfile.first()
        if (!profile.syncAttendanceToCloud) return
        if (attendanceDao.getAttendanceLogsSnapshot(uid).isNotEmpty()) return
        val queuedDeletes = prefs.pendingAttendanceDeletes()
        // Primary: lossless binary attendance snapshot (97.6% smaller payload, full date/slot/note parity)
        val binaryRestored = (if (BuildConfig.COMPACT_SYNC_ENABLED) {
            binaryAttendanceSync.fetchAttendanceSnapshot(uid).getOrNull()
        } else null)?.filterNot { it.id in queuedDeletes }
        if (!binaryRestored.isNullOrEmpty()) {
            if (authManager.currentUserId() != uid) return
            attendanceDao.upsertAttendanceLogs(binaryRestored)
            return
        }
        // Fallback: legacy attendance_logs table for pre-migration environments
        val remoteLogs = supabaseSync.downloadAttendanceLogs(uid)
        if (remoteLogs.isEmpty()) return
        val entities = remoteLogs.mapNotNull { map ->
            val id = map["id"] as? String ?: return@mapNotNull null
            if (id in queuedDeletes) return@mapNotNull null
            val subjectId = map["subject_id"] as? String ?: return@mapNotNull null
            val dateIso = map["date_iso"] as? String ?: return@mapNotNull null
            val epochDay = runCatching { LocalDate.parse(dateIso).toEpochDay() }.getOrNull()
                ?: return@mapNotNull null
            AttendanceLogEntity(
                id = id,
                ownerId = uid,
                subjectId = subjectId,
                dateEpochDay = epochDay,
                dateIso = dateIso,
                slotId = id.removePrefix("${subjectId}_${dateIso}_").ifBlank { "restored" },
                status = runCatchingDefault(
                    { AttendanceStatus.valueOf(map["status"] as? String ?: "PRESENT") },
                    AttendanceStatus.PRESENT
                ),
                note = map["note"] as? String ?: "",
                isSynced = true,
                updatedAtMillis = (map["updated_at"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        }
        if (entities.isNotEmpty()) {
            if (authManager.currentUserId() != uid) return
            attendanceDao.upsertAttendanceLogs(entities)
        }
    }

    private fun <T> runCatchingDefault(block: () -> T, default: T): T =
        runCatching { block() }.getOrDefault(default)

    /**
     * Reactive stream of per-subject attendance summaries computed from local Room DB logs.
     */
    fun observeSubjectAttendanceSummaries(sectionKey: String): Flow<List<SubjectAttendanceSummary>> {
        return prefs.userProfile
            .map { it.uid }
            .distinctUntilChanged()
            .flatMapLatest { uid ->
                combine(
                    attendanceDao.observeEnrolledSubjects(sectionKey),
                    attendanceDao.observeAllLogs(uid)
                ) { subjects, logs ->
                    val logsBySubject = logs.groupBy { it.subjectId }
                    subjects.map { subj ->
                        val subjLogs = logsBySubject[subj.subjectId].orEmpty()
                        val attended = subjLogs.count { it.status == AttendanceStatus.PRESENT }
                        val absent = subjLogs.count { it.status == AttendanceStatus.ABSENT }
                        val cancelled = subjLogs.count { it.status == AttendanceStatus.CANCELLED }
                        SubjectAttendanceSummary(
                            subjectId = subj.subjectId,
                            subjectName = subj.subjectName,
                            subjectCode = subj.subjectCode,
                            isElective = subj.isElective,
                            attendedCount = attended,
                            totalClasses = attended + absent, // Cancelled classes never inflate total conducted
                            cancelledCount = cancelled
                        )
                    }
                }
            }
    }

    fun observeAttendanceLogsForSubject(subjectId: String): Flow<List<AttendanceLogEntity>> =
        prefs.userProfile
            .map { it.uid }
            .distinctUntilChanged()
            .flatMapLatest { uid -> attendanceDao.observeLogsForSubject(uid, subjectId) }

    fun observeAllAttendanceLogs(): Flow<List<AttendanceLogEntity>> =
        prefs.userProfile
            .map { it.uid }
            .distinctUntilChanged()
            .flatMapLatest { uid -> attendanceDao.observeAllLogs(uid) }

    /**
     * Marks attendance for a subject slot on a given date.
     * Uses deterministic primary key `${subjectId}_${dateIso}_${slotId}` to prevent duplicate entries.
     */
    suspend fun markAttendance(
        subjectId: String,
        date: LocalDate = LocalDate.now(),
        slotId: String = "manual_${System.currentTimeMillis() / 3600000}",
        status: AttendanceStatus,
        note: String = ""
    ) {
        markAttendanceBatch(listOf(AttendanceMark(subjectId, date, slotId, status)), note)
    }

    /** Creates a local subject for a class that is not in the published timetable. */
    suspend fun addManualSubject(name: String): String {
        val profile = prefs.userProfile.first()
        val id = "extra_${System.currentTimeMillis()}"
        attendanceDao.upsertSubjects(
            listOf(
                SubjectEntity(
                    subjectId = id,
                    sectionKey = profile.sectionKey,
                    subjectName = name.trim(),
                    subjectCode = "EXTRA",
                    teacherName = "",
                    isElective = false,
                    isEnrolled = true,
                    credits = 4
                )
            )
        )
        return id
    }

    /**
     * Writes several attendance marks locally in one transaction-sized batch and
     * pushes them to the cloud with a single request.
     */
    suspend fun markAttendanceBatch(marks: List<AttendanceMark>, note: String = "") {
        if (marks.isEmpty()) return
        attendanceMutex.withLock {
            val now = System.currentTimeMillis()
            val uid = prefs.userProfile.first().uid
            val entities = marks.map { mark ->
                AttendanceLogEntity(
                    id = AttendanceCheckIn.logId(mark.subjectId, mark.date, mark.slotId),
                    ownerId = uid,
                    subjectId = mark.subjectId,
                    dateEpochDay = mark.date.toEpochDay(),
                    dateIso = mark.date.toString(),
                    slotId = mark.slotId,
                    status = mark.status,
                    note = note,
                    isSynced = false,
                    updatedAtMillis = now
                )
            }
            attendanceDao.upsertAttendanceLogs(entities)
            // A re-marked class must not be removed from the cloud by an older queued delete.
            runCatching { prefs.removePendingAttendanceDeletes(entities.map { it.id }) }
            pushAttendanceLogs(entities)
        }
    }

    /**
     * Clears attendance logs on this device and queues their cloud copies for deletion.
     * The queue survives offline periods and is flushed on the next sync.
     */
    suspend fun deleteAttendanceLogs(ids: List<String>) {
        val unique = ids.distinct()
        if (unique.isEmpty()) return
        attendanceMutex.withLock {
            val uid = prefs.userProfile.first().uid
            unique.forEach { attendanceDao.deleteAttendanceLog(uid, it) }
            runCatching {
                if (prefs.userProfile.first().syncAttendanceToCloud) {
                    prefs.addPendingAttendanceDeletes(unique)
                }
            }
            flushPendingAttendanceDeletesLocked(strict = false)
        }
    }

    /** Deletes queued cloud rows. Stays queued while offline or when cloud sync is off. */
    suspend fun flushPendingAttendanceDeletes() {
        attendanceMutex.withLock { flushPendingAttendanceDeletesLocked(strict = false) }
    }

    // Caller owns attendanceMutex. Keep queued rows until the server accepts deletion.
    private suspend fun flushPendingAttendanceDeletesLocked(strict: Boolean) {
        try {
            val pending = prefs.pendingAttendanceDeletes().toList()
            if (pending.isEmpty() || cloudAttendanceUserId() == null) return
            pending.chunked(50).forEach { chunk ->
                val binaryCleared = !BuildConfig.COMPACT_SYNC_ENABLED || binaryAttendanceSync.clearSessionIds(chunk).isSuccess
                val response = supabaseClient.from("attendance_logs").inArray("id", chunk).delete()
                if (binaryCleared && response.isSuccess) prefs.removePendingAttendanceDeletes(chunk)
                else if (strict) throw SyncHttpException(response.statusCode)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (strict) throw error
        }
    }

    /** Signed-in user id when this student has attendance cloud sync switched on, else null. */
    private suspend fun cloudAttendanceUserId(): String? {
        val profile = prefs.userProfile.first()
        if (!profile.syncAttendanceToCloud || !supabaseSync.isSyncedEnabled()) return null
        return authManager.currentUserId()
    }

    /** Uploads logs and marks them synced only when the server accepted them. */
    private suspend fun pushAttendanceLogs(entities: List<AttendanceLogEntity>, strict: Boolean = false) {
        if (entities.isEmpty()) return
        try {
            val uid = cloudAttendanceUserId() ?: return
            // Never upload a row that belongs to another account or an unclaimed
            // legacy row; the current user's rows are the only valid payload.
            val owned = entities.filter { it.ownerId == uid }
            if (owned.isEmpty()) return
            // Primary: 1-roundtrip atomic binary attendance batch RPC (supports >128 sessions + notes)
            if (BuildConfig.COMPACT_SYNC_ENABLED) {
                val binaryResult = binaryAttendanceSync.pushSessionBatch(owned)
                if (binaryResult.isSuccess && authManager.currentUserId() == uid) {
                    attendanceDao.markLogsSynced(uid, owned.map { it.id })
                    return
                }
                if (strict) throw binaryResult.exceptionOrNull() ?: IllegalStateException("Attendance account changed")
                return
            }
            // Fallback: legacy attendance_logs upsert if binary RPC is not yet deployed
            val response = supabaseClient.from("attendance_logs").upsert(
                owned.map { log ->
                    mapOf<String, Any>(
                        "id" to log.id,
                        "user_id" to uid,
                        "subject_id" to log.subjectId,
                        "date_iso" to log.dateIso,
                        "status" to log.status.name,
                        "note" to log.note,
                        "updated_at" to log.updatedAtMillis
                    )
                }
            )
            if (response.isSuccess) attendanceDao.markLogsSynced(uid, owned.map { it.id })
            else if (strict) throw SyncHttpException(response.statusCode)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (strict) throw error
        }
    }

    fun observeTimetable(sectionKey: String): Flow<List<TimetableSlot>> {
        return timetableDao.observeTimetable(sectionKey).combine(
            attendanceDao.observeEnrolledSubjects(sectionKey)
        ) { slots, enrolledSubjects ->
            val enrolledIds = enrolledSubjects.map { it.subjectId }.toSet()
            slots.filter { !it.isElective || it.subjectId in enrolledIds }.map { entity ->
                TimetableSlot(
                    id = entity.id,
                    subjectId = entity.subjectId,
                    subjectName = entity.subjectName,
                    subjectCode = entity.subjectCode,
                    teacherName = "",
                    roomNumber = entity.roomNumber,
                    dayOfWeek = entity.dayOfWeek,
                    startTime = entity.startTime,
                    endTime = entity.endTime,
                    isElective = entity.isElective
                )
            }
        }
    }

    fun observeNotices(sectionKey: String): Flow<List<NoticeItem>> =
        prefs.userProfile.flatMapLatest {
            val userId = authManager.currentUserId().orEmpty()
            combine(
                noticeDao.observeNotices(sectionKey),
                noticeReadStateDao.observeReadNoticeIds(userId)
            ) { list, readIds ->
                val readSet = readIds.toSet()
                list.map { entity ->
                    NoticeItem(
                        id = entity.id,
                        sectionKey = entity.sectionKey,
                        title = entity.title,
                        body = entity.body,
                        attachmentUrl = entity.attachmentUrl,
                        attachmentType = entity.attachmentType,
                        isPinned = entity.isPinned,
                        category = entity.category,
                        priority = entity.priority,
                        isOfficial = entity.isOfficial,
                        isHidden = entity.isHidden,
                        authorUid = entity.authorUid,
                        authorName = entity.authorName,
                        authorRole = entity.authorRole,
                        createdAtMillis = entity.createdAtMillis,
                        isRead = entity.id in readSet
                    )
                }
            }
        }

    fun observeUnreadNoticeCount(sectionKey: String): Flow<Int> =
        prefs.userProfile.flatMapLatest {
            val userId = authManager.currentUserId().orEmpty()
            combine(
                noticeDao.observeNotices(sectionKey),
                noticeReadStateDao.observeReadNoticeIds(userId)
            ) { notices, readIds ->
                val readSet = readIds.toSet()
                notices.count { it.id !in readSet }
            }
        }

    /** Local, device-scoped notice bookmarks. */
    fun observeSavedNoticeIds(): Flow<Set<String>> = prefs.savedNoticeIds

    suspend fun toggleSavedNotice(noticeId: String) {
        prefs.toggleSavedNotice(noticeId)
    }

    /** Epoch millis of the most recent successful timetable or notice sync, 0 before first sync. */
    fun observeLastSyncedAtMillis(): Flow<Long> =
        prefs.lastSyncTimestamps.map { (timetable, notices) -> maxOf(timetable, notices) }

    suspend fun markNoticeRead(noticeId: String) {
        val userId = authManager.currentUserId()?.takeIf { it.isNotBlank() } ?: return
        val now = System.currentTimeMillis()
        noticeReadStateDao.upsertReadStates(
            listOf(NoticeReadStateEntity(noticeId, userId, now))
        )
        // Keep the legacy local flag aligned for older consumers; UI state uses
        // the new user-scoped table exclusively.
        noticeDao.markNoticeAsRead(noticeId)
        supabaseSync.uploadReadNoticeIds(userId, listOf(noticeId))
    }

    suspend fun markNoticeUnread(noticeId: String) {
        val userId = authManager.currentUserId()?.takeIf { it.isNotBlank() } ?: return
        noticeReadStateDao.deleteReadState(userId, noticeId)
        noticeDao.markNoticeAsUnread(noticeId)
        supabaseSync.deleteReadNoticeId(userId, noticeId)
    }

    suspend fun markAllNoticesRead(sectionKey: String) {
        val userId = authManager.currentUserId()?.takeIf { it.isNotBlank() } ?: return
        val ids = noticeDao.getVisibleNoticeIds(sectionKey)
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        noticeReadStateDao.upsertReadStates(
            ids.map { NoticeReadStateEntity(it, userId, now) }
        )
        noticeDao.markAllAsRead(sectionKey)
        supabaseSync.uploadReadNoticeIds(userId, ids)
    }

    /**
     * Upload a notice attachment into the existing authenticated CampusOne storage bucket.
     * The uploaded URL is saved with the notice row so every user sees the same attachment.
     */
    suspend fun resolveNoticeAttachmentUrl(url: String): Result<String> =
        fileStore.createSignedUrl(url)

    suspend fun downloadNoticeAttachment(url: String): Result<ByteArray> {
        // Public university PDFs are immutable by hash. Never send credentials to the source.
        val source = context.getSharedPreferences("official_sources", Context.MODE_PRIVATE)
            .getString(url, null)
        if (source == null && (url.startsWith("https://hnbgu.ac.in/sites/default/files/") ||
                url.startsWith("https://www.hnbgu.ac.in/sites/default/files/")) &&
            url.substringBefore('?').substringBefore('#').endsWith(".pdf", ignoreCase = true)
        ) {
            return withContext(Dispatchers.IO) {
                runCatching { requireNotNull(OfficialPdfSource.fetch(url, null)) }
            }
        }
        if (source != null) {
            val expected = url.substringAfterLast('/').removeSuffix(".pdf")
            val bytes = withContext(Dispatchers.IO) {
                runCatching { OfficialPdfSource.fetch(source, expected) }.getOrNull()
            }
            if (bytes != null) return Result.success(bytes)
        }
        return fileStore.createSignedUrl(url).fold(
            onSuccess = { signedUrl -> fileStore.download(signedUrl) },
            onFailure = { error ->
                // Only Storage Worker URLs may be read without a signed link; never
                // send the bearer token to an arbitrary host.
                if (fileStore.isWorkerUrl(url)) fileStore.download(url)
                else Result.failure(error)
            }
        )

    }

    suspend fun uploadNoticeAttachment(contentUri: String, mimeType: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uid = authManager.currentUserId()?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Sign in before uploading an attachment")
                val uri = Uri.parse(contentUri)
                val suppliedType = mimeType.substringBefore(';').trim().lowercase()
                val isPdf = suppliedType == "application/pdf" ||
                    uri.lastPathSegment?.endsWith(".pdf", ignoreCase = true) == true
                val isImage = suppliedType.startsWith("image/")
                require(isPdf || isImage) { "Choose a PDF or image file" }

                val contentType = if (isPdf) "application/pdf" else suppliedType.ifBlank { "image/jpeg" }
                val extension = if (isPdf) {
                    "pdf"
                } else {
                    when (contentType.substringAfter('/', "jpeg").substringBefore('+')) {
                        "jpeg", "jpg" -> "jpg"
                        "png" -> "png"
                        "webp" -> "webp"
                        else -> "img"
                    }
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("The selected file could not be read")
                require(bytes.isNotEmpty()) { "The selected file is empty" }
                require(bytes.size <= 10 * 1024 * 1024) { "Notice attachments must be 10 MB or smaller" }

                val path = "notices/$uid/notice_${System.currentTimeMillis()}_${java.util.UUID.randomUUID()}.$extension"
                fileStore.upload(
                    bucket = StorageBuckets.STUDY_RESOURCES,
                    path = path,
                    bytes = bytes,
                    contentType = contentType
                ) { }.getOrThrow()
            }
        }

    /**
     * CR / Moderator action: Post a new announcement to the section Notice Board.
     * The creator identity is derived from the active Supabase authenticated
     * user UUID (auth.uid()), never from a cached profile ID, so a user can
     * never impersonate another uploader.
     */
    suspend fun postNotice(
        profile: UserProfile,
        title: String,
        body: String,
        attachmentUrl: String?,
        attachmentType: AttachmentType,
        isPinned: Boolean,
        category: String = "GENERAL",
        priority: String = "NORMAL",
        isOfficial: Boolean = false,
        noticeId: String? = null,
        audienceTarget: AudienceTarget = AudienceTarget.forProfile(profile)
    ): kotlin.Result<Unit> = runCatching {
        require(
            profile.role == UserRole.CR ||
                profile.role == UserRole.ADMIN ||
                profile.role == UserRole.MODERATOR
        ) {
            "Only CRs, Moderators or Admins can post announcements."
        }
        require(audienceTarget.isValid()) { "Choose a complete audience before publishing." }
        require(audienceTarget.canBePublishedBy(profile)) {
            "Your account can only publish within its assigned academic scope."
        }
        require(!isOfficial || profile.role == UserRole.ADMIN) {
            "Only administrators can publish official announcements."
        }
        val targetSectionKey = if (audienceTarget.shouldUseSharedFeed(profile)) "global" else profile.sectionKey
        val now = System.currentTimeMillis()
        val resolvedNoticeId = noticeId?.takeIf { it.isNotBlank() }
            ?: java.util.UUID.randomUUID().toString()
        // Derive creator identity from the active Supabase authenticated user UUID,
        // never from a stale cached profile ID. This prevents impersonation.
        val authUid = authManager.currentUserId() ?: throw IllegalStateException("Not signed in to Supabase")
        val entity = NoticeEntity(
            id = resolvedNoticeId,
            sectionKey = targetSectionKey,
            title = title.trim(),
            body = body.trim(),
            attachmentUrl = attachmentUrl?.takeIf { it.isNotBlank() },
            attachmentType = attachmentType,
            isPinned = isPinned,
            category = category,
            priority = priority,
            isOfficial = isOfficial,
            authorUid = authUid,
            authorName = profile.name.ifBlank { "CampusOne" },
            authorRole = profile.role,
            createdAtMillis = now,
            isRead = true,
            audienceJson = audienceTarget.toJson()
        )
        noticeDao.upsertNotices(listOf(entity))

        // Supabase is the shared source of truth for notices.
        if (supabaseSync.isSyncedEnabled()) {
            val uploaded = supabaseSync.uploadNotices(targetSectionKey, listOf(mapOf<String, Any>(
                "id" to entity.id,
                "section_key" to targetSectionKey,
                "title" to entity.title,
                "body" to entity.body,
                "attachment_url" to (entity.attachmentUrl ?: ""),
                "attachment_type" to entity.attachmentType.name,
                "is_pinned" to entity.isPinned,
                "is_hidden" to false,
                "category" to entity.category,
                "priority" to entity.priority,
                "is_official" to entity.isOfficial,
                "author_uid" to authUid,
                "author_name" to entity.authorName,
                "author_role" to entity.authorRole.name,
                "created_at" to entity.createdAtMillis,
                "updated_at" to now,
                "is_read" to entity.isRead,
                "audience" to audienceTarget.toRemoteObject()
            )))
            check(uploaded) { "Notice could not be published to the shared campus feed" }

            // Every authorized publisher sends a push to the exact notice audience.
            // Admin/Moderator target the college; CR targets only their section.
            val shouldPush = profile.role in listOf(UserRole.ADMIN, UserRole.MODERATOR, UserRole.CR)
            if (shouldPush) {
                supabaseSync.sendPushNotification(
                    title = entity.title,
                    body = entity.body,
                    category = if (isOfficial) "announcement" else "notice",
                    targetType = "NOTICE",
                    targetId = entity.id,
                    sectionKey = targetSectionKey,
                    audienceTarget = audienceTarget
                )
            }
        }
    }

    /**
     * Full sync invoked by WorkManager when network is connected.
     * Syncs timetable, notices, and attendance delta. Returns true if timetable changed.
     */
    suspend fun performFullSync(): Boolean {
        if (!supabaseSync.isSyncedEnabled()) return false
        val profile = prefs.userProfile.first()
        val sectionKey = profile.sectionKey
        val uid = authManager.currentUserId() ?: return false
        if (profile.uid != uid) return false
        val coreKey = SyncPolicy.coreKey(uid, sectionKey)
        val timetableKey = SyncPolicy.timetableKey(uid, sectionKey)

        var timetableChanged = false
        runIndependentSyncSteps(listOf(
            {
                val timetableDue = SyncPolicy.isOlderThan(
                    System.currentTimeMillis(),
                    syncStateStore.lastFullAt(timetableKey),
                    SyncPolicy.TIMETABLE_MAX_AGE_MILLIS
                )
                if (timetableDue) {
                    timetableChanged = syncTimetable(profile, sectionKey, strict = true)
                    if (timetableChanged) {
                        syncStateStore.markFullSync(timetableKey, null, System.currentTimeMillis())
                    }
                }
            },
            {
                val now = System.currentTimeMillis()
                // This is the same scope used by seedSectionData; opening a
                // refreshed screen must not cause another worker network check.
                if (!SyncPolicy.withinCheckInterval(now, syncStateStore.lastCheckAt(coreKey))) {
                    val fingerprint = try {
                        supabaseSync.fetchSyncFingerprint(sectionKey, profile.collegeId)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null // Optional fingerprint: download the full snapshot instead.
                    }
                    val noticesAction = SyncPolicy.decide(
                        now = System.currentTimeMillis(),
                        lastFullAt = syncStateStore.lastFullAt(coreKey),
                        storedFingerprint = syncStateStore.fingerprint(coreKey),
                        serverFingerprint = fingerprint?.let { SyncPolicy.fingerprintOf(it, SyncPolicy.CORE_FINGERPRINT_KEYS) },
                        force = false
                    )
                    if (noticesAction == SyncPolicy.Action.DOWNLOAD && syncNotices(sectionKey, strict = true)) {
                        val fp = fingerprint?.let { SyncPolicy.fingerprintOf(it, SyncPolicy.CORE_FINGERPRINT_KEYS) }
                        syncStateStore.markFullSync(coreKey, fp, System.currentTimeMillis())
                    } else if (noticesAction == SyncPolicy.Action.SKIP) {
                        syncStateStore.markChecked(coreKey, now)
                    }
                }
            },
            {
                if (profile.syncAttendanceToCloud && profile.uid.isNotBlank() && supabaseSync.isSyncedEnabled()) {
                    attendanceMutex.withLock {
                        // Deletes must finish before uploading newer unsynced rows.
                        flushPendingAttendanceDeletesLocked(strict = true)
                        val unsynced = attendanceDao.getUnsyncedLogs(profile.uid)
                        unsynced.chunked(100).forEach { batch -> pushAttendanceLogs(batch, strict = true) }
                    }
                }
            }
        ))

        return timetableChanged
    }

    /**
     * Background delta sync invoked by WorkManager when network is connected.
     * Syncs unsynced attendance logs to Supabase.
     */
    suspend fun performDeltaSync() {
        val profile = prefs.userProfile.first()
        val sectionKey = profile.sectionKey

        // Push unsynced personal attendance logs to Supabase
        if (profile.syncAttendanceToCloud && profile.uid.isNotBlank() && supabaseSync.isSyncedEnabled()) {
            attendanceMutex.withLock {
                // Deletes first, so a cleared class is not uploaded again from an older snapshot.
                flushPendingAttendanceDeletesLocked(strict = false)
                val unsynced = attendanceDao.getUnsyncedLogs(profile.uid)
                unsynced.chunked(100).forEach { batch -> pushAttendanceLogs(batch) }
            }
        }
    }

    /** Claims pre-owner-scoping attendance rows for the signed-in account. */
    suspend fun claimLegacyAttendance(uid: String) {
        if (uid.isBlank()) return
        attendanceDao.claimUnscopedLogs(uid)
    }

    /** Wipes Room and account-scoped preferences when the Google account changes. */
    suspend fun clearAccountScopedData() {
        withContext(Dispatchers.IO) {
            database.clearAllTables()
            prefs.clearUserScoped()
            syncStateStore.clearAll()
            supabaseSync.clearAccountCaches()
            (supabaseClient as? HttpSupabaseClient)?.clearCaches()
        }
    }
}
