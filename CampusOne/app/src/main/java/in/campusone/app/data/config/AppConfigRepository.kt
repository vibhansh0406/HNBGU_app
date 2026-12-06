package `in`.campusone.app.data.config

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.campusone.app.data.remote.SupabaseClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads [AppConfig] from Supabase (`campusone_app_config` RPC) and caches the
 * last good copy on the device. A failed request never changes the current
 * config, so the app keeps working offline or before the migration is applied.
 */
@Singleton
class AppConfigRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val supabaseClient: SupabaseClient
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val refreshMutex = Mutex()

    @Volatile
    private var lastAttemptAt = 0L

    private val _config = MutableStateFlow(loadCached())
    val config: StateFlow<AppConfig> = _config.asStateFlow()

    private val _dismissed = MutableStateFlow(
        DismissedUpdate(prefs.getInt(KEY_DISMISSED_CODE, 0), prefs.getLong(KEY_DISMISSED_AT, 0L))
    )
    val dismissedUpdate: StateFlow<DismissedUpdate> = _dismissed.asStateFlow()

    /**
     * @param force true for user-initiated retry; otherwise at most one request
     * per [MIN_REFRESH_INTERVAL_MILLIS] (failures count, so being offline does
     * not cause a request storm).
     * @return true when a fresh config was loaded.
     */
    suspend fun refresh(force: Boolean = false): Boolean {
        if (!force && isThrottled()) return false
        return refreshMutex.withLock {
            if (!force && isThrottled()) return@withLock false
            lastAttemptAt = System.currentTimeMillis()
            val response = try {
                supabaseClient.rpc(RPC_NAME)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withLock false
            }
            if (!response.isSuccess) return@withLock false
            val raw = response.data as? Map<*, *> ?: return@withLock false
            val plain = raw.entries.associate { it.key.toString() to unwrap(it.value) }
            _config.value = AppConfig.fromMap(plain)
            persist(plain)
            true
        }
    }

    fun dismissOptionalUpdate(versionCode: Int) {
        val now = System.currentTimeMillis()
        _dismissed.value = DismissedUpdate(versionCode, now)
        prefs.edit().putInt(KEY_DISMISSED_CODE, versionCode).putLong(KEY_DISMISSED_AT, now).apply()
    }

    private fun isThrottled(): Boolean =
        (System.currentTimeMillis() - lastAttemptAt) in 0L until MIN_REFRESH_INTERVAL_MILLIS

    private fun persist(plain: Map<String, Any?>) {
        runCatching {
            prefs.edit().putString(KEY_JSON, JSONObject(plain).toString()).apply()
        }
    }

    private fun loadCached(): AppConfig {
        val json = prefs.getString(KEY_JSON, null) ?: return AppConfig()
        return try {
            val parsed = AppConfig.fromMap(JSONObject(json).toPlainMap())
            // A cached "maintenance on" must never lock someone out while offline:
            // maintenance is only enforced from a config fetched in this session.
            parsed.copy(maintenanceMode = false)
        } catch (_: Exception) {
            AppConfig()
        }
    }

    private fun JSONObject.toPlainMap(): Map<String, Any?> {
        val out = HashMap<String, Any?>()
        val names = keys()
        while (names.hasNext()) {
            val key = names.next()
            out[key] = unwrap(opt(key))
        }
        return out
    }

    private fun unwrap(value: Any?): Any? = when {
        value == null || value === JSONObject.NULL -> null
        value is JSONObject -> value.toPlainMap()
        value is Map<*, *> -> value.entries.associate { it.key.toString() to unwrap(it.value) }
        value is org.json.JSONArray -> null
        else -> value
    }

    private companion object {
        const val RPC_NAME = "campusone_app_config"
        const val PREFS_NAME = "campusone_app_config"
        const val KEY_JSON = "config_json"
        const val KEY_DISMISSED_CODE = "dismissed_update_code"
        const val KEY_DISMISSED_AT = "dismissed_update_at"
        const val MIN_REFRESH_INTERVAL_MILLIS = 30 * 60_000L
    }
}
