package `in`.campusone.app.data.remote

import android.content.Context
import android.util.Log
import `in`.campusone.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.repository.ClassStatusRemote
import `in`.campusone.app.util.TimestampUtils
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseSyncRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabaseClient: SupabaseClient,
    private val authManager: AuthManager,
    private val publicEdgeCache: PublicEdgeCacheClient
) : ClassStatusRemote {

    private val currentUserId: String?
        get() = authManager.currentUserId()

    private val lastObservedUserId = java.util.concurrent.atomic.AtomicReference<String?>(null)

    /** Check if Supabase is configured and user is signed in. */
    fun isSyncedEnabled(): Boolean = currentUserId != null

    /** Clears account-scoped sync caches on sign-out or account switch. */
    fun clearAccountCaches() {
        lastObservedUserId.set(null)
        context.getSharedPreferences("notice_manifest_v1", Context.MODE_PRIVATE).edit().clear().apply()
        context.getSharedPreferences("notice_read_cursor_v1", Context.MODE_PRIVATE).edit().clear().apply()
        publicEdgeCache.clearCache()
    }

    private fun ensureAccountScope(uid: String) {
        val previous = lastObservedUserId.getAndSet(uid)
        if (previous != null && previous != uid) {
            context.getSharedPreferences("notice_manifest_v1", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("notice_read_cursor_v1", Context.MODE_PRIVATE).edit().clear().apply()
            publicEdgeCache.clearCache()
        }
    }

    /** Non-destructive edge-cached public notices read (never used alone to delete Room rows). */
    suspend fun fetchPublicNoticesFromEdge(): Result<List<Map<String, Any>>> {
        if (!publicEdgeCache.isConfigured()) {
            return Result.failure(IllegalStateException("Public cache URL not configured"))
        }
        val uid = currentUserId
        if (uid != null) ensureAccountScope(uid)
        val rows = publicEdgeCache.fetchPublicNotices()
            ?: return Result.failure(IllegalStateException("Public notice cache unavailable"))
        if (uid != null && currentUserId != uid) {
            return Result.failure(IllegalStateException("Session changed"))
        }
        return Result.success(PublicCachePolicy.dedupeByKey(rows, keyField = "id"))
    }

    /** Non-destructive edge-cached public academic calendar read (never replaces scoped origin). */
    suspend fun fetchPublicCalendarFromEdge(): Result<List<Map<String, Any>>> {
        if (!publicEdgeCache.isConfigured()) {
            return Result.failure(IllegalStateException("Public cache URL not configured"))
        }
        val uid = currentUserId
        if (uid != null) ensureAccountScope(uid)
        val rows = publicEdgeCache.fetchPublicAcademicCalendar()
            ?: return Result.failure(IllegalStateException("Public calendar cache unavailable"))
        if (uid != null && currentUserId != uid) {
            return Result.failure(IllegalStateException("Session changed"))
        }
        return Result.success(PublicCachePolicy.dedupeByKey(rows, keyField = "source_key"))
    }

    private val downloadFailures = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * Number of failed bulk downloads since process start. Sync code reads it
     * before and after a run and only records "synced" when it did not move,
     * because the download helpers below return an empty list on failure.
     */
    fun downloadFailureCount(): Int = downloadFailures.get()

    private fun noteDownloadFailure(response: SupabaseResponse) {
        if (!response.isSuccess) downloadFailures.incrementAndGet()
    }

    /**
     * One tiny request that returns an md5 per synced table (see migration
     * 202612050001_sync_fingerprint.sql). Null when the RPC is unavailable
     * (not migrated yet, offline): callers then fall back to downloading.
     */
    suspend fun fetchSyncFingerprint(sectionKey: String, collegeId: String): Map<String, String>? {
        if (!isSyncedEnabled()) return null
        val response = supabaseClient.rpc(
            "campusone_sync_fingerprint",
            mapOf("p_section_key" to sectionKey, "p_college_id" to collegeId)
        )
        if (!response.isSuccess) {
            logFailure("sync fingerprint", response.error)
            return null
        }
        val raw = response.data as? Map<*, *> ?: return null
        val out = HashMap<String, String>()
        for ((key, value) in raw) {
            if (key is String && value is String) out[key] = value
        }
        return out.takeIf { it.isNotEmpty() }
    }

    companion object {
        /** Upper bound on rows pulled for any admin listing. */
        const val ADMIN_PAGE_LIMIT = 500
        /** Keep a rolling one-year notice archive on student devices. */
        const val NOTICE_HISTORY_DAYS = 365
        /** Cap for the notice feed pulled per sync (newest first). */
        const val NOTICE_DOWNLOAD_LIMIT = 300
        private const val HISTORY_DAY_MILLIS = 86_400_000L
        private const val TAG = "CampusOneSync"
        private val LEGACY_NOTICE_COLUMNS = setOf(
            "id", "section_key", "title", "body", "attachment_url",
            "attachment_type", "is_pinned", "author_uid", "author_name",
            "author_role", "created_at", "is_read"
        )
        private const val NOTICE_READ_BUCKET_PAGE_SIZE = 16
        private const val AUDIT_LOG_COLUMNS =
            "id,actor_id,actor_email,action,target_type,target_id,detail,result,created_at"
        private const val PROFILE_LIST_COLUMNS =
            "id,full_name,email,role,college_id,college_name,course_id,course_name," +
                "semester,section,moderator_scope,is_moderator_approved,verified_role," +
                "is_suspended,onboarding_completed,created_at,updated_at"
        private const val ASSIGNMENT_COLUMNS =
            "id,section_key,subject_id,subject_tag,title,description,priority," +
                "due_date_epoch_millis,due_date_formatted,reminder_enabled," +
                "remind_1_day_before,remind_2_hours_before,is_completed," +
                "is_shared_by_cr_or_teacher,is_added_to_personal_list,shared_source_id," +
                "author_name,is_synced,created_at,updated_at,audience," +
                "source_document_key,source_item_key,source_url,source_hash," +
                "is_official,extraction_confidence"
        private const val EXAM_COLUMNS =
            "id,section_key,subject_id,subject_name,subject_code,exam_title," +
                "exam_date_epoch_millis,exam_date_iso,exam_time_formatted," +
                "exam_date_formatted,room_or_center,reminder_enabled," +
                "published_by_cr_or_teacher,updated_at,audience,source_document_key," +
                "source_item_key,source_url,source_hash,is_official,extraction_confidence"
        private const val STUDY_RESOURCE_COLUMNS =
            "id,section_key,subject_id,subject_name,semester,title,category,exam_year," +
                "file_url,file_type,file_size_bytes,file_hash,uploader_uid,uploader_name," +
                "show_uploader_name,upvotes,report_count,is_flagged,is_hidden," +
                "is_approved_by_cr,upload_status,created_at,updated_at,audience,is_pinned"
        private const val COMMUNITY_POST_COLUMNS =
            "id,college_id,author_uid,author_name,author_role,category,title,body," +
                "like_count,comment_count,report_count,is_hidden,created_at,updated_at"
        private const val COMMUNITY_COMMENT_COLUMNS =
            "id,post_id,author_uid,author_name,author_role,body,is_hidden,created_at"
    }

    /** Authoritative identity/permission snapshot returned by the database. */
    data class AdminState(
        val role: String,
        val isOwner: Boolean,
        val isSuspended: Boolean,
        val permissions: Set<String>
    ) {
        fun can(permission: String): Boolean = isOwner || permission in permissions
    }

    // =========================================================================
    // PROFILES SYNC
    // =========================================================================
    suspend fun uploadProfile(
        uid: String,
        name: String,
        email: String,
        role: String,
        collegeId: String,
        collegeName: String,
        courseId: String,
        courseName: String,
        semester: Int,
        section: String,
        moderatorScope: String = "",
        isModeratorApproved: Boolean = false,
        onboardingCompleted: Boolean = false
    ): Boolean {
        if (!isSyncedEnabled()) return false
        return runCatching {
            supabaseClient.from("profiles").upsert(mapOf(
                "id" to uid,
                "full_name" to name,
                "email" to email,
                "role" to role,
                "college_id" to collegeId.ifBlank { "hnbgu" },
                "college_name" to collegeName.ifBlank { "HNB Garhwal University (A Central University)" },
                "course_id" to courseId,
                "course_name" to courseName,
                "semester" to semester,
                "section" to section,
                "moderator_scope" to moderatorScope,
                "is_moderator_approved" to isModeratorApproved,
                "onboarding_completed" to onboardingCompleted,
                "updated_at" to System.currentTimeMillis()
            ))
            true
        }.getOrDefault(false)
    }

    suspend fun downloadProfile(uid: String): Map<String, Any>? {
        if (!isSyncedEnabled()) return null
        val result = supabaseClient.from("profiles").select("id,full_name,email,role,college_id,college_name,course_id,course_name,semester,section,moderator_scope,is_moderator_approved,verified_role,is_suspended,onboarding_completed,updated_at").eq("id", uid).execute()
        return (result.data as? List<Map<String, Any>>)?.firstOrNull()
    }

    /**
     * Updates only student-editable academic fields.
     * Role, email, moderation scope and approval flags are deliberately excluded.
     */
    suspend fun updateAcademicProfile(
        uid: String,
        name: String,
        collegeName: String,
        courseId: String,
        courseName: String,
        semester: Int,
        section: String
    ): Boolean {
        if (!isSyncedEnabled() || authManager.currentUserId() != uid) return false
        if (name.isBlank() || courseId.isBlank() || semester !in 1..8 || section !in setOf("A", "B", "C")) {
            return false
        }
        val result = supabaseClient.from("profiles")
            .eq("id", uid)
            .update(
                mapOf(
                    "full_name" to name.trim(),
                    "college_name" to collegeName,
                    "course_id" to courseId,
                    "course_name" to courseName,
                    "semester" to semester,
                    "section" to section,
                    "onboarding_completed" to true,
                    "updated_at" to System.currentTimeMillis()
                )
            )
        return result.isSuccess
    }

    // =========================================================================
    // SERVER-VERIFIED ADMIN OPERATIONS
    // Every privileged mutation goes through a SECURITY DEFINER function that
    // checks the caller's permission server-side and writes an audit row.
    // =========================================================================

    /** Reads the caller's authoritative role/permission set from the database. */
    suspend fun fetchAdminState(): AdminState? {
        if (!isSyncedEnabled()) return null
        val response = supabaseClient.rpc("campusone_my_admin_state")
        if (!response.isSuccess) return null
        val map = response.data as? Map<String, Any> ?: return null
        if (map["signedIn"] != true) return null
        // parseRpcJson converts the top-level object only. Nested arrays remain JSONArray.
        val permissions = when (val raw = map["permissions"]) {
            is org.json.JSONArray -> (0 until raw.length()).mapNotNull { raw.opt(it) as? String }.toSet()
            is List<*> -> raw.filterIsInstance<String>().toSet()
            else -> emptySet()
        }
        return AdminState(
            role = map["role"] as? String ?: "STUDENT",
            isOwner = map["isOwner"] == true,
            isSuspended = map["isSuspended"] == true,
            permissions = permissions
        )
    }

    suspend fun bootstrapProfile(name: String, email: String): Boolean {
        if (!isSyncedEnabled()) return false
        return runCatching {
            val response = supabaseClient.rpc(
                "campusone_bootstrap_profile",
                mapOf("p_name" to name, "p_email" to email)
            )
            response.isSuccess && (response.data as? Map<String, Any>)?.get("ok") == true
        }.getOrDefault(false)
    }

    suspend fun adminSetRole(uid: String, role: String): Boolean =
        callAdmin("admin_set_role", mapOf("p_uid" to uid, "p_role" to role))

    suspend fun adminApproveRoleRequest(requestId: String): Boolean =
        callAdmin("admin_approve_role_request", mapOf("p_request" to requestId))

    suspend fun adminRejectRoleRequest(requestId: String): Boolean =
        callAdmin("admin_reject_role_request", mapOf("p_request" to requestId))

    suspend fun adminSetSuspended(uid: String, suspended: Boolean): Boolean =
        callAdmin("admin_set_suspended", mapOf("p_uid" to uid, "p_suspended" to suspended))

    suspend fun adminSetModeratorScope(uid: String, scope: String): Boolean =
        callAdmin("admin_set_moderator_scope", mapOf("p_uid" to uid, "p_scope" to scope.trim()))

    suspend fun adminListModerators(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val response = supabaseClient.rpc("admin_list_moderators")
        if (!response.isSuccess) {
            logFailure("admin moderator roster", response.error)
            return emptyList()
        }
        // SETOF functions return a top-level array. The HTTP RPC parser keeps these as JSON text.
        val rows = when (val raw = response.data) {
            is String -> runCatching { noticeJson(org.json.JSONArray(raw)) }.getOrNull()
            is org.json.JSONArray -> noticeJson(raw)
            else -> raw
        }
        @Suppress("UNCHECKED_CAST")
        return (rows as? List<*>)?.mapNotNull { it as? Map<String, Any> }.orEmpty()
    }

    suspend fun adminDeleteUser(uid: String): Boolean =
        callAdmin("admin_delete_user", mapOf("p_uid" to uid))

    suspend fun adminModerateContent(targetType: String, targetId: String, action: String): Boolean =
        callAdmin(
            "admin_moderate_content",
            mapOf("p_target_type" to targetType, "p_target_id" to targetId, "p_action" to action)
        )

    suspend fun adminUpdateSettings(settings: Map<String, Any>): Boolean =
        callAdmin("admin_update_settings", mapOf("p_settings" to settings))

    suspend fun ownerRecoverAdmin(): Boolean =
        callAdmin("owner_recover_admin")

    private suspend fun callAdmin(function: String, params: Map<String, Any> = emptyMap()): Boolean {
        if (!isSyncedEnabled()) return false
        val response = supabaseClient.rpc(function, params)
        if (!response.isSuccess) return false
        return (response.data as? Map<String, Any>)?.get("ok") == true
    }

    suspend fun downloadAuditLogs(limit: Int = 200): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("audit_logs")
            .select(AUDIT_LOG_COLUMNS)
            .order("created_at", ascending = false)
            .limit(limit)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    /**
     * Owner-only monitor telemetry. Database RLS is the final authority; a modified
     * APK cannot read these rows unless the authenticated caller is the owner.
     */
    suspend fun downloadHnbguMonitorRuns(limit: Int = 12): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("hnbgu_monitor_runs")
            .select("id,status,trigger_type,workflow_run_id,workflow_run_number,workflow_name,workflow_url,commit_sha,started_at,finished_at,heartbeat_at,sources_total,pages_ok,pages_failed,records_discovered,notices_new,notices_updated,notices_unchanged,pdfs_downloaded,pdfs_failed,academic_scans,academic_events,notifications_queued,notifications_sent,notifications_failed,errors_count,ai_providers_configured,ai_models_used,summary,last_error")
            .order("started_at", ascending = false)
            .limit(limit.coerceIn(1, 50))
            .readTimeout(45_000)
            .execute()
        if (!result.isSuccess) throw IllegalStateException(result.error ?: "Monitor run query failed")
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadHnbguMonitorEvents(runId: String, limit: Int = 80): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("hnbgu_monitor_run_events")
            .select("id,run_id,level,stage,message,created_at")
            .eq("run_id", runId)
            .order("created_at", ascending = true)
            .limit(limit.coerceIn(1, 160))
            .readTimeout(45_000)
            .execute()
        if (!result.isSuccess) throw IllegalStateException(result.error ?: "Monitor event query failed")
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadHnbguMonitorItems(runId: String, limit: Int = 40): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("hnbgu_monitor_run_items")
            .select("id,run_id,source_key,title,source_page_url,source_url,document_url,published_at_text,decision,category,importance,notify_students,audience,audience_scope,routing_reason,importance_reason,notify_reason,source_hash,pdf_bytes,ai_status,ai_provider,ai_model,result_reason,error,created_at")
            .eq("run_id", runId)
            .order("created_at", ascending = false)
            .limit(limit.coerceIn(1, 120))
            .readTimeout(45_000)
            .execute()
        if (!result.isSuccess) throw IllegalStateException(result.error ?: "Monitor item query failed")
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun ownerDirectoryPage(
        uid: String, term: String, role: String, status: String, after: String
    ): Pair<List<Map<String, Any>>, Boolean> {
        check(uid.isNotBlank() && currentUserId == uid)
        val response = supabaseClient.rpc("campusone_owner_profiles", mapOf(
            "p_query" to term.trim(), "p_role" to role, "p_status" to status, "p_after" to after
        ))
        check(response.isSuccess && currentUserId == uid)
        val data = response.data as? Map<*, *> ?: error("Directory response missing")
        val raw = data["rows"] as? org.json.JSONArray ?: error("Directory rows missing")
        val more = data["more"] as? Boolean ?: error("Missing directory cursor flag")
        require(raw.length() in 0..50 && (!more || raw.length() == 50))
        @Suppress("UNCHECKED_CAST")
        val rows = List(raw.length()) { noticeJson(raw.getJSONObject(it)) as Map<String, Any> }
        return rows to more
    }

    suspend fun ownerSecurityPage(uid: String, before: Long?, id: String?): OwnerSecurityPage {
        check(uid.isNotBlank() && currentUserId == uid)
        val args = mutableMapOf<String, Any>()
        if (before != null && id != null) {
            args["p_before"] = before
            args["p_id"] = id
        }
        val response = supabaseClient.rpc("owner_security_page", args)
        check(response.isSuccess && currentUserId == uid)
        val data = response.data as? Map<*, *> ?: error("Missing security inbox")
        val raw = data["rows"] as? org.json.JSONArray ?: error("Missing security alerts")
        val rows = (0 until raw.length()).map { index ->
            val row = raw.getJSONObject(index)
            OwnerSecurityAlert(row.getString("id"), row.getString("kind"), row.getString("title"),
                row.getString("detail"), row.getLong("created_at"),
                if (row.isNull("read_at")) null else row.getLong("read_at"))
        }
        return OwnerSecurityPage(rows, data["more"] == true)
    }

    suspend fun markOwnerSecurityRead(uid: String, id: String): Boolean {
        check(uid.isNotBlank() && currentUserId == uid)
        val result = supabaseClient.rpc("owner_security_mark_read", mapOf("p_id" to id))
        return result.isSuccess && currentUserId == uid &&
            (result.data == true || result.data == "true")
    }

    suspend fun deliveryDashboard(uid: String): DeliveryDashboard {
        check(uid.isNotBlank() && currentUserId == uid)
        val response = supabaseClient.rpc("owner_monitor_delivery_status")
        check(response.isSuccess && currentUserId == uid)
        return decodeDeliveryDashboard(response.data as? Map<*, *> ?: error("Missing monitor status"))
    }

    suspend fun requestStudyDraft(uid: String, url: String, topic: String): Boolean {
        check(uid.isNotBlank() && currentUserId == uid)
        val response = supabaseClient.rpc("owner_request_study_draft",
            mapOf("p_url" to url, "p_topic" to topic))
        check(response.isSuccess && currentUserId == uid)
        return response.data == true || response.data == "true"
    }

    suspend fun deliveryAction(uid: String, action: String, id: String?): Boolean {
        check(uid.isNotBlank() && currentUserId == uid)
        val args = mutableMapOf<String, Any>("p_action" to action)
        if (id != null) args["p_id"] = id
        val response = supabaseClient.rpc("owner_monitor_delivery_action", args)
        return response.isSuccess && currentUserId == uid && (response.data == true || response.data == "true")
    }

    suspend fun downloadOwnerOverview(uid: String): OwnerOverview {
        check(uid.isNotBlank() && currentUserId == uid)
        val response = supabaseClient.rpc("campusone_owner_overview")
        if (!response.isSuccess) {
            Log.w("OwnerOverview", "Overview RPC failed with HTTP ${response.statusCode}")
            error("Owner overview request failed")
        }
        check(currentUserId == uid)
        val data = response.data as? Map<*, *> ?: error("Missing owner totals")
        val rows = data["days"] as? org.json.JSONArray ?: error("Missing owner trend")
        require(rows.length() == 30)
        val days = List(rows.length()) { i ->
            val row = rows.getJSONArray(i)
            require(row.length() == OwnerMetric.entries.size)
            List(row.length()) { column -> row.get(column) }
        }
        return decodeOwnerOverview(data, days)
    }

    /** Bounded, RLS-scoped owner or moderator page. No successful empty result on session failure. */
    suspend fun downloadAcademicReviewPage(
        userId: String,
        assignedOnly: Boolean,
        cursor: AcademicReviewCursor? = null
    ): AcademicReviewPage {
        check(userId.isNotBlank() && currentUserId == userId) { "Academic review account unavailable" }
        val limit = if (assignedOnly) 40 else 24
        val args = mutableMapOf<String, Any>("p_assigned_only" to assignedOnly, "p_limit" to limit)
        cursor?.let {
            args["p_before_created_at"] = it.createdAt
            args["p_before_id"] = it.id
        }
        val result = supabaseClient.rpc("campusone_academic_review_page", args)
        check(result.isSuccess) { result.error ?: "Academic review page unavailable" }
        check(currentUserId == userId) { "Academic review account changed" }
        val payload = result.data as? Map<*, *> ?: error("Invalid academic review response")
        val raw = payload["rows"] as? org.json.JSONArray ?: error("Missing academic review rows")
        val rows = (0 until raw.length()).map { index ->
            @Suppress("UNCHECKED_CAST")
            (noticeJson(raw.getJSONObject(index)) as Map<String, Any>)
        }
        return decodeAcademicReviewPage(payload, rows, limit)
    }

    suspend fun downloadAcademicReviewModerators(): List<Map<String, Any>> =
        adminListModerators().filter { row ->
            row["role"]?.toString()?.equals("MODERATOR", ignoreCase = true) == true &&
                row["is_moderator_approved"] == true &&
                row["is_suspended"] != true &&
                row["college_id"]?.toString() == "hnbgu"
        }

    suspend fun assignAcademicReview(id: String, moderatorId: String): Boolean =
        academicReviewRpc(
            "campusone_assign_academic_review",
            mapOf("p_review_id" to id, "p_moderator_id" to moderatorId)
        )

    suspend fun startAcademicReview(id: String): Boolean =
        academicReviewRpc("campusone_start_academic_review", mapOf("p_review_id" to id))

    suspend fun submitAcademicReview(
        id: String,
        moderatorNote: String,
        moderatorResponse: Map<String, Any> = emptyMap()
    ): Boolean = academicReviewRpc(
        "campusone_submit_academic_review",
        mapOf(
            "p_review_id" to id,
            "p_moderator_note" to moderatorNote,
            "p_moderator_response" to moderatorResponse
        )
    )

    suspend fun resolveAcademicReview(id: String, ownerFeedback: String = ""): Boolean =
        academicReviewRpc(
            "campusone_resolve_academic_review",
            mapOf("p_review_id" to id, "p_owner_feedback" to ownerFeedback)
        )

    private suspend fun academicReviewRpc(function: String, args: Map<String, Any>): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.rpc(function, args)
        if (!result.isSuccess) {
            logFailure("academic review $function", result.error)
            return false
        }
        return (result.data as? Map<*, *>)?.get("ok") == true
    }

    /** Dismiss an uncertain proposal. This is distinct from completing a moderator task. */
    suspend fun dismissAcademicReview(id: String): Boolean {
        if (!isSyncedEnabled() || id.isBlank()) return false
        val result = supabaseClient.from("academic_content_review_queue")
            .eq("id", id)
            .eq("status", "PENDING")
            .update(mapOf("status" to "REJECTED", "updated_at" to System.currentTimeMillis()))
        if (!result.isSuccess) {
            logFailure("academic review dismissal", result.error)
            return false
        }
        return true
    }

    suspend fun downloadContentReports(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("content_reports")
            .select("*")
            .order("created_at", ascending = false)
            .limit(ADMIN_PAGE_LIMIT)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    /** Files a report against a content item in the central moderation queue. */
    suspend fun submitContentReport(targetType: String, targetId: String, reason: String): Boolean {
        if (!isSyncedEnabled()) return false
        val uid = currentUserId ?: return false
        val result = supabaseClient.from("content_reports").insert(mapOf(
            "target_type" to targetType,
            "target_id" to targetId,
            "reason" to reason,
            "reporter_id" to uid,
            "reporter_email" to (authManager.currentUserEmail() ?: ""),
            "status" to "PENDING",
            "created_at" to System.currentTimeMillis()
        ))
        return result.isSuccess
    }

    suspend fun downloadPlatformSettings(): Map<String, Any>? {
        if (!isSyncedEnabled()) return null
        val result = supabaseClient.from("platform_settings")
            .select("*")
            .eq("id", "global")
            .execute()
        return (result.data as? List<Map<String, Any>>)?.firstOrNull()
    }

    suspend fun downloadAllProfiles(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("profiles")
            .select(PROFILE_LIST_COLUMNS)
            .order("updated_at", ascending = false)
            .limit(ADMIN_PAGE_LIMIT)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    /**
     * Repairs the profile directory so every registered auth user has a row.
     * Server-side, permission-checked and idempotent; a missing function is a
     * no-op so older databases keep working until the migration is applied.
     */
    suspend fun syncRegisteredProfiles(): Boolean =
        callAdmin("campusone_admin_sync_profiles")

    /**
     * Read-only view of the legacy roster kept by the previous backend. Used to
     * avoid under-counting registrations that have no profile row yet.
     */
    suspend fun downloadLegacyStudents(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("students")
            .select("id,email,full_name,role,course,created_at,updated_at")
            .order("created_at", ascending = false)
            .limit(ADMIN_PAGE_LIMIT)
            .execute()
        if (!result.isSuccess) return emptyList()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadRoleRequests(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("role_requests")
            .select("*")
            .order("created_at", ascending = false)
            .limit(ADMIN_PAGE_LIMIT)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    /** Files a role-change request for the signed-in user; admins approve it via RPC. */
    suspend fun submitRoleRequest(uid: String, email: String, role: String, note: String): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("role_requests").insert(mapOf(
            "user_id" to uid,
            "email" to email,
            "requested_role" to role,
            "note" to note,
            "status" to "PENDING",
            "created_at" to System.currentTimeMillis()
        ))
        return result.isSuccess
    }

    suspend fun downloadFlaggedResources(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("study_resources")
            .select(STUDY_RESOURCE_COLUMNS)
            .or("is_flagged.eq.true,report_count.gt.0")
            .order("report_count", ascending = false)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadFlaggedClubs(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("clubs")
            .select("*")
            .eq("is_flagged", true)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadFlaggedEvents(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("campus_events")
            .select("*")
            .eq("is_flagged", true)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadFlaggedCommunityPosts(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("community_posts")
            .select(COMMUNITY_POST_COLUMNS)
            .or("report_count.gt.0,is_hidden.eq.true")
            .order("report_count", ascending = false)
            .limit(ADMIN_PAGE_LIMIT)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadFlaggedLostFound(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("lost_found_items")
            .select("*")
            .or("is_hidden.eq.true,report_count.gt.0")
            .order("report_count", ascending = false)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // NOTICES SYNC
    // =========================================================================
    suspend fun uploadNotices(sectionKey: String, notices: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || notices.isEmpty()) return false
        val result = supabaseClient.from("notices").upsert(notices)
        if (result.isSuccess) return true
        logFailure("notice upsert", result.error)
        // Never strip audience from a targeted notice on an older schema.
        // The migration must be applied before this payload can be published.
        if (notices.any { "audience" in it }) return false
        // Older deployments have not run the announcements migration yet.
        // Retry with only the columns every version of the table has so an
        // announcement is never silently lost.
        val legacy = notices.map { notice ->
            notice.filterKeys { it in LEGACY_NOTICE_COLUMNS }
        }
        val retry = supabaseClient.from("notices").upsert(legacy)
        if (!retry.isSuccess) logFailure("notice upsert (legacy columns)", retry.error)
        return retry.isSuccess
    }

    suspend fun deleteNotice(noticeId: String): Boolean =
        adminModerateContent("NOTICE", noticeId, "DELETE")

    suspend fun downloadNotices(sectionKey: String): Result<List<Map<String, Any>>> {
        if (!isSyncedEnabled()) return Result.success(emptyList())
        val result = supabaseClient.from("notices")
            .select("id,section_key,title,body,attachment_url,attachment_type,is_pinned,is_hidden,category,priority,is_official,author_uid,author_name,author_role,created_at,audience,source_url,source_origin")
            .eq("section_key", sectionKey)
            .order("created_at", ascending = false)
            .execute()
        if (!result.isSuccess) {
            logFailure("notice download", result.error)
            return Result.failure(IllegalStateException(safeError(result.error)))
        }
        return Result.success(result.data as? List<Map<String, Any>> ?: emptyList())
    }

    /**
     * Section notices plus global notices in ONE request (was two), newest
     * first, capped at [NOTICE_DOWNLOAD_LIMIT]. Same failure contract as
     * [downloadNotices]: a failure is a Result.failure, never an empty list.
     */
    suspend fun downloadSectionAndGlobalNotices(sectionKey: String): Result<List<Map<String, Any>>> {
        if (!isSyncedEnabled()) return Result.success(emptyList())
        val uid = currentUserId ?: return Result.failure(IllegalStateException("Session missing"))
        ensureAccountScope(uid)
        val manifest = try {
            loadNoticeManifest(sectionKey, uid)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null // Missing RPC or unusable cache: recover from a complete RLS-filtered snapshot.
        }
        if (uid != currentUserId) return Result.failure(IllegalStateException("Session changed"))
        if (manifest != null) return Result.success(PublicCachePolicy.dedupeByKey(manifest, keyField = "id"))
        // Full RLS fallback; never treat a public-only edge response as a complete snapshot.
        val result = supabaseClient.from("notices")
            .select("id,section_key,title,body,attachment_url,attachment_type,is_pinned,is_hidden,category,priority,is_official,author_uid,author_name,author_role,created_at,audience,source_url,source_origin")
            .or("section_key.eq.$sectionKey,section_key.eq.global")
            .gte("created_at", System.currentTimeMillis() - NOTICE_HISTORY_DAYS * HISTORY_DAY_MILLIS)
            .order("created_at", ascending = false)
            .limit(NOTICE_DOWNLOAD_LIMIT)
            .execute()
        if (uid != currentUserId) return Result.failure(IllegalStateException("Session changed"))
        if (!result.isSuccess) {
            logFailure("notice download", result.error)
            return Result.failure(SyncHttpException(result.statusCode))
        }
        val originRows = result.data as? List<Map<String, Any>> ?: emptyList()
        return Result.success(PublicCachePolicy.dedupeByKey(originRows, keyField = "id"))
    }

    // A cache entry can only be reused if the server still lists its exact digest.
    // Room remains the offline source of truth. This cache holds one feed at a time.
    private suspend fun loadNoticeManifest(section: String, uid: String): List<Map<String, Any>>? =
        withContext(Dispatchers.IO) {
            val cache = context.getSharedPreferences("notice_manifest_v1", Context.MODE_PRIVATE)
            val scope = "$uid:$section"
            val scopeMatches = cache.getString("scope", null) == scope
            val old: Map<String, *> = if (scopeMatches) cache.all else emptyMap<String, Any>()
            val oldByFull = old.entries
                .mapNotNull { (k, v) -> if (k.length == 64 && v is String) k to v else null }
                .toMap()
            val oldByPrefix = oldByFull.entries.associate { (k, v) -> k.take(16) to (k to v) }
            val savedHash = if (scopeMatches) cache.getString("manifest_hash", null)?.takeIf { it.length == 64 } else null
            val savedOrder = if (scopeMatches) {
                runCatching {
                    val arr = org.json.JSONArray(cache.getString("manifest_order", "[]"))
                    (0 until arr.length()).map { arr.getString(it) }
                }.getOrNull()
            } else null

            // The authenticated manifest always controls visibility, order and deletions.
            // Only ask for edge references when the public Worker is configured.
            val edgeResult = if (publicEdgeCache.isConfigured()) {
                try {
                    loadNoticeManifestV2(cache, scope, uid, section, oldByFull, oldByPrefix,
                        savedHash, savedOrder, allowEdge = true)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            } else null
            if (edgeResult != null) return@withContext edgeResult
            val v2Result = loadNoticeManifestV2(cache, scope, uid, section, oldByFull,
                oldByPrefix, savedHash, savedOrder)
            if (v2Result != null) return@withContext v2Result

            // Backward-compatible fallback: legacy 2-arg campusone_notice_manifest RPC
            val known = oldByFull.keys.associateWith { true }
            val response = supabaseClient.rpc("campusone_notice_manifest",
                mapOf("p_section" to section, "p_known" to known))
            if (!response.isSuccess) return@withContext null
            val rows = (response.data as? Map<*, *>)?.get("rows") as? org.json.JSONArray
                ?: return@withContext null
            val edit = cache.edit().clear().putString("scope", scope)
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            val result = ArrayList<Map<String, Any>>(rows.length())
            val orderArr = org.json.JSONArray()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val key = row.getString("k")
                val payload = if (row.has("v")) row.getString("v") else oldByFull[key]
                if (payload == null) return@withContext null
                val hash = sha256Hex(digest, payload)
                if (hash != key) {
                    cache.edit().clear().apply()
                    return@withContext null
                }
                edit.putString(key, payload)
                orderArr.put(key)
                @Suppress("UNCHECKED_CAST")
                result.add(noticeJson(org.json.JSONObject(payload)) as Map<String, Any>)
            }
            if (uid != currentUserId) return@withContext null
            edit.putString("manifest_order", orderArr.toString()).apply()
            result
        }

    private suspend fun loadNoticeManifestV2(
        cache: android.content.SharedPreferences,
        scope: String,
        uid: String,
        section: String,
        oldByFull: Map<String, String>,
        oldByPrefix: Map<String, Pair<String, String>>,
        savedHash: String?,
        savedOrder: List<String>?,
        allowEdge: Boolean = false
    ): List<Map<String, Any>>? {
        val knownPrefixes = oldByFull.keys.associate { it.take(16) to true }
        val params = mutableMapOf<String, Any>(
            "p_section" to section,
            "p_known" to knownPrefixes
        )
        if (savedHash != null && savedOrder != null) {
            params["p_manifest_hash"] = savedHash
        }
        val response = supabaseClient.rpc(if (allowEdge) "campusone_notice_manifest_v3" else "campusone_notice_manifest_v2", params)
        if (!response.isSuccess) return null
        val data = response.data as? Map<*, *> ?: return null
        val serverHash = data["m"] as? String ?: return null
        if (serverHash.length != 64) return null

        if (data["unchanged"] == true) {
            if (savedHash == null || savedHash != serverHash || savedOrder == null) return null
            if (uid != currentUserId) return null
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            if (sha256Hex(digest, savedOrder.joinToString(",")) != serverHash) return null
            val cachedRows = ArrayList<Map<String, Any>>(savedOrder.size)
            for (key in savedOrder) {
                val payload = oldByFull[key] ?: return null
                if (sha256Hex(digest, payload) != key) return null
                @Suppress("UNCHECKED_CAST")
                cachedRows.add(noticeJson(org.json.JSONObject(payload)) as Map<String, Any>)
            }
            return cachedRows
        }

        val rows = data["rows"] as? org.json.JSONArray ?: return null
        val edit = cache.edit().clear().putString("scope", scope).putString("manifest_hash", serverHash)
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val result = ArrayList<Map<String, Any>>(rows.length())
        val orderArr = org.json.JSONArray()
        var edgeById: Map<String, Map<String, Any>>? = null
        val orderedKeys = ArrayList<String>(rows.length())
        for (i in 0 until rows.length()) {
            val item = rows.get(i)
            val pair: Pair<String, String> = when (item) {
                is String -> oldByPrefix[item] ?: return null
                is org.json.JSONObject -> {
                    val key = item.getString("k")
                    val payload = if (allowEdge && item.has("edge_id")) {
                        if (edgeById == null) {
                            val edgeRows = fetchPublicNoticesFromEdge().getOrNull() ?: return null
                            if (uid != currentUserId) return null
                            edgeById = edgeRows.associateBy { it["id"].toString() }
                        }
                        val edge = edgeById?.get(item.getString("edge_id")) ?: return null
                        VerifiedEdgeNoticePayload.hydrate(
                            item.getString("head"), item.getString("tail"), edge["title"], edge["body"], key
                        ) ?: return null
                    } else item.optString("v", "").takeIf { item.has("v") } ?: oldByFull[key] ?: return null
                    key to payload
                }
                else -> return null
            }
            val (key, payload) = pair
            if (sha256Hex(digest, payload) != key) {
                cache.edit().clear().apply()
                return null
            }
            edit.putString(key, payload)
            orderArr.put(key)
            orderedKeys.add(key)
            @Suppress("UNCHECKED_CAST")
            result.add(noticeJson(org.json.JSONObject(payload)) as Map<String, Any>)
        }
        if (uid != currentUserId || sha256Hex(digest, orderedKeys.joinToString(",")) != serverHash) return null
        edit.putString("manifest_order", orderArr.toString()).apply()
        return result
    }

    private fun sha256Hex(digest: java.security.MessageDigest, payload: String): String {
        digest.reset()
        return java.math.BigInteger(1, digest.digest(payload.toByteArray(Charsets.UTF_8)))
            .toString(16).padStart(64, '0')
    }

    private fun noticeJson(value: Any?): Any? = when (value) {
        null, org.json.JSONObject.NULL -> null
        is org.json.JSONObject -> value.keys().asSequence().associateWith { noticeJson(value.opt(it)) }
        is org.json.JSONArray -> (0 until value.length()).map { noticeJson(value.opt(it)) }
        else -> value
    }

    suspend fun downloadAttendanceLogs(uid: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("attendance_logs")
            .select("id,subject_id,date_iso,status,note,updated_at")
            .eq("user_id", uid)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // TIMETABLE SYNC
    // =========================================================================
    /**
     * Fetch date-specific official examinations, holidays and academic events.
     * Server RLS scopes the rows before they reach this client.
     */
    suspend fun downloadAcademicCalendarEvents(): Result<List<Map<String, Any>>> {
        if (!isSyncedEnabled()) return Result.success(emptyList())
        val uid = currentUserId ?: return Result.failure(IllegalStateException("Session missing"))
        ensureAccountScope(uid)
        if (publicEdgeCache.isConfigured()) {
            val hydrated = try {
                loadCalendarEdgeManifest(uid)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (uid != currentUserId) return Result.failure(IllegalStateException("Session changed"))
            if (hydrated != null) return Result.success(PublicCachePolicy.dedupeByKey(hydrated, keyField = "source_key"))
        }
        // Complete authenticated origin on any failed validation or old server.
        val result = supabaseClient.from("academic_calendar_events")
            .select("id,source_key,source_document_key,title,description,event_date,event_type,course_code,course_name,semester,audience,source_url,source_page_url,confidence,is_official,updated_at")
            .order("event_date", ascending = true)
            .execute()
        if (uid != currentUserId) return Result.failure(IllegalStateException("Session changed"))
        if (!result.isSuccess) {
            logFailure("academic calendar download", result.error)
            return Result.failure(IllegalStateException(safeError(result.error)))
        }
        val originRows = result.data as? List<Map<String, Any>> ?: emptyList()
        return Result.success(PublicCachePolicy.dedupeByKey(originRows, keyField = "source_key"))
    }

    private suspend fun loadCalendarEdgeManifest(uid: String): List<Map<String, Any>>? {
        val response = supabaseClient.rpc("campusone_calendar_edge_manifest", emptyMap())
        if (!response.isSuccess) return null
        val data = response.data as? Map<*, *> ?: return null
        val rows = data["rows"] as? org.json.JSONArray ?: return null
        val manifestHash = data["m"] as? String ?: return null
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val result = ArrayList<Map<String, Any>>(rows.length())
        val keys = ArrayList<String>(rows.length())
        var edgeById: Map<String, Map<String, Any>>? = null
        for (i in 0 until rows.length()) {
            val item = rows.getJSONObject(i)
            val key = item.getString("k")
            val payload = if (item.has("edge_id")) {
                if (edgeById == null) {
                    val edgeRows = fetchPublicCalendarFromEdge().getOrNull() ?: return null
                    if (uid != currentUserId) return null
                    edgeById = edgeRows.associateBy { it["id"].toString() }
                }
                val edge = edgeById?.get(item.getString("edge_id")) ?: return null
                VerifiedEdgeNoticePayload.hydrate(item.getString("head"), item.getString("tail"),
                    edge["title"], edge["description"], key, secondField = "description") ?: return null
            } else item.getString("v")
            if (sha256Hex(digest, payload) != key) return null
            keys.add(key)
            @Suppress("UNCHECKED_CAST")
            result.add(noticeJson(org.json.JSONObject(payload)) as Map<String, Any>)
        }
        if (uid != currentUserId || sha256Hex(digest, keys.joinToString(",")) != manifestHash) return null
        return result
    }

    /**
     * Returns the published timetable for exactly one student scope. A Result is
     * used so callers can distinguish "no timetable published" (success, empty)
     * from a network/server failure (failure) and keep cached rows on failure.
     */
    suspend fun downloadStudentTimetable(
        courseId: String,
        courseName: String,
        semester: Int,
        section: String
    ): Result<List<Map<String, Any>>> {
        if (!isSyncedEnabled()) return Result.success(emptyList())
        if (courseId.isBlank() && courseName.isBlank()) return Result.success(emptyList())

        val byCode = if (courseId.isNotBlank()) {
            queryTimetableScope("course_code", courseId, semester, section)
        } else {
            null
        }
        if (byCode != null && !byCode.isSuccess) {
            logFailure("timetable download", byCode.error)
            return Result.failure(SyncHttpException(byCode.statusCode))
        }
        var rows = byCode?.data as? List<Map<String, Any>> ?: emptyList()

        if (rows.isEmpty() && courseName.isNotBlank()) {
            val byName = queryTimetableScope("course_name", courseName, semester, section)
            if (!byName.isSuccess) {
                logFailure("timetable download by course name", byName.error)
                return Result.failure(SyncHttpException(byName.statusCode))
            }
            rows = byName.data as? List<Map<String, Any>> ?: emptyList()
        }
        // Broadly targeted schedules are stored under section_key=global.
        // RLS still restricts each row to profiles matching its audience JSON.
        val broad = supabaseClient.from("timetable_slots")
            .select("id,section_key,subject_id,subject_name,subject_code,room_number,day_of_week,start_time,end_time,is_elective,course_code,course_name,semester,section,audience")
            .eq("section_key", "global")
            .order("day_of_week", ascending = true)
            .order("start_time", ascending = true)
            .execute()
        val broadRows = if (broad.isSuccess) {
            (broad.data as? List<Map<String, Any>> ?: emptyList()).filter { map ->
                AudienceTarget.fromRemote(map["audience"])?.isValid() == true
            }
        } else {
            logFailure("broad timetable download", broad.error)
            return Result.failure(SyncHttpException(broad.statusCode))
        }
        return Result.success((rows + broadRows).distinctBy { it["id"] })
    }

    private suspend fun queryTimetableScope(
        column: String,
        value: String,
        semester: Int,
        section: String
    ): SupabaseResponse =
        supabaseClient.from("timetable_slots")
            .select("id,section_key,subject_id,subject_name,subject_code,room_number,day_of_week,start_time,end_time,is_elective,course_code,course_name,semester,section,audience")
            .eq(column, value)
            .eq("semester", semester)
            .eq("section", section.uppercase())
            .order("day_of_week", ascending = true)
            .order("start_time", ascending = true)
            .execute()

    suspend fun listTimetableImports(): Result<List<Map<String, Any>>> {
        if (!isSyncedEnabled()) return Result.success(emptyList())
        val result = supabaseClient.from("timetable_imports")
            .select("*")
            .order("created_at", ascending = false)
            .limit(ADMIN_PAGE_LIMIT)
            .execute()
        if (!result.isSuccess) {
            logFailure("timetable import list", result.error)
            return Result.failure(IllegalStateException(safeError(result.error)))
        }
        return Result.success(result.data as? List<Map<String, Any>> ?: emptyList())
    }

    suspend fun publishTimetable(
        courseCode: String,
        courseName: String,
        semester: Int,
        section: String,
        academicYear: String,
        fileName: String,
        rows: List<Map<String, Any>>,
        audienceTarget: AudienceTarget
    ): TimetablePublishOutcome {
        if (!isSyncedEnabled()) {
            return TimetablePublishOutcome(false, "Sign in to publish a timetable")
        }
        if (!audienceTarget.isValid()) {
            return TimetablePublishOutcome(false, "Choose a complete timetable audience")
        }
        val result = supabaseClient.rpc(
            "campusone_publish_timetable",
            mapOf(
                "p_course_code" to courseCode,
                "p_course_name" to courseName,
                "p_semester" to semester,
                "p_section" to section,
                "p_academic_year" to academicYear,
                "p_file_name" to fileName,
                "p_slots" to rows,
                "p_audience" to audienceTarget.toRemoteObject()
            )
        )
        if (!result.isSuccess) {
            logFailure("timetable publish", result.error)
            return TimetablePublishOutcome(false, safeError(result.error))
        }
        val payload = result.data as? Map<String, Any>
        if (payload == null || payload["ok"] != true) {
            val message = payload?.get("error") as? String ?: "The server rejected the timetable"
            return TimetablePublishOutcome(false, message)
        }
        val count = (payload["rowCount"] as? Number)?.toInt() ?: rows.size
        return TimetablePublishOutcome(true, "Published $count timetable rows", count)
    }

    suspend fun deleteTimetableImport(importId: String): TimetablePublishOutcome {
        if (!isSyncedEnabled()) {
            return TimetablePublishOutcome(false, "Sign in to delete a timetable")
        }
        val result = supabaseClient.rpc(
            "campusone_delete_timetable",
            mapOf("p_import_id" to importId)
        )
        if (!result.isSuccess) {
            logFailure("timetable delete", result.error)
            return TimetablePublishOutcome(false, safeError(result.error))
        }
        val payload = result.data as? Map<String, Any>
        if (payload?.get("ok") != true) {
            return TimetablePublishOutcome(
                false,
                payload?.get("error") as? String ?: "The server rejected the delete"
            )
        }
        return TimetablePublishOutcome(true, "Timetable deleted")
    }

    private fun logFailure(operation: String, error: String?) {
        Log.w(TAG, "$operation failed: ${safeError(error)}")
    }

    private fun safeError(error: String?): String {
        val redacted = (error ?: "unknown error")
            .replace(Regex("[A-Za-z0-9_\\-]{32,}"), "***")
        return redacted.take(240)
    }

    // =========================================================================
    // ASSIGNMENTS SYNC
    // =========================================================================
    suspend fun uploadAssignments(sectionKey: String, assignments: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || assignments.isEmpty()) return false
        val result = supabaseClient.from("assignments").upsert(assignments)
        if (!result.isSuccess) logFailure("assignment upsert", result.error)
        return result.isSuccess
    }

    suspend fun downloadAssignments(sectionKey: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("assignments")
            .select(ASSIGNMENT_COLUMNS)
            .or("section_key.eq.$sectionKey,section_key.eq.global")
            .order("due_date_epoch_millis", ascending = true)
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // EXAMS SYNC
    // =========================================================================
    suspend fun uploadExams(sectionKey: String, exams: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || exams.isEmpty()) return false
        val result = supabaseClient.from("exams").upsert(exams)
        if (!result.isSuccess) logFailure("exam upsert", result.error)
        return result.isSuccess
    }

    suspend fun downloadExams(sectionKey: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("exams")
            .select(EXAM_COLUMNS)
            .or("section_key.eq.$sectionKey,section_key.eq.global")
            .order("exam_date_epoch_millis", ascending = true)
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }


    suspend fun uploadSyllabusTopics(items: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || items.isEmpty()) return false
        val result = supabaseClient.from("syllabus_topics").upsert(items)
        if (!result.isSuccess) logFailure("syllabus upsert", result.error)
        return result.isSuccess
    }

    suspend fun downloadSyllabusTopics(sectionKey: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("syllabus_topics")
            .select("*")
            .or("section_key.eq.$sectionKey,section_key.eq.global")
            .order("subject_name", ascending = true)
            .order("unit_number", ascending = true)
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // STUDY RESOURCES SYNC
    // =========================================================================
    suspend fun uploadStudyResources(sectionKey: String, resources: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || resources.isEmpty()) return false
        val result = supabaseClient.from("study_resources").upsert(resources)
        if (!result.isSuccess) logFailure("study resource upsert", result.error)
        return result.isSuccess
    }

    suspend fun downloadStudyResources(sectionKey: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("study_resources")
            .select(STUDY_RESOURCE_COLUMNS)
            .eq("section_key", sectionKey)
            .order("created_at", ascending = false)
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // CLUBS SYNC
    // =========================================================================
    private suspend fun campusLifeRpc(name: String, args: Map<String, Any>): Map<*, *>? {
        if (!isSyncedEnabled()) return null
        val result = supabaseClient.rpc(name, args)
        if (!result.isSuccess) { logFailure(name, result.error); return null }
        return (result.data as? Map<*, *>)?.takeIf { it["ok"] == true }
    }

    suspend fun downloadCampusLifeFeed(collegeId: String): Map<*, *>? {
        val feed = campusLifeRpc("campusone_campus_life_feed", mapOf("p_college_id" to collegeId))
        if (feed == null) {
            // A failed authoritative fetch must not clear the Room cache.
            return null
        }
        return feed
    }

    suspend fun setClubFollow(clubId: String, follow: Boolean): Map<*, *>? =
        campusLifeRpc("campusone_set_club_follow", mapOf("p_club_id" to clubId, "p_follow" to follow))

    suspend fun setEventRsvp(eventId: String, status: String): Map<*, *>? =
        campusLifeRpc("campusone_set_event_rsvp", mapOf("p_event_id" to eventId, "p_status" to status))

    suspend fun uploadClubs(collegeId: String, clubs: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || clubs.isEmpty()) return false
        val result = supabaseClient.from("clubs").upsert(clubs)
        if (!result.isSuccess) logFailure("clubs upsert", result.error)
        return result.isSuccess
    }

    suspend fun downloadClubs(collegeId: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("clubs")
            .select("*")
            .eq("college_id", collegeId)
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // EVENTS SYNC
    // =========================================================================
    suspend fun uploadEvents(collegeId: String, events: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || events.isEmpty()) return false
        val result = supabaseClient.from("campus_events").upsert(events)
        if (!result.isSuccess) logFailure("campus event upsert", result.error)
        return result.isSuccess
    }

    suspend fun downloadEvents(collegeId: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("campus_events")
            .select("*")
            .eq("college_id", collegeId)
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // LOST & FOUND SYNC
    // =========================================================================
    suspend fun uploadLostFound(collegeId: String, items: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || items.isEmpty()) return false
        val result = supabaseClient.from("lost_found_items").upsert(items)
        if (!result.isSuccess) logFailure("lost_found_items upsert", result.error)
        return result.isSuccess
    }

    suspend fun downloadLostFound(collegeId: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("lost_found_items")
            .select("*")
            .eq("college_id", collegeId)
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun updateLostFoundResolved(id: String): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("lost_found_items")
            .eq("id", id)
            .update(mapOf("is_resolved" to true, "updated_at" to System.currentTimeMillis()))
        return result.isSuccess
    }

    suspend fun uploadLostFoundContactRequest(request: Map<String, Any>): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("lost_found_contact_requests").upsert(request)
        return result.isSuccess
    }

    suspend fun updateLostFoundContactRequest(id: String, values: Map<String, Any>): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("lost_found_contact_requests")
            .eq("id", id)
            .update(values)
        return result.isSuccess
    }

    suspend fun downloadLostFoundContactRequests(): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("lost_found_contact_requests")
            .select("*")
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun approveClubRemote(clubId: String): Boolean =
        adminModerateContent("CLUB", clubId, "RESTORE")

    suspend fun approveEventRemote(eventId: String): Boolean =
        adminModerateContent("EVENT", eventId, "RESTORE")

    suspend fun uploadDirectorySuggestion(suggestion: Map<String, Any>): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("directory_suggestions").upsert(suggestion)
        return result.isSuccess
    }

    suspend fun updateDirectorySuggestion(id: String, values: Map<String, Any>): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("directory_suggestions")
            .eq("id", id)
            .update(values)
        return result.isSuccess
    }

    suspend fun deleteLostFound(itemId: String): Boolean =
        adminModerateContent("LOST_FOUND", itemId, "DELETE")

    suspend fun deleteAssignmentRemote(id: String): Boolean =
        adminModerateContent("ASSIGNMENT", id, "DELETE")

    suspend fun deleteExamRemote(id: String): Boolean =
        adminModerateContent("EXAM", id, "DELETE")

    suspend fun deleteSyllabusTopicRemote(id: String): Boolean =
        adminModerateContent("SYLLABUS_TOPIC", id, "DELETE")

    suspend fun deleteStudyResourceRemote(id: String): Boolean =
        adminModerateContent("RESOURCE", id, "DELETE")

    suspend fun deleteClubRemote(id: String): Boolean =
        adminModerateContent("CLUB", id, "DELETE")

    suspend fun deleteEventRemote(id: String): Boolean =
        adminModerateContent("EVENT", id, "DELETE")

    suspend fun deleteDirectoryContactRemote(id: String): Boolean =
        adminModerateContent("DIRECTORY_CONTACT", id, "DELETE")

    suspend fun deleteAcademicContent(targetType: String, id: String): TimetablePublishOutcome {
        if (!isSyncedEnabled()) return TimetablePublishOutcome(false, "Sign in to delete academic content")
        val response = supabaseClient.rpc("admin_moderate_content", mapOf(
            "p_target_type" to targetType, "p_target_id" to id, "p_action" to "DELETE"
        ))
        if (!response.isSuccess) return TimetablePublishOutcome(false, safeError(response.error))
        val payload = response.data as? Map<*, *>
        return if (payload?.get("ok") == true) TimetablePublishOutcome(true, "Deleted")
        else TimetablePublishOutcome(false, payload?.get("error") as? String ?: "Deletion was rejected")
    }

    suspend fun deleteSubjectRemote(id: String): Boolean =
        adminModerateContent("SUBJECT", id, "DELETE")

    suspend fun deleteTimetableSlotRemote(id: String): Boolean =
        adminModerateContent("TIMETABLE_SLOT", id, "DELETE")

    suspend fun downloadDeletedContentTombstones(
        sectionKey: String,
        collegeId: String
    ): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.rpc(
            "campusone_list_deleted_content",
            mapOf("p_section_key" to sectionKey, "p_college_id" to collegeId)
        )
        noteDownloadFailure(result)
        if (!result.isSuccess) {
            logFailure("deleted content sync", result.error)
            return emptyList()
        }
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // DIRECTORY SYNC
    // =========================================================================
    suspend fun uploadDirectory(collegeId: String, contacts: List<Map<String, Any>>): Boolean {
        if (!isSyncedEnabled() || contacts.isEmpty()) return false
        val result = supabaseClient.from("directory_contacts").upsert(contacts)
        if (!result.isSuccess) logFailure("directory_contacts upsert", result.error)
        return result.isSuccess
    }

    suspend fun downloadDirectory(collegeId: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("directory_contacts")
            .select("*")
            .eq("college_id", collegeId)
            .execute()
        noteDownloadFailure(result)
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // MODERATORS SYNC
    // =========================================================================
    suspend fun uploadModerators(collegeId: String, moderators: List<Map<String, Any>>) {
        if (!isSyncedEnabled() || moderators.isEmpty()) return
        supabaseClient.from("moderators").upsert(moderators)
    }

    suspend fun downloadModerators(collegeId: String): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("moderators")
            .select("*")
            .eq("college_id", collegeId)
            .execute()
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    // =========================================================================
    // COMMUNITY SYNC
    // =========================================================================
    suspend fun downloadCommunityPosts(
        collegeId: String,
        category: String? = null,
        beforeCreatedAt: Long? = null,
        limit: Int = 20
    ): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        var query = supabaseClient.from("community_posts")
            .select(COMMUNITY_POST_COLUMNS)
            .eq("college_id", collegeId)
        if (category != null) query = query.eq("category", category)
        if (beforeCreatedAt != null) query = query.lt("created_at", beforeCreatedAt)
        val result = query
            .order("created_at", ascending = false)
            .limit(limit)
            .execute()
        result.error?.let { throw IllegalStateException(it) }
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadCommunityPost(postId: String): Map<String, Any>? {
        if (!isSyncedEnabled()) return null
        val result = supabaseClient.from("community_posts")
            .select(COMMUNITY_POST_COLUMNS)
            .eq("id", postId)
            .limit(1)
            .execute()
        return (result.data as? List<Map<String, Any>>)?.firstOrNull()
    }

    suspend fun downloadCommunityComments(postId: String, limit: Int = 100): List<Map<String, Any>> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("community_comments")
            .select(COMMUNITY_COMMENT_COLUMNS)
            .eq("post_id", postId)
            .order("created_at", ascending = true)
            .limit(limit)
            .execute()
        result.error?.let { throw IllegalStateException(it) }
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun downloadCommunityComment(commentId: String): Map<String, Any>? {
        if (!isSyncedEnabled()) return null
        val result = supabaseClient.from("community_comments")
            .select(COMMUNITY_COMMENT_COLUMNS)
            .eq("id", commentId)
            .limit(1)
            .execute()
        return (result.data as? List<Map<String, Any>>)?.firstOrNull()
    }

    suspend fun downloadMyCommunityLikes(uid: String, postIds: List<String>): Set<String> {
        if (!isSyncedEnabled() || postIds.isEmpty()) return emptySet()
        val result = supabaseClient.from("community_likes")
            .select("post_id")
            .eq("user_id", uid)
            .inArray("post_id", postIds)
            .execute()
        val rows = result.data as? List<Map<String, Any>> ?: return emptySet()
        return rows.mapNotNull { it["post_id"] as? String }.toSet()
    }

    suspend fun uploadCommunityPost(post: Map<String, Any>): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("community_posts").upsert(post)
        return result.isSuccess
    }

    suspend fun updateCommunityPost(
        postId: String,
        title: String,
        body: String,
        updatedAtMillis: Long
    ): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("community_posts")
            .eq("id", postId)
            .update(mapOf("title" to title, "body" to body, "updated_at" to updatedAtMillis))
        return result.isSuccess
    }

    suspend fun deleteCommunityPost(postId: String): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("community_posts").eq("id", postId).delete()
        return result.isSuccess
    }

    suspend fun uploadCommunityComment(comment: Map<String, Any>): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("community_comments").upsert(comment)
        return result.isSuccess
    }

    suspend fun deleteCommunityComment(commentId: String): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("community_comments").eq("id", commentId).delete()
        return result.isSuccess
    }

    suspend fun setCommunityLike(postId: String, uid: String, liked: Boolean): Boolean {
        if (!isSyncedEnabled()) return false
        return if (liked) {
            supabaseClient.from("community_likes").insert(mapOf(
                "post_id" to postId,
                "user_id" to uid,
                "created_at" to System.currentTimeMillis()
            )).isSuccess
        } else {
            supabaseClient.from("community_likes")
                .eq("post_id", postId)
                .eq("user_id", uid)
                .delete()
                .isSuccess
        }
    }

    suspend fun adminModerateCommunity(targetType: String, targetId: String, action: String): Boolean =
        callAdmin(
            "admin_moderate_community",
            mapOf("p_target_type" to targetType, "p_target_id" to targetId, "p_action" to action)
        )

    // =========================================================================
    // NOTICE READ-STATE SYNC
    // =========================================================================
    suspend fun downloadReadNoticeIds(uid: String): Result<Set<String>> {
        if (!isSyncedEnabled() || uid != currentUserId) {
            return Result.failure(IllegalStateException("Notice read-state requires the active signed-in user"))
        }
        if (BuildConfig.COMPACT_SYNC_ENABLED) {
            val response = try {
                supabaseClient.rpc("campusone_get_compatible_notice_reads")
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (currentUserId != uid) return Result.failure(IllegalStateException("Account changed"))
            val payload = response?.data as? Map<*, *>
            val compactIds = payload?.get("ids") as? org.json.JSONArray
            if (response?.isSuccess == true && payload?.get("ready") == true && compactIds != null) {
                val parsed = linkedSetOf<String>()
                for (index in 0 until compactIds.length()) {
                    val id = compactIds.opt(index) as? String ?: break
                    if (id.isBlank()) break
                    parsed.add(id)
                }
                if (parsed.size == compactIds.length()) return Result.success(parsed)
            }
            // Any missing RPC, parity drift or malformed result uses legacy receipts.
        }
        val ids = linkedSetOf<String>()
        var before: String? = null
        while (true) {
            if (currentUserId != uid) return Result.failure(IllegalStateException("Account changed"))
            val query = supabaseClient.from("notice_reads").select("notice_id")
                .eq("user_id", uid).order("notice_id", ascending = false).limit(500)
            before?.let { query.lt("notice_id", it) }
            val result = query.execute()
            val rows = result.data as? List<*>
            if (!result.isSuccess || rows == null) {
                logFailure("notice read-state download", result.error)
                return Result.failure(IllegalStateException(safeError(result.error)))
            }
            val page = rows.map { row ->
                (row as? Map<*, *>)?.get("notice_id") as? String
                    ?: return Result.failure(IllegalStateException("Invalid read receipt"))
            }
            ids.addAll(page)
            if (page.size < 500) break
            if (before == page.last()) return Result.failure(IllegalStateException("Duplicate page"))
            before = page.last()
        }
        return Result.success(ids)
    }

    suspend fun uploadReadNoticeIds(uid: String, noticeIds: Collection<String>): Boolean {
        if (!isSyncedEnabled() || uid != currentUserId) return false
        val ids = noticeIds.map(String::trim).filter(String::isNotBlank).distinct()
        if (ids.isEmpty()) return true
        // Legacy receipt triggers atomically mirror buckets and update the inbox.
        val rows = ids.map { id -> mapOf<String, Any>("notice_id" to id, "user_id" to uid) }
        val result = supabaseClient.from("notice_reads").upsert(
            rows,
            onConflict = "notice_id,user_id"
        )
        if (!result.isSuccess) logFailure("notice read-state upload", result.error)
        return result.isSuccess
    }

    suspend fun deleteReadNoticeId(uid: String, noticeId: String): Boolean {
        if (!isSyncedEnabled() || uid != currentUserId) return false
        val result = supabaseClient.from("notice_reads")
            .eq("user_id", uid)
            .eq("notice_id", noticeId)
            .delete()
        if (!result.isSuccess) logFailure("notice read-state delete", result.error)
        return result.isSuccess
    }

    // =========================================================================
    // NOTIFICATIONS SYNC
    // =========================================================================
    suspend fun downloadNotifications(uid: String, limit: Int = 500): List<Map<String, Any>> {
        check(isSyncedEnabled() && uid == currentUserId) { "Notification account unavailable" }
        val result = supabaseClient.from("notifications")
            .select("id,user_id,type,title,body,target_type,target_id,is_read,created_at")
            .eq("user_id", uid)
            .gte("created_at", System.currentTimeMillis() - NOTICE_HISTORY_DAYS * HISTORY_DAY_MILLIS)
            .order("created_at", ascending = false)
            .limit(limit)
            .execute()
        result.error?.let { throw IllegalStateException(it) }
        return result.data as? List<Map<String, Any>> ?: emptyList()
    }

    suspend fun markNotificationRead(notificationId: String, uid: String): Boolean {
        if (!isSyncedEnabled() || uid != currentUserId) return false
        val result = supabaseClient.from("notifications")
            .eq("id", notificationId)
            .eq("user_id", uid)
            .update(mapOf("is_read" to true))
        return result.isSuccess
    }

    suspend fun markAllNotificationsRead(uid: String): Boolean {
        if (!isSyncedEnabled() || uid != currentUserId) return false
        val result = supabaseClient.from("notifications")
            .eq("user_id", uid)
            .update(mapOf("is_read" to true))
        return result.isSuccess
    }

    suspend fun deleteNotification(notificationId: String, userId: String): Boolean {
        if (!isSyncedEnabled() || userId != currentUserId) return false
        val result = supabaseClient.from("notifications")
            .eq("id", notificationId)
            .eq("user_id", userId)
            .delete()
        if (!result.isSuccess) logFailure("notification delete", result.error)
        return result.isSuccess
    }

    /**
     * Sends an authenticated admin broadcast through the server-side FCM gateway.
     * The Firebase service-account key never enters the Android application.
     */
    suspend fun sendPushNotification(
        title: String,
        body: String,
        category: String,
        targetType: String,
        targetId: String,
        sectionKey: String,
        audienceTarget: AudienceTarget? = null,
        userIds: List<String>? = null
    ): Boolean {
        val edgeUrl = authManager.config.edgeFunctionUrl.trimEnd('/')
        if (edgeUrl.isBlank()) {
            Log.e(TAG, "FCM broadcast skipped: Edge Functions URL is blank")
            return false
        }

        // Refresh a near-expiry session before opening the connection.
        if (!authManager.ensureFreshToken()) {
            Log.w(TAG, "FCM broadcast skipped: Supabase session could not be refreshed")
            return false
        }
        val initialToken = authManager.currentSession()?.accessToken?.takeIf { it.isNotBlank() } ?: run {
            Log.w(TAG, "FCM broadcast skipped: no active Supabase session")
            return false
        }

        // HttpURLConnection is blocking. Admin publish actions can run from
        // the UI coroutine, so the entire request must execute on IO.
        return withContext(Dispatchers.IO) {
            val payload = org.json.JSONObject()
                .put("title", title)
                .put("body", body)
                .put("category", category)
                .put("target_type", targetType)
                .put("target_id", targetId)
                .apply {
                    if (sectionKey.isNotBlank()) put("section_key", sectionKey)
                    audienceTarget?.let { put("audience_target", org.json.JSONObject(it.toRemoteObject())) }
                    userIds?.let { ids -> put("user_ids", org.json.JSONArray(ids)) }
                }
                .toString()
                .toByteArray(StandardCharsets.UTF_8)

            var sessionToken = initialToken
            var attempt = 0
            while (attempt < 2) {
                var connection: HttpURLConnection? = null
                try {
                    val conn = (URL("$edgeUrl/send-notification").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("apikey", authManager.config.anonKey)
                        setRequestProperty("Authorization", "Bearer $sessionToken")
                        setRequestProperty("Content-Type", "application/json")
                        connectTimeout = 15000
                        readTimeout = 30000
                        doOutput = true
                    }
                    connection = conn
                    conn.outputStream.use { it.write(payload) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val response = stream?.use { it.readBytes().toString(StandardCharsets.UTF_8) }.orEmpty()

                    // A 401 is rejected before the Edge Function can resolve the audience.
                    // Refresh once and retry with the new access token; never retry other
                    // errors or resend after a successful response.
                    if (code == HttpURLConnection.HTTP_UNAUTHORIZED && attempt == 0) {
                        conn.disconnect()
                        connection = null
                        val refreshedToken = authManager.refreshAccessToken()
                        if (!refreshedToken.isNullOrBlank()) {
                            sessionToken = refreshedToken
                            attempt++
                            continue
                        }
                    }

                    val parsed = runCatching { org.json.JSONObject(response) }.getOrNull()
                    val sent = parsed?.optInt("sent", 0) ?: 0
                    val success = code in 200..299 && parsed?.optBoolean("ok", false) == true && sent > 0
                    if (success) {
                        Log.i(TAG, "FCM broadcast accepted: sent=$sent")
                    } else {
                        // Response is safe to log: it contains server diagnostics, never device tokens.
                        Log.e(TAG, "FCM broadcast rejected: HTTP $code; response=$response")
                    }
                    return@withContext success
                } catch (error: Exception) {
                    Log.e(TAG, "FCM broadcast request failed", error)
                    return@withContext false
                } finally {
                    connection?.disconnect()
                }
            }
            false
        }
    }

    /**
     * Registers an FCM device token with Supabase via Edge Function.
     * The Edge Function validates the caller's JWT and upserts the token
     * into the device_tokens table with RLS enforcement.
     */
    suspend fun registerDeviceToken(
        uid: String,
        fcmToken: String,
        devicePlatform: String,
        deviceName: String,
        email: String
    ): Boolean {
        val edgeUrl = authManager.config.edgeFunctionUrl.trimEnd('/')
        if (edgeUrl.isBlank()) {
            Log.e(TAG, "FCM registration skipped: Supabase Edge Functions URL is blank")
            return false
        }

        val session = authManager.currentSession()
        val token = session?.accessToken
        if (token.isNullOrBlank()) {
            Log.w(TAG, "FCM registration deferred: no active Supabase access token")
            return false
        }
        if (fcmToken.isBlank()) {
            Log.e(TAG, "FCM registration failed: Firebase returned an empty token")
            return false
        }

        // HttpURLConnection is blocking. This repository method is called from
        // lifecycleScope/Main in multiple places, so keep the complete request off
        // the Android main thread to avoid NetworkOnMainThreadException.
        return withContext(Dispatchers.IO) {
        try {
            val url = URL("$edgeUrl/register-device-token")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("apikey", authManager.config.anonKey)
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
                connectTimeout = 15000
                readTimeout = 15000
                doOutput = true
            }

            // The server derives the user ID from the verified JWT. The supplied
            // uid is retained for backward compatibility and is never trusted.
            val body = org.json.JSONObject()
                .put("uid", uid)
                .put("fcm_token", fcmToken)
                .put("device_platform", devicePlatform)
                .put("device_name", deviceName)
                .put("email", email)
                .toString()

            conn.outputStream.use {
                it.write(body.toByteArray(StandardCharsets.UTF_8))
            }

            val responseCode = conn.responseCode
            val responseStream = if (responseCode in 200..299) conn.inputStream else conn.errorStream
            val response = responseStream?.use {
                it.readBytes().toString(StandardCharsets.UTF_8)
            }.orEmpty()
            conn.disconnect()

            val success = responseCode in 200..299 && runCatching {
                org.json.JSONObject(response).optBoolean("ok", false)
            }.getOrDefault(false)

            if (success) {
                Log.i(TAG, "FCM device token registered successfully")
            } else {
                // Never log the FCM token or access token.
                Log.e(TAG, "FCM registration rejected: HTTP $responseCode; response=$response")
            }
            success
        } catch (e: Exception) {
            Log.e(TAG, "FCM registration request failed", e)
            false
        }
        }
    }

    /**
     * Deactivates an FCM device token (called on sign-out).
     * Sets is_active = false so the token is no longer used for notifications.
     */
    suspend fun deactivateDeviceToken(fcmToken: String): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("device_tokens")
            .eq("fcm_token", fcmToken)
            .update(mapOf("is_active" to false, "updated_at" to System.currentTimeMillis()))
        return result.isSuccess
    }

    /**
     * Deletes an FCM device token record.
     */
    suspend fun deleteDeviceToken(fcmToken: String): Boolean {
        if (!isSyncedEnabled()) return false
        val result = supabaseClient.from("device_tokens")
            .eq("fcm_token", fcmToken)
            .delete()
        return result.isSuccess
    }

    /**
     * Fetches the current CR class status rows for one section and campus date
     * (Asia/Kolkata `YYYY-MM-DD`) from the `class_status_current` view.
     *
     * Throws on network/server failure or when sync is unavailable so callers
     * can keep cached rows instead of mistaking an outage for an empty board.
     */
    override suspend fun fetchCurrent(sectionKey: String, dateIso: String): List<ClassStatus> {
        if (!isSyncedEnabled()) {
            throw IllegalStateException("Class status sync requires a signed-in session")
        }
        val result = supabaseClient.from("class_status_current")
            .select("id,section_key,slot_id,class_date,status,new_room,new_start_time,note,created_by,created_at,created_by_name")
            .eq("section_key", sectionKey)
            .eq("class_date", dateIso)
            .execute()
        if (!result.isSuccess) {
            logFailure("class status download", result.error)
            throw SyncHttpException(result.statusCode)
        }
        val rows = result.data as? List<*> ?: return emptyList()
        return rows.mapNotNull { classStatusFromRow(it, sectionKey, dateIso) }
    }

    /**
     * Appends one event to `class_status_events`. The server assigns `id` and
     * `created_at`; the stored row is returned from the POST representation.
     *
     * Throws on network/server failure or when sync is unavailable so the
     * repository can queue the change locally.
     */
    override suspend fun publishClassStatus(
        sectionKey: String,
        slotId: String,
        dateIso: String,
        kind: ClassStatusKind,
        newRoom: String?,
        newStartTime: String?,
        note: String?
    ): ClassStatus {
        val uid = currentUserId
            ?: throw IllegalStateException("Class status publish requires a signed-in session")
        // The event row stores the publisher's display name so readers never
        // need to join profiles (which is protected by row-level security).
        val publisherName = currentUserDisplayName(uid).orEmpty()
        val body = mutableMapOf<String, Any>(
            "section_key" to sectionKey,
            "slot_id" to slotId,
            "class_date" to dateIso,
            "status" to kind.name,
            "created_by" to uid,
            "created_by_name" to publisherName
        )
        newRoom?.let { body["new_room"] = it }
        newStartTime?.let { body["new_start_time"] = it }
        note?.let { body["note"] = it }
        val result = supabaseClient.from("class_status_events").insert(body)
        if (!result.isSuccess) {
            logFailure("class status publish", result.error)
            throw SyncHttpException(result.statusCode)
        }
        val rows = result.data as? List<*> ?: emptyList<Any>()
        return classStatusFromRow(rows.firstOrNull(), sectionKey, dateIso)
            ?: throw IllegalStateException("Class status publish returned no row")
    }

    private suspend fun currentUserDisplayName(uid: String): String? = try {
        val profile = downloadProfile(uid)
        (profile?.get("full_name") as? String)?.trim()?.takeIf { it.isNotEmpty() }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    /**
     * Section-scoped push for one class change. Reuses the existing
     * `send-notification` edge function; returns false instead of throwing so a
     * notification outage can never fail the publish that already succeeded.
     */
    override suspend fun notifyChange(
        sectionKey: String,
        title: String,
        body: String,
        slotId: String,
        dateIso: String
    ): Boolean = try {
        sendPushNotification(
            title = title,
            body = body,
            category = "CLASS_STATUS",
            targetType = "class_status",
            targetId = "$slotId|$dateIso",
            sectionKey = sectionKey
        )
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        logFailure("class status notify", error.message)
        false
    }

    private fun classStatusFromRow(
        raw: Any?,
        sectionKey: String,
        dateIso: String
    ): ClassStatus? {
        val row = raw as? Map<*, *> ?: return null
        val slotId = row["slot_id"] as? String ?: return null
        val rawStatus = row["status"] as? String ?: return null
        val kind = ClassStatusKind.entries
            .firstOrNull { it.name == rawStatus.uppercase() }
            ?: return null
        val createdAtMillis = TimestampUtils.toEpochMillis(row["created_at"])
            ?: return null
        return ClassStatus(
            id = row["id"] as? String ?: "",
            sectionKey = row["section_key"] as? String ?: sectionKey,
            slotId = slotId,
            dateIso = row["class_date"] as? String ?: dateIso,
            kind = kind,
            newRoom = row["new_room"] as? String,
            newStartTime = row["new_start_time"] as? String,
            note = row["note"] as? String,
            createdBy = row["created_by"] as? String ?: "",
            createdByName = (row["created_by_name"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
            createdAtMillis = createdAtMillis,
            pendingSync = false
        )
    }

    /**
     * Gets all active device tokens for a user (admin use).
     */
    suspend fun getDeviceTokensForUser(uid: String): List<String> {
        if (!isSyncedEnabled()) return emptyList()
        val result = supabaseClient.from("device_tokens")
            .select("fcm_token")
            .eq("user_id", uid)
            .eq("is_active", true)
            .execute()
        return (result.data as? List<Map<String, Any>>)
            ?.mapNotNull { it["fcm_token"] as? String }
            ?: emptyList()
    }
}

data class TimetablePublishOutcome(
    val success: Boolean,
    val message: String,
    val rowCount: Int = 0
)
