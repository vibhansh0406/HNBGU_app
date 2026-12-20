package `in`.campusone.app.data.remote

data class AcademicReviewCursor(val createdAt: Long, val id: String)

data class AcademicReviewCounts(val total: Int, val unassigned: Int, val inProgress: Int, val submitted: Int)

data class AcademicReviewPage(
    val rows: List<Map<String, Any>>,
    val counts: AcademicReviewCounts,
    val next: AcademicReviewCursor?
) {
    /** New pages retain the latest exact counts and boundary, not the loaded row count. */
    fun append(page: AcademicReviewPage): AcademicReviewPage =
        page.copy(rows = (rows + page.rows).distinctBy { it["id"] })
}

internal fun decodeAcademicReviewPage(payload: Map<*, *>, rows: List<Map<String, Any>>, limit: Int): AcademicReviewPage {
    fun count(key: String): Int = (payload[key] as? Number)?.toInt()?.takeIf { it >= 0 }
        ?: error("Invalid review count: $key")
    val counts = AcademicReviewCounts(count("total"), count("unassigned"), count("in_progress"), count("submitted"))
    require(counts.total == counts.unassigned + counts.inProgress + counts.submitted)
    require(rows.size <= limit && rows.size <= counts.total)
    val keys = rows.map {
        val id = (it["id"] as? String)?.takeIf(String::isNotBlank) ?: error("Invalid review id")
        val created = (it["created_at"] as? Number)?.toLong() ?: error("Invalid review date")
        AcademicReviewCursor(created, id)
    }
    require(keys.distinct().size == keys.size)
    val more = payload["has_more"] as? Boolean ?: error("Missing page marker")
    require(!more || rows.size == limit)
    return AcademicReviewPage(rows, counts, if (more) keys.last() else null)
}
