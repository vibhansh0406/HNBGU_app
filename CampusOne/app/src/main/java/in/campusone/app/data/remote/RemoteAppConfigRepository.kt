package `in`.campusone.app.data.remote

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class RemoteAnnouncement(
    val id: String,
    val title: String,
    val body: String,
    val enabled: Boolean,
    val actionLabel: String? = null,
    val actionUrl: String? = null
)

data class RemoteMaintenance(
    val enabled: Boolean = false,
    val message: String = ""
)

data class RemoteAppConfig(
    val revision: Int = 0,
    val updatedAt: String? = null,
    val maintenance: RemoteMaintenance = RemoteMaintenance(),
    val features: Map<String, Boolean> = emptyMap(),
    val announcements: List<RemoteAnnouncement> = emptyList()
) {
    fun isFeatureEnabled(key: String): Boolean = features[key] ?: true

    fun toRequestJson(): JSONObject {
        val featureJson = JSONObject()
        features.forEach { (key, value) -> featureJson.put(key, value) }
        val announcementJson = JSONArray()
        announcements.forEach { item ->
            announcementJson.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("body", item.body)
                put("enabled", item.enabled)
                item.actionLabel?.let { put("actionLabel", it) }
                item.actionUrl?.let { put("actionUrl", it) }
            })
        }
        return JSONObject().apply {
            put("maintenance", JSONObject().apply {
                put("enabled", maintenance.enabled)
                put("message", maintenance.message)
            })
            put("features", featureJson)
            put("announcements", announcementJson)
        }
    }

    companion object {
        val DEFAULT = RemoteAppConfig()

        fun fromJson(json: JSONObject): RemoteAppConfig {
            val maintenanceJson = json.optJSONObject("maintenance") ?: JSONObject()
            val featureJson = json.optJSONObject("features") ?: JSONObject()
            val features = mutableMapOf<String, Boolean>()
            val featureKeys = featureJson.keys()
            while (featureKeys.hasNext()) {
                val key = featureKeys.next()
                features[key] = featureJson.optBoolean(key, true)
            }
            val announcements = mutableListOf<RemoteAnnouncement>()
            val announcementArray = json.optJSONArray("announcements") ?: JSONArray()
            for (index in 0 until announcementArray.length()) {
                val item = announcementArray.optJSONObject(index) ?: continue
                val title = item.optString("title").takeIf { it.isNotBlank() } ?: continue
                announcements += RemoteAnnouncement(
                    id = item.optString("id", "announcement_$index"),
                    title = title,
                    body = item.optString("body"),
                    enabled = item.optBoolean("enabled", true),
                    actionLabel = item.optString("actionLabel").takeIf { it.isNotBlank() },
                    actionUrl = item.optString("actionUrl").takeIf { it.startsWith("https://") }
                )
            }
            return RemoteAppConfig(
                revision = json.optInt("revision", 0),
                updatedAt = json.optString("updatedAt").takeIf { it.isNotBlank() && it != "null" },
                maintenance = RemoteMaintenance(
                    enabled = maintenanceJson.optBoolean("enabled", false),
                    message = maintenanceJson.optString("message")
                ),
                features = features,
                announcements = announcements
            )
        }
    }
}

@Singleton
class RemoteAppConfigRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val supabaseConfig: SupabaseConfig,
    private val sessionStore: SessionStore
) {
    private val preferences = context.getSharedPreferences("campusone_remote_config", Context.MODE_PRIVATE)
    private val workerBase = supabaseConfig.storageApiUrl.trimEnd('/')
    private val _config = MutableStateFlow(readCached())
    val config: StateFlow<RemoteAppConfig> = _config.asStateFlow()

    private fun readCached(): RemoteAppConfig {
        val raw = preferences.getString("config_json", null) ?: return RemoteAppConfig.DEFAULT
        return runCatching { RemoteAppConfig.fromJson(JSONObject(raw)) }
            .getOrDefault(RemoteAppConfig.DEFAULT)
    }

    private fun saveConfig(value: RemoteAppConfig) {
        preferences.edit().putString("config_json", value.toRequestJson().apply {
            put("revision", value.revision)
            value.updatedAt?.let { put("updatedAt", it) }
        }.toString()).apply()
        _config.value = value
    }

    suspend fun refresh(): Result<RemoteAppConfig> = withContext(Dispatchers.IO) {
        runCatching {
            if (workerBase.isBlank()) return@runCatching _config.value
            val connection = URL("$workerBase/v1/config").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.setRequestProperty("Accept", "application/json")
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IllegalStateException("Remote config unavailable ($code)")
                val parsed = RemoteAppConfig.fromJson(JSONObject(body))
                saveConfig(parsed)
                parsed
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun publish(value: RemoteAppConfig): Result<RemoteAppConfig> = withContext(Dispatchers.IO) {
        runCatching {
            if (workerBase.isBlank()) throw IllegalStateException("Remote configuration server is not connected")
            val token = sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Sign in again before publishing configuration")
            val body = value.toRequestJson().toString().toByteArray(Charsets.UTF_8)
            val connection = URL("$workerBase/v1/admin/config").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "PUT"
                connection.doOutput = true
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
                val code = connection.responseCode
                val responseBody = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    throw IllegalStateException("Publish failed ($code): ${responseBody.take(180)}")
                }
                val response = JSONObject(responseBody)
                val published = RemoteAppConfig.fromJson(response.optJSONObject("config") ?: value.toRequestJson())
                saveConfig(published)
                published
            } finally {
                connection.disconnect()
            }
        }
    }
}
