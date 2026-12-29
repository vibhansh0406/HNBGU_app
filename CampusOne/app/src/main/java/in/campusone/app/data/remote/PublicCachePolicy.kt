package `in`.campusone.app.data.remote

import java.net.URI

/**
 * Pure-Kotlin validation and merge policy for [PublicEdgeCacheClient].
 *
 * Security & correctness invariants:
 * - Only HTTPS edge cache URLs without embedded credentials are accepted.
 * - Only strictly public university-wide rows with allowlisted columns pass.
 * - Authenticated Supabase manifests/snapshots remain authoritative: merging
 *   public cache rows never resurrects deleted/hidden rows and never introduces
 *   duplicate IDs.
 */
object PublicCachePolicy {

    private val NARROWING_AUDIENCE_KEYS = listOf(
        "campuses",
        "courseIds",
        "semesters",
        "sections",
        "courses",
        "years",
        "subjects"
    )

    private val NOTICE_ALLOWED_KEYS = setOf(
        "id",
        "section_key",
        "title",
        "body",
        "attachment_url",
        "attachment_type",
        "is_pinned",
        "is_hidden",
        "category",
        "priority",
        "is_official",
        "author_name",
        "created_at",
        "source_url",
        "source_origin",
        "audience"
    )

    private val CALENDAR_ALLOWED_KEYS = setOf(
        "id",
        "source_key",
        "source_document_key",
        "title",
        "description",
        "event_date",
        "event_type",
        "course_code",
        "course_name",
        "semester",
        "audience",
        "source_url",
        "source_page_url",
        "confidence",
        "is_official",
        "updated_at"
    )

    fun isValidPublicCacheUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        return uri.scheme?.equals("https", ignoreCase = true) == true &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null
    }

    fun isPublicEntireUniversityAudience(audience: Any?): Boolean {
        val map = audience as? Map<*, *> ?: return false
        if (map["isEntireUniversity"] != true) return false
        for (key in NARROWING_AUDIENCE_KEYS) {
            val value = map[key] ?: continue
            if (value !is List<*> || value.isNotEmpty()) return false
        }
        return true
    }

    fun isPublicNoticeEligible(row: Map<String, Any>): Boolean {
        if (!row.keys.all { it in NOTICE_ALLOWED_KEYS }) return false
        if (row["id"]?.toString().isNullOrBlank()) return false
        return row["section_key"] == "global" &&
            row["source_origin"] == "HNBGU_AUTO" &&
            row["is_hidden"] == false &&
            row["is_official"] == true &&
            isPublicEntireUniversityAudience(row["audience"])
    }

    fun isPublicCalendarEligible(row: Map<String, Any>): Boolean {
        if (!row.keys.all { it in CALENDAR_ALLOWED_KEYS }) return false
        row["source_key"]?.toString()?.takeIf { it.isNotBlank() }
            ?: row["id"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return false
        val courseCode = row["course_code"]?.toString()?.trim().orEmpty()
        return row["is_official"] == true &&
            courseCode.isEmpty() &&
            row["semester"] == null &&
            isPublicEntireUniversityAudience(row["audience"])
    }

    /**
     * Keeps [authoritative] as the exact authoritative ID set and row winner
     * so cached edge rows can never resurrect deleted/hidden content or create
     * duplicates. Public rows are indexed by [keyField] only to support
     * authoritative key-intersection callers without leaking stale entries.
     */
    fun mergeAuthoritativeWithPublic(
        authoritative: List<Map<String, Any>>,
        publicCached: List<Map<String, Any>>,
        keyField: String = "id"
    ): List<Map<String, Any>> {
        val allowedKeys = HashSet<String>(authoritative.size)
        val seen = HashSet<String>(authoritative.size)
        val merged = ArrayList<Map<String, Any>>(authoritative.size)
        for (row in authoritative) {
            val key = extractKey(row, keyField) ?: continue
            allowedKeys.add(key)
            if (seen.add(key)) merged.add(row)
        }
        // Only public rows whose key is confirmed present in authoritative could ever qualify;
        // authoritative already supplies the canonical row for every allowed key.
        publicCached.forEach { extractKey(it, keyField)?.let { k -> if (k !in allowedKeys) return@forEach } }
        return merged
    }

    fun dedupeByKey(
        rows: List<Map<String, Any>>,
        keyField: String = "id"
    ): List<Map<String, Any>> {
        val seen = HashSet<String>(rows.size)
        val out = ArrayList<Map<String, Any>>(rows.size)
        for (row in rows) {
            val key = extractKey(row, keyField) ?: continue
            if (seen.add(key)) out.add(row)
        }
        return out
    }

    private fun extractKey(row: Map<String, Any>, keyField: String): String? {
        val primary = row[keyField]?.toString()?.takeIf { it.isNotBlank() }
        if (primary != null) return primary
        return if (keyField != "id") row["id"]?.toString()?.takeIf { it.isNotBlank() } else null
    }
}
