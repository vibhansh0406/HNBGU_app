package `in`.campusone.app.data.sync

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure decision logic for "should this device hit the network for a bulk sync?".
 * No Android types here so it is unit-testable on the JVM.
 *
 * Three layers, cheapest first:
 *  1. [withinCheckInterval]  -> checked recently, make NO request at all.
 *  2. server fingerprint     -> one tiny RPC; unchanged means skip the downloads.
 *  3. [FULL_REFRESH_MAX_AGE_MILLIS] -> safety net: always do a full download
 *     at least this often, so a missed change can never stay hidden for long.
 */
object SyncPolicy {
    const val CHECK_INTERVAL_MILLIS = 20 * 60_000L
    const val FULL_REFRESH_MAX_AGE_MILLIS = 24 * 60 * 60_000L
    const val TIMETABLE_MAX_AGE_MILLIS = 6 * 60 * 60_000L
    // Official calendar events change infrequently; refresh every 6 hours on
    // normal sync (matching timetable). Pull-to-refresh still forces immediate sync.
    const val ACADEMIC_CALENDAR_MAX_AGE_MILLIS = 6 * 60 * 60_000L

    /** Keys of the JSON returned by the `campusone_sync_fingerprint` RPC. */
    val CORE_FINGERPRINT_KEYS = listOf("notices")
    val STUDY_FINGERPRINT_KEYS = listOf(
        "assignments", "exams", "study_resources", "campus_events", "clubs", "syllabus_topics", "directory_contacts", "lost_found_items",
        "deleted_content"
    )

    enum class Action { SKIP, DOWNLOAD }

    // Foreground and WorkManager must share bookkeeping for the same account
    // and section; never reuse another semester or user's cache.
    fun coreKey(uid: String, sectionKey: String): String = "core:$uid:$sectionKey"
    fun timetableKey(uid: String, sectionKey: String): String = "timetable:$uid:$sectionKey"
    fun calendarKey(uid: String, sectionKey: String): String = "academic-calendar:$uid:$sectionKey"

    fun withinCheckInterval(now: Long, lastCheckAt: Long): Boolean =
        lastCheckAt > 0L && (now - lastCheckAt) in 0L until CHECK_INTERVAL_MILLIS

    fun isOlderThan(now: Long, lastAt: Long, maxAgeMillis: Long): Boolean =
        lastAt <= 0L || (now - lastAt) !in 0L until maxAgeMillis

    fun decide(
        now: Long,
        lastFullAt: Long,
        storedFingerprint: String?,
        serverFingerprint: String?,
        force: Boolean
    ): Action = when {
        force -> Action.DOWNLOAD
        isOlderThan(now, lastFullAt, FULL_REFRESH_MAX_AGE_MILLIS) -> Action.DOWNLOAD
        // RPC failed or is not deployed yet: fall back to downloading (still at
        // most once per CHECK_INTERVAL_MILLIS thanks to withinCheckInterval).
        serverFingerprint == null || storedFingerprint == null -> Action.DOWNLOAD
        serverFingerprint == storedFingerprint -> Action.SKIP
        else -> Action.DOWNLOAD
    }

    /** Joins the wanted keys into one comparable string; null if any key is missing. */
    fun fingerprintOf(parts: Map<String, String>?, keys: List<String>): String? {
        if (parts == null) return null
        val sb = StringBuilder()
        for (key in keys) {
            val value = parts[key] ?: return null
            if (sb.isNotEmpty()) sb.append('|')
            sb.append(key).append('=').append(value)
        }
        return sb.toString()
    }
}

/**
 * Persisted sync bookkeeping (survives process death, unlike the old in-memory
 * 60 s throttle). Keys must include the user id and section so a different
 * account or a changed semester/section never inherits another one's state.
 */
@Singleton
class SyncStateStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun lastCheckAt(key: String): Long = prefs.getLong("$key.check", 0L)

    fun lastFullAt(key: String): Long = prefs.getLong("$key.full", 0L)

    fun fingerprint(key: String): String? = prefs.getString("$key.fp", null)

    /** The server was asked and nothing needed downloading. */
    fun markChecked(key: String, now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong("$key.check", now).apply()
    }

    /** A full download finished with no failed request. */
    fun markFullSync(key: String, fingerprint: String?, now: Long = System.currentTimeMillis()) {
        val editor = prefs.edit()
        editor.putLong("$key.check", now)
        editor.putLong("$key.full", now)
        if (fingerprint != null) editor.putString("$key.fp", fingerprint) else editor.remove("$key.fp")
        editor.apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "campusone_sync_state"
    }
}
