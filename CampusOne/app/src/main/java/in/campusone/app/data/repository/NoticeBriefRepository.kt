package `in`.campusone.app.data.repository

import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.domain.model.NoticeBrief
import `in`.campusone.app.domain.model.NoticeBriefParser
import `in`.campusone.app.domain.model.NoticeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Generates and caches a grounded brief for a notice through the server-side
 * `notice-brief` Edge Function. The AI provider key never reaches the client.
 * Only the notice title/body/source URL leave the device; the user identity is
 * used for authentication and rate limiting, never as AI prompt content.
 */
@Singleton
class NoticeBriefRepository @Inject constructor(
    private val authManager: AuthManager,
    private val prefs: UserPreferencesRepository
) {
    suspend fun cached(notice: NoticeItem): NoticeBrief? {
        val raw = prefs.noticeBrief(cacheKey(notice)) ?: return null
        return NoticeBriefParser.parse(raw, notice.body)
    }

    suspend fun generate(notice: NoticeItem): Result<NoticeBrief> = withContext(Dispatchers.IO) {
        runCatching {
            val session = authManager.currentSession()
                ?: throw IllegalStateException("Sign in to generate an AI brief")
            val baseUrl = authManager.config.edgeFunctionUrl.trimEnd('/')
            if (baseUrl.isBlank()) throw IllegalStateException("AI brief is not configured")
            val language = prefs.languageTag.first().ifBlank { "en" }
            val body = JSONObject()
                .put("notice_id", notice.id)
                .put("title", notice.title.take(300))
                .put("body", notice.body.take(12_000))
                .put("source_url", notice.attachmentUrl.orEmpty().take(500))
                .put("language", language.take(8))
                .toString()
                .toByteArray(StandardCharsets.UTF_8)

            var token = session.accessToken
            var retried = false
            while (true) {
                var connection: HttpURLConnection? = null
                try {
                    val conn = (URL("$baseUrl/notice-brief").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("apikey", authManager.config.anonKey)
                        setRequestProperty("Authorization", "Bearer $token")
                        setRequestProperty("Content-Type", "application/json")
                        connectTimeout = 15_000
                        readTimeout = 45_000
                        doOutput = true
                    }
                    connection = conn
                    conn.outputStream.use { it.write(body) }
                    val code = conn.responseCode
                    val response = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.use { it.readBytes().toString(StandardCharsets.UTF_8) }
                        .orEmpty()
                    if (code == HttpURLConnection.HTTP_UNAUTHORIZED && !retried) {
                        val refreshed = authManager.refreshAccessToken()
                        if (!refreshed.isNullOrBlank()) {
                            token = refreshed
                            retried = true
                            continue
                        }
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException(
                            runCatching { JSONObject(response).optString("error") }
                                .getOrNull()
                                ?.takeIf { it.isNotBlank() }
                                ?: "AI brief failed (HTTP $code)"
                        )
                    }
                    val briefJson = JSONObject(response).optJSONObject("brief")?.toString()
                        ?: throw IllegalStateException("AI brief returned no content")
                    val brief = NoticeBriefParser.parse(briefJson, notice.body)
                        ?: throw IllegalStateException("AI brief could not be verified against the notice")
                    prefs.saveNoticeBrief(cacheKey(notice), briefJson)
                    return@runCatching brief
                } finally {
                    connection?.disconnect()
                }
            }
        }
    }

    private fun cacheKey(notice: NoticeItem): String =
        notice.id + "_" + MessageDigest.getInstance("SHA-256")
            .digest(notice.body.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
}
