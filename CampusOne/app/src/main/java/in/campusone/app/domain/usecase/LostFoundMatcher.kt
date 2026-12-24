package `in`.campusone.app.domain.usecase

import `in`.campusone.app.data.local.entity.LostFoundEntity
import kotlin.math.abs

data class LostFoundMatch(
    val item: LostFoundEntity,
    val score: Int,
    val reasons: List<String>
)

/**
 * Deterministic, offline matching between a student's lost item and found
 * posts (or vice versa). It deliberately uses only local fields, never an AI
 * call, and only suggests; the student still sends a claim request.
 */
object LostFoundMatcher {
    private const val RECENT_WINDOW_MILLIS = 7L * 24 * 60 * 60 * 1000
    private val stopWords = setOf(
        "the", "a", "an", "and", "or", "for", "with", "near", "my", "is", "was",
        "lost", "found", "item", "please", "someone", "have", "has", "this", "that"
    )

    fun matches(
        source: LostFoundEntity,
        candidates: List<LostFoundEntity>,
        limit: Int = 3
    ): List<LostFoundMatch> {
        if (source.type !in setOf("LOST", "FOUND")) return emptyList()
        val opposite = if (source.type == "LOST") "FOUND" else "LOST"
        val sourceTokens = tokens("${source.itemTitle} ${source.description} ${source.category} ${source.location}")
        return candidates.asSequence()
            .filter { it.id != source.id }
            .filter { it.type == opposite }
            .filter { !it.isHidden && !it.isArchived && !it.isResolved }
            .filter { it.collegeId == source.collegeId }
            .map { candidate ->
                val reasons = mutableListOf<String>()
                var score = 0
                if (candidate.category.equals(source.category, ignoreCase = true)) {
                    score += 3
                    reasons += "same category"
                }
                val shared = sourceTokens intersect tokens(
                    "${candidate.itemTitle} ${candidate.description} ${candidate.category} ${candidate.location}"
                )
                if (shared.isNotEmpty()) {
                    score += shared.size.coerceAtMost(6)
                    reasons += "shared details"
                }
                if ((tokens(source.location) intersect tokens(candidate.location)).isNotEmpty()) {
                    score += 2
                    reasons += "same area"
                }
                if (abs(candidate.createdAtMillis - source.createdAtMillis) <= RECENT_WINDOW_MILLIS) {
                    score += 1
                    reasons += "recent post"
                }
                LostFoundMatch(candidate, score, reasons)
            }
            .filter { it.score >= 4 }
            .sortedByDescending { it.score }
            .take(limit)
            .toList()
    }

    private fun tokens(value: String): Set<String> =
        value.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in stopWords }
            .toSet()
}
