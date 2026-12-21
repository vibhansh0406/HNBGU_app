package `in`.campusone.app.data.repository

import `in`.campusone.app.data.remote.AuthManager
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class PushTestSequenceResult(
    val sequence: Int,
    val accepted: Boolean,
    val error: String? = null,
    val messageId: String? = null
)

data class PushTestRunResult(
    val deviceName: String,
    val accepted: Int,
    val failed: Int,
    val results: List<PushTestSequenceResult>
)

@Singleton
class PushTestNotificationRepository @Inject constructor(
    private val authManager: AuthManager
) {
    suspend fun sendFourTestNotifications(): PushTestRunResult = withContext(Dispatchers.IO) {
        if (!authManager.ensureFreshToken()) {
            throw IllegalStateException("Your CampusOne session has expired. Sign in again.")
        }

        val sessionToken = authManager.currentSession()?.accessToken
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("No active CampusOne session was found.")

        val config = authManager.config
        if (config.edgeFunctionUrl.isBlank() || config.anonKey.isBlank()) {
            throw IllegalStateException("Supabase is not configured in this build.")
        }

        val endpoint = config.edgeFunctionUrl.trimEnd('/') + "/send-test-notification"
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.setRequestProperty("apikey", config.anonKey)
            connection.setRequestProperty("Authorization", "Bearer " + sessionToken)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.connectTimeout = 15_000
            connection.readTimeout = 100_000
            connection.doOutput = true
            connection.outputStream.use { output ->
                output.write("{}".toByteArray(Charsets.UTF_8))
            }

            val statusCode = connection.responseCode
            val responseBody = (if (statusCode in 200..299) connection.inputStream else connection.errorStream)
                ?.use { input -> String(input.readBytes(), Charsets.UTF_8) }
                .orEmpty()

            if (statusCode !in 200..299) {
                throw IllegalStateException(errorMessage(responseBody, statusCode))
            }

            val payload = runCatching { JSONObject(responseBody) }.getOrElse {
                throw IllegalStateException("Supabase returned an unreadable test result.")
            }
            val resultsJson = payload.optJSONArray("results")
            val results = buildList {
                if (resultsJson != null) {
                    for (index in 0 until resultsJson.length()) {
                        val item = resultsJson.optJSONObject(index) ?: continue
                        add(
                            PushTestSequenceResult(
                                sequence = item.optInt("sequence", index + 1),
                                accepted = item.optBoolean("accepted", false),
                                error = item.optString("error").takeIf { value -> value.isNotBlank() },
                                messageId = item.optString("message_id").takeIf { value -> value.isNotBlank() }
                            )
                        )
                    }
                }
            }

            PushTestRunResult(
                deviceName = payload.optString("device_name").takeIf { it.isNotBlank() } ?: "Android device",
                accepted = payload.optInt("accepted", results.count { it.accepted }),
                failed = payload.optInt("failed", results.count { !it.accepted }),
                results = results
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun errorMessage(body: String, statusCode: Int): String {
        val payload = runCatching { JSONObject(body) }.getOrNull()
        val message = payload?.optString("error")?.takeIf { it.isNotBlank() }
        val retryAfter = payload?.optInt("retry_after_seconds", 0) ?: 0
        if (statusCode == 429) {
            return if (retryAfter > 0) {
                "A test was recently started. Try again in " + retryAfter + " seconds."
            } else {
                "A test was recently started. Wait for the cooldown to finish."
            }
        }
        return message ?: ("Supabase test request failed (HTTP " + statusCode + ").")
    }
}
