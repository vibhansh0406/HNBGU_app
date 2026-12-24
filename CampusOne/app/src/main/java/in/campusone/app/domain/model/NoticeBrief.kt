package `in`.campusone.app.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class NoticeBrief(
    val summary: String,
    val deadlines: List<String> = emptyList(),
    val eligibility: List<String> = emptyList(),
    val action: String = "",
    val citations: List<String> = emptyList(),
    val language: String = "en",
    val generatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Parses and validates the server's JSON. A brief is accepted only when it has
 * a useful summary and every citation is an actual sentence from the notice.
 * This keeps the UI grounded even if the model returns plausible-sounding text.
 */
object NoticeBriefParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val whitespace = Regex("\\s+")

    fun parse(raw: String, noticeBody: String): NoticeBrief? {
        val brief = runCatching { json.decodeFromString<NoticeBrief>(raw) }.getOrNull() ?: return null
        val summary = brief.summary.trim()
        if (summary.length !in 20..1200) return null
        val citations = brief.citations
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(6)
        if (citations.isEmpty()) return null
        val normalizedBody = normalize(noticeBody)
        if (citations.any { normalize(it).let { c -> c.length < 12 || c !in normalizedBody } }) return null
        return brief.copy(
            summary = summary,
            deadlines = brief.deadlines.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8),
            eligibility = brief.eligibility.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8),
            action = brief.action.trim().take(600),
            citations = citations,
            language = brief.language.take(8)
        )
    }

    private fun normalize(value: String): String =
        value.lowercase().replace(whitespace, " ").trim()
}
