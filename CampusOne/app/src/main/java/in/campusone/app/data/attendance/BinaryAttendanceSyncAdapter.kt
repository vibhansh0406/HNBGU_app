package `in`.campusone.app.data.attendance

import `in`.campusone.app.data.local.entity.AttendanceLogEntity
import `in`.campusone.app.data.remote.SupabaseClient
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.usecase.AttendanceCheckIn
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges CampusOne's offline-first Room attendance repository with the
 * compact server-side `attendance_bitmaps` table and atomic RPCs:
 * - `campusone_set_attendance_slot` (low-level slot index write)
 * - `campusone_set_attendance_session` (lossless date + slotId write)
 * - `campusone_set_attendance_batch` (1-roundtrip batch write for offline sync)
 * - `campusone_get_attendance_snapshot` (lossless multi-device restore)
 */
@Singleton
class BinaryAttendanceSyncAdapter @Inject constructor(
    private val supabaseClient: SupabaseClient
) {
    companion object {
        const val DEFAULT_SEM_KEY = 262
        private val CANONICAL_ID_REGEX = Regex("^(.+)_(\\d{4}-\\d{2}-\\d{2})_(.+)$")

        internal fun parseClearEntries(
            logIds: List<String>,
            semKey: Int = DEFAULT_SEM_KEY,
            legacyLookup: Map<String, Pair<String, String>> = emptyMap()
        ): List<Map<String, Any>> = logIds.distinct().mapNotNull { rawId ->
            val match = CANONICAL_ID_REGEX.matchEntire(rawId)
            if (match != null) {
                val slotId = match.groupValues[3].trim().ifEmpty { "default" }
                mapOf(
                    "subject_id" to match.groupValues[1],
                    "sem_key" to semKey,
                    "date_iso" to match.groupValues[2],
                    "slot_id" to slotId,
                    "state" to BinaryAttendanceCodec.STATE_UNMARKED,
                    "note" to ""
                )
            } else if (rawId.startsWith("att-")) {
                val (subjectId, dateIso) = legacyLookup[rawId] ?: return@mapNotNull null
                mapOf(
                    "subject_id" to subjectId,
                    "sem_key" to semKey,
                    "date_iso" to dateIso,
                    "slot_id" to rawId.trim(),
                    "state" to BinaryAttendanceCodec.STATE_UNMARKED,
                    "note" to ""
                )
            } else {
                null
            }
        }
    }

    data class SlotWriteResult(
        val version: Int,
        val presentCount: Int,
        val totalCount: Int,
        val changed: Boolean
    )

    suspend fun setSlotState(
        subjectIdx: Int,
        semKey: Int,
        slotIdx: Int,
        status: String,
        note: String = ""
    ): Result<SlotWriteResult> = runCatching {
        val state = BinaryAttendanceCodec.encodeStatus(status)
        val res = supabaseClient.rpc(
            "campusone_set_attendance_slot",
            mapOf(
                "p_subject_idx" to subjectIdx,
                "p_sem_key" to semKey,
                "p_slot_idx" to slotIdx,
                "p_new_state" to state,
                "p_note" to note.take(240)
            )
        )
        check(res.isSuccess) { res.error ?: "Attendance RPC failed (HTTP ${res.statusCode})" }
        val map = res.data as? Map<*, *> ?: error("Unexpected RPC response payload")
        SlotWriteResult(
            version = (map["version"] as? Number)?.toInt() ?: 0,
            presentCount = (map["present_cnt"] as? Number)?.toInt() ?: 0,
            totalCount = (map["total_cnt"] as? Number)?.toInt() ?: 0,
            changed = map["changed"] == true
        )
    }

    /**
     * Pushes a batch of Room [AttendanceLogEntity] rows in ONE atomic RPC call,
     * preserving exact dates, multiple classes per day (slotId), notes, and >128 sessions.
     */
    suspend fun pushSessionBatch(
        entities: List<AttendanceLogEntity>,
        semKey: Int = DEFAULT_SEM_KEY
    ): Result<Int> = runCatching {
        if (entities.isEmpty()) return@runCatching 0
        val entries = entities.map { log ->
            mapOf(
                "subject_id" to log.subjectId,
                "sem_key" to semKey,
                "date_iso" to log.dateIso,
                "slot_id" to log.slotId.ifBlank { "default" },
                "state" to BinaryAttendanceCodec.encodeStatus(log.status.name),
                "note" to log.note.take(240)
            )
        }
        var applied = 0
        for (chunk in entries.chunked(200)) {
            val res = supabaseClient.rpc("campusone_set_attendance_batch", mapOf("p_entries" to chunk))
            check(res.isSuccess) { res.error ?: "Attendance batch RPC failed (HTTP ${res.statusCode})" }
            val count = ((res.data as? Map<*, *>)?.get("applied") as? Number)?.toInt()
            check(count == chunk.size) { "Incomplete attendance batch acknowledgement" }
            applied += requireNotNull(count)
        }
        applied
    }

    /**
     * Marks deleted Room attendance logs as UNMARKED (state 0) in the binary bitmap.
     * Supports both canonical `<subjectId>_<dateIso>_<slotId>` IDs and legacy `att-...`
     * IDs (resolved from [legacyLookup] or lazily via [fetchAttendanceSnapshot] only
     * when an unresolved `att-...` ID is present).
     */
    suspend fun clearSessionIds(
        logIds: List<String>,
        semKey: Int = DEFAULT_SEM_KEY,
        legacyLookup: Map<String, Pair<String, String>> = emptyMap()
    ): Result<Int> = runCatching {
        val uniqueIds = logIds.distinct()
        val hasUnresolvedLegacy = uniqueIds.any { it.startsWith("att-") && it !in legacyLookup }
        val resolvedLookup = if (hasUnresolvedLegacy) {
            val snapshot = fetchAttendanceSnapshot("self").getOrThrow()
            legacyLookup + snapshot
                .filter { it.slotId.startsWith("att-") }
                .associate { it.slotId to (it.subjectId to it.dateIso) }
        } else {
            legacyLookup
        }
        val entries = parseClearEntries(uniqueIds, semKey, resolvedLookup)
        if (entries.isEmpty()) return@runCatching 0
        var applied = 0
        for (chunk in entries.chunked(200)) {
            val res = supabaseClient.rpc("campusone_set_attendance_batch", mapOf("p_entries" to chunk))
            check(res.isSuccess) { res.error ?: "Attendance clear RPC failed (HTTP ${res.statusCode})" }
            val count = ((res.data as? Map<*, *>)?.get("applied") as? Number)?.toInt()
            check(count == chunk.size) { "Incomplete attendance clear acknowledgement" }
            applied += requireNotNull(count)
        }
        applied
    }

    /**
     * Restores all per-session [AttendanceLogEntity] rows for [uid] from the compact
     * binary snapshot RPC (1 compact JSON response instead of hundreds of rows).
     */
    suspend fun fetchAttendanceSnapshot(uid: String): Result<List<AttendanceLogEntity>> = runCatching {
        val res = supabaseClient.rpc("campusone_get_compatible_attendance_snapshot")
        check(res.isSuccess) { res.error ?: "Attendance snapshot RPC failed (HTTP ${res.statusCode})" }
        val rows = res.data as? List<*> ?: error("Invalid attendance snapshot")
        val restored = ArrayList<AttendanceLogEntity>()
        for (item in rows) {
            val map = item as? Map<*, *> ?: continue
            val subjectId = map["subject_id"] as? String ?: continue
            val slotsB64 = map["slots_b64"] as? String ?: continue
            val baseEpochDay = (map["base_epoch_day"] as? Number)?.toLong()
                ?: BinaryAttendanceCodec.DEFAULT_BASE_EPOCH_DAY
            val updatedAt = (map["updated_at"] as? Number)?.toLong() ?: System.currentTimeMillis()
            fun array(value: Any?): List<*> = when (value) {
                is JSONArray -> (0 until value.length()).map { value.opt(it) }
                is List<*> -> value
                else -> error("Invalid attendance session array")
            }
            val offsets = array(map["slot_day_offsets"]).map { (it as? Number)?.toInt() ?: error("Invalid session date") }
            val slotKeys = array(map["slot_keys"]).map { it as? String ?: error("Invalid session key") }
            check(offsets.size == slotKeys.size) { "Attendance session metadata mismatch" }
            val noteObject = map["notes"]
            val notes = when (noteObject) {
                is JSONObject -> noteObject.keys().asSequence().associateWith { noteObject.opt(it) }
                is Map<*, *> -> noteObject
                else -> emptyMap<String, Any?>()
            }
            val notesMap = notes.entries
                .mapNotNull { (k, v) ->
                    val idx = k?.toString()?.toIntOrNull() ?: return@mapNotNull null
                    val text = v?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    idx to text
                }.toMap()

            val bitmap = BinaryAttendanceCodec.fromBase64(slotsB64)
            val sessions = BinaryAttendanceCodec.decodeSessions(
                bitmap = bitmap,
                baseEpochDay = baseEpochDay,
                slotDayOffsets = offsets,
                slotKeys = slotKeys,
                notesBySlot = notesMap
            )
            for (session in sessions) {
                val status = runCatching { AttendanceStatus.valueOf(session.status) }
                    .getOrDefault(AttendanceStatus.PRESENT)
                val logId = if (session.slotId.startsWith("att-")) {
                    session.slotId
                } else {
                    AttendanceCheckIn.logId(subjectId, java.time.LocalDate.ofEpochDay(session.dateEpochDay), session.slotId)
                }
                restored.add(
                    AttendanceLogEntity(
                        id = logId,
                        ownerId = uid,
                        subjectId = subjectId,
                        dateEpochDay = session.dateEpochDay,
                        dateIso = session.dateIso,
                        slotId = session.slotId,
                        status = status,
                        note = session.note,
                        isSynced = true,
                        updatedAtMillis = updatedAt
                    )
                )
            }
        }
        restored
    }
}
