package `in`.campusone.app.data.remote

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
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
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persisted Supabase session (access/refresh token, user id and Google avatar URL).
 * Stored in a private SharedPreferences file so the session survives process death.
 */
@Singleton
class SessionStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = createSessionPreferences(context)
    private val _session = MutableStateFlow(read())
    val session: StateFlow<SupabaseSession?> = _session.asStateFlow()

    fun save(session: SupabaseSession?) {
        val editor = prefs.edit()
        if (session == null) {
            editor.remove("access_token")
            editor.remove("refresh_token")
            editor.remove("expires_at")
            editor.remove("user_id")
            editor.remove("user_email")
            editor.remove("user_avatar_url")
        } else {
            editor.putString("access_token", session.accessToken)
            editor.putString("refresh_token", session.refreshToken)
            editor.putLong("expires_at", session.expiresAt)
            editor.putString("user_id", session.user?.id)
            editor.putString("user_email", session.user?.email)
            editor.putString("user_avatar_url", session.user?.avatarUrl)
        }
        editor.apply()
        _session.value = session
    }

    fun clear() = save(null)

    private fun read(): SupabaseSession? {
        val token = prefs.getString("access_token", null) ?: return null
        return SupabaseSession(
            accessToken = token,
            refreshToken = prefs.getString("refresh_token", null),
            expiresAt = prefs.getLong("expires_at", 0L),
            user = SupabaseUser(
                id = prefs.getString("user_id", null),
                email = prefs.getString("user_email", null),
                avatarUrl = prefs.getString("user_avatar_url", null)
            )
        )
    }

    private companion object {
        const val PREFS_NAME = "supabase_session"

        /**
         * Tokens are encrypted with a Keystore-backed master key. On upgrade
         * from the old plain file, values are copied once and the plain file is
         * cleared. If the Keystore is unavailable, the app falls back to plain
         * private preferences so the user is not signed out.
         */
        fun createSessionPreferences(context: Context): SharedPreferences {
            val plain = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val legacy = plain.all.toMap()
            if (legacy.isNotEmpty()) plain.edit().clear().commit()
            return try {
                val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
                val encrypted = EncryptedSharedPreferences.create(
                    PREFS_NAME,
                    masterKeyAlias,
                    context,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
                if (legacy.isNotEmpty()) encrypted.edit().apply {
                    legacy.forEach { (key, value) -> putValue(key, value) }
                }.apply()
                encrypted
            } catch (_: Exception) {
                if (legacy.isNotEmpty()) plain.edit().apply {
                    legacy.forEach { (key, value) -> putValue(key, value) }
                }.apply()
                plain
            }
        }

        fun SharedPreferences.Editor.putValue(key: String, value: Any?) {
            when (value) {
                is String -> putString(key, value)
                is Long -> putLong(key, value)
                is Int -> putInt(key, value)
                is Boolean -> putBoolean(key, value)
                is Float -> putFloat(key, value)
                is Set<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    putStringSet(key, value as Set<String>)
                }
            }
        }
    }
}

@Singleton
class HttpSupabaseClient @Inject constructor(
    private val config: SupabaseConfig,
    private val sessionStore: SessionStore
) : SupabaseClient {

    internal data class EtagEntry(val etag: String, val response: SupabaseResponse)

    private val baseUrl = config.url.trimEnd('/') + "/rest/v1"
    private val authBaseUrl = config.url.trimEnd('/') + "/auth/v1"
    private val etagCache = ConcurrentHashMap<String, EtagEntry>()
    private val cacheGeneration = AtomicLong(0L)
    private val getCoalescer = InFlightCoalescer<String, SupabaseResponse>()
    private val boundedExecutor = BoundedNetworkExecutor(maxConcurrent = 6)

    override val auth: SupabaseAuth = HttpSupabaseAuth(config, authBaseUrl, sessionStore) { clearCaches() }
    override val sessionFlow: StateFlow<SupabaseSession?> = sessionStore.session

    fun clearCaches() {
        cacheGeneration.incrementAndGet()
        etagCache.clear()
    }

    override fun from(table: String): SupabaseQueryBuilder =
        HttpSupabaseQueryBuilder(baseUrl, table, config, sessionStore, etagCache, cacheGeneration, getCoalescer, boundedExecutor)

    override suspend fun rpc(function: String, params: Map<String, Any>): SupabaseResponse =
        boundedExecutor.runBounded {
        withContext(Dispatchers.IO) {
            val conn = URL("$baseUrl/rpc/$function").openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.setRequestProperty("apikey", config.anonKey)
                conn.setRequestProperty(
                    "Authorization",
                    "Bearer " + (sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() } ?: config.anonKey)
                )
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Accept-Encoding", "gzip")
                conn.setRequestProperty("Prefer", "return=representation")
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.doOutput = true
                val body = if (params.isEmpty()) "{}" else toJsonObject(params).toString()
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                readResponse(conn)
            } finally {
                conn.disconnect()
            }
        }
        }

    internal fun authHeaders(): Map<String, String> {
        val token = sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() }
            ?: config.anonKey
        return mapOf(
            "apikey" to config.anonKey,
            "Authorization" to "Bearer $token",
            "Content-Type" to "application/json"
        )
    }

    private fun readResponse(conn: HttpURLConnection): SupabaseResponse {
        val code = try {
            conn.responseCode
        } catch (e: Exception) {
            return SupabaseResponse(null, e.message ?: e.javaClass.simpleName, -1)
        }
        val body = try {
            val raw = if (code in 200..299) conn.inputStream else conn.errorStream
            val stream = if (raw != null && conn.contentEncoding?.contains("gzip", ignoreCase = true) == true) GZIPInputStream(raw) else raw
            stream?.use { it.readBytes() } ?: ByteArray(0)
        } catch (e: Exception) {
            return SupabaseResponse(null, e.message ?: e.javaClass.simpleName, code)
        }
        val json = String(body, StandardCharsets.UTF_8)
        return if (code in 200..299) {
            SupabaseResponse(parseRpcJson(json), null, code)
        } else {
            val message = runCatching {
                JSONObject(json).optString("message").takeIf { it.isNotBlank() }
                    ?: JSONObject(json).optString("error").takeIf { it.isNotBlank() }
            }.getOrNull()
            SupabaseResponse(null, message ?: "HTTP $code ${json.take(300)}", code)
        }
    }

    private fun parseRpcJson(json: String): Any? {
        if (json.isBlank()) return null
        return try {
            if (json.trimStart().startsWith("[")) {
                val arr = JSONArray(json)
                buildList<Map<String, Any?>> {
                    for (i in 0 until arr.length()) {
                        val item = arr.opt(i)
                        if (item is JSONObject) add(item.toMap())
                    }
                }
            } else {
                JSONObject(json).toMap()
            }
        } catch (_: Exception) {
            json
        }
    }

    private fun toJsonValue(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> toJsonObject(value)
        is Collection<*> -> JSONArray().apply { value.forEach { put(toJsonValue(it)) } }
        is Array<*> -> JSONArray().apply { value.forEach { put(toJsonValue(it)) } }
        else -> value
    }

    private fun toJsonObject(map: Map<*, *>): JSONObject = JSONObject().apply {
        for ((k, v) in map) {
            if (k != null) put(k.toString(), toJsonValue(v))
        }
    }

    private fun JSONObject.toMap(): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        val keys = keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = opt(key)?.let { if (it === JSONObject.NULL) null else it }
        }
        return map
    }
}

private class HttpSupabaseQueryBuilder(
    private val baseUrl: String,
    private val table: String,
    private val config: SupabaseConfig,
    private val sessionStore: SessionStore,
    private val etagCache: ConcurrentHashMap<String, HttpSupabaseClient.EtagEntry>,
    private val cacheGeneration: AtomicLong,
    private val getCoalescer: InFlightCoalescer<String, SupabaseResponse>,
    private val boundedExecutor: BoundedNetworkExecutor
) : SupabaseQueryBuilder {

    private var selectColumns: String = "*"
    private val filters: MutableList<String> = mutableListOf()
    private val orders: MutableList<String> = mutableListOf()
    private var isSingle: Boolean = false
    private var maxRows: Int? = null
    private var readTimeoutMillis: Int = 15_000

    override fun select(columns: String): SupabaseQueryBuilder {
        selectColumns = columns
        return this
    }

    override fun eq(column: String, value: Any): SupabaseQueryBuilder {
        filters.add("${encode(column)}=eq.${encode(value.toString())}")
        return this
    }

    override fun neq(column: String, value: Any): SupabaseQueryBuilder {
        filters.add("${encode(column)}=neq.${encode(value.toString())}")
        return this
    }

    override fun inArray(column: String, values: List<String>): SupabaseQueryBuilder {
        if (values.isNotEmpty()) {
            val joined = values.joinToString(",") { item ->
                "\"${item.replace("\"", "\\\"")}\""
            }
            filters.add("${encode(column)}=in.($joined)")
        }
        return this
    }

    override fun lt(column: String, value: Any): SupabaseQueryBuilder {
        filters.add("${encode(column)}=lt.${encode(value.toString())}")
        return this
    }

    override fun gte(column: String, value: Any): SupabaseQueryBuilder {
        filters.add("${encode(column)}=gte.${encode(value.toString())}")
        return this
    }

    override fun or(filter: String): SupabaseQueryBuilder {
        filters.add("or=(${encode(filter)})")
        return this
    }

    override fun order(column: String, ascending: Boolean): SupabaseQueryBuilder {
        orders.add("${column}.${if (ascending) "asc" else "desc"}")
        return this
    }

    override fun limit(count: Int): SupabaseQueryBuilder {
        maxRows = count
        return this
    }

    override fun readTimeout(timeoutMillis: Int): SupabaseQueryBuilder {
        readTimeoutMillis = timeoutMillis.coerceIn(5_000, 60_000)
        return this
    }

    override fun single(): SupabaseQueryBuilder {
        isSingle = true
        return this
    }

    override suspend fun upsert(data: Map<String, Any>): SupabaseResponse =
        doUpsert(listOf(data), "id")

    override suspend fun upsert(data: List<Map<String, Any>>): SupabaseResponse =
        doUpsert(data, "id")

    override suspend fun upsert(
        data: List<Map<String, Any>>,
        onConflict: String
    ): SupabaseResponse = doUpsert(data, onConflict)

    override suspend fun insert(data: Map<String, Any>): SupabaseResponse =
        doWrite("POST", data)

    override suspend fun update(data: Map<String, Any>): SupabaseResponse =
        doWrite("PATCH", data)

    override suspend fun delete(): SupabaseResponse = doWrite("DELETE", null)

    override suspend fun execute(): SupabaseResponse = doGet()

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun buildQuery(): String {
        val params = mutableListOf("select=${encode(selectColumns)}")
        params.addAll(filters)
        params.addAll(orders)
        val rowLimit = maxRows ?: if (isSingle) 1 else null
        if (rowLimit != null) params.add("limit=$rowLimit")
        return params.joinToString("&")
    }

    private suspend fun doGet(): SupabaseResponse {
        val fullUrl = "$baseUrl/$table?${buildQuery()}"
        val startGen = cacheGeneration.get()
        val uidScope = sessionStore.session.value?.user?.id ?: "anon"
        val cacheKey = "$uidScope|$fullUrl|$isSingle"
        return getCoalescer.coalesce(cacheKey) {
            boundedExecutor.runBounded {
                withContext(Dispatchers.IO) {
                    val conn = URL(fullUrl).openConnection() as HttpURLConnection
                    try {
                        conn.requestMethod = "GET"
                        conn.setRequestProperty("apikey", config.anonKey)
                        conn.setRequestProperty(
                            "Authorization",
                            "Bearer " + (sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() } ?: config.anonKey)
                        )
                        conn.setRequestProperty("Accept-Encoding", "gzip")
                        etagCache[cacheKey]?.etag?.let { conn.setRequestProperty("If-None-Match", it) }
                        if (isSingle) conn.setRequestProperty("Accept", "application/vnd.pgrst.object+json")
                        conn.connectTimeout = 15000
                        conn.readTimeout = readTimeoutMillis
                        val code = try { conn.responseCode } catch (e: Exception) {
                            return@withContext SupabaseResponse(null, e.message ?: e.javaClass.simpleName, -1)
                        }
                        if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                            etagCache[cacheKey]?.response?.let { return@withContext it }
                        }
                        val response = readResponse(conn, code)
                        // Never repopulate cache if account switched or caches cleared while request was in flight
                        if (response.isSuccess && cacheGeneration.get() == startGen &&
                            (sessionStore.session.value?.user?.id ?: "anon") == uidScope
                        ) {
                            val etag = conn.getHeaderField("ETag")?.trim().orEmpty()
                            if (etag.isNotBlank()) {
                                if (etagCache.size > 128) etagCache.clear()
                                etagCache[cacheKey] = HttpSupabaseClient.EtagEntry(etag, response)
                            }
                        }
                        response
                    } finally {
                        conn.disconnect()
                    }
                }
            }
        }
    }

    private suspend fun doUpsert(
        data: List<Map<String, Any>>,
        onConflict: String
    ): SupabaseResponse = withContext(Dispatchers.IO) {
            if (data.isEmpty()) return@withContext SupabaseResponse(null)
            val fullUrl = "$baseUrl/$table?${buildQuery()}&on_conflict=${encode(onConflict)}"
            val conn = URL(fullUrl).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.setRequestProperty("apikey", config.anonKey)
                conn.setRequestProperty(
                    "Authorization",
                    "Bearer " + (sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() } ?: config.anonKey)
                )
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Prefer", "return=representation,resolution=merge-duplicates")
                conn.doOutput = true
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                val body = JSONArray(data).toString()
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                readResponse(conn)
            } finally {
                conn.disconnect()
            }
        }

    private suspend fun doWrite(method: String, data: Map<String, Any>?): SupabaseResponse =
        withContext(Dispatchers.IO) {
            val query = filters.joinToString("&")
            val fullUrl = if (query.isBlank()) "$baseUrl/$table" else "$baseUrl/$table?$query"
            val conn = URL(fullUrl).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = method
                conn.setRequestProperty("apikey", config.anonKey)
                conn.setRequestProperty(
                    "Authorization",
                    "Bearer " + (sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() } ?: config.anonKey)
                )
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Prefer", "return=representation")
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                if (data != null) {
                    conn.doOutput = true
                    val body = JSONObject(data).toString()
                    conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                }
                readResponse(conn)
            } finally {
                conn.disconnect()
            }
        }

    private fun readResponse(conn: HttpURLConnection, preReadCode: Int? = null): SupabaseResponse {
        val code = preReadCode ?: try {
            conn.responseCode
        } catch (e: Exception) {
            return SupabaseResponse(null, e.message ?: e.javaClass.simpleName, -1)
        }
        val body = try {
            val raw = if (code in 200..299) conn.inputStream else conn.errorStream
            val stream = if (raw != null && conn.contentEncoding?.contains("gzip", ignoreCase = true) == true) GZIPInputStream(raw) else raw
            stream?.use { it.readBytes() } ?: ByteArray(0)
        } catch (e: Exception) {
            return SupabaseResponse(null, e.message ?: e.javaClass.simpleName, code)
        }
        val json = String(body, StandardCharsets.UTF_8)
        return if (code in 200..299) {
            SupabaseResponse(parseJson(json), null, code)
        } else {
            val message = runCatching {
                JSONObject(json).optString("message").takeIf { it.isNotBlank() }
                    ?: JSONObject(json).optString("error").takeIf { it.isNotBlank() }
            }.getOrNull()
            SupabaseResponse(null, message ?: "HTTP $code ${json.take(300)}", code)
        }
    }

    private fun parseJson(json: String): Any? {
        if (json.isBlank()) return null
        return try {
            JSONArray(json).toMapList()
        } catch (_: Exception) {
            try {
                JSONObject(json).toMapAny()
            } catch (_: Exception) {
                json
            }
        }
    }

    private fun JSONObject.toMapAny(): Map<String, Any> {
        val map = mutableMapOf<String, Any?>()
        val keys = keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = convertJsonValue(opt(key))
        }
        @Suppress("UNCHECKED_CAST")
        return map as Map<String, Any>
    }

    /** Decode a top-level PostgREST row array. */
    private fun JSONArray.toMapList(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        for (i in 0 until length()) {
            val value = opt(i)
            if (value is JSONObject) list.add(value.toMapAny())
        }
        return list
    }

    /** Preserve primitives and nested objects inside JSONB arrays (provider/model lists, etc.). */
    private fun JSONArray.toAnyList(): List<Any?> =
        (0 until length()).map { index -> convertJsonValue(opt(index)) }

    private fun convertJsonValue(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> value.toMapAny()
        is JSONArray -> value.toAnyList()
        else -> value
    }
}

private class HttpSupabaseAuth(
    private val config: SupabaseConfig,
    private val authBaseUrl: String,
    private val sessionStore: SessionStore,
    private val onSessionCleared: () -> Unit = {}
) : SupabaseAuth {

    override suspend fun signInWithIdToken(provider: String, token: String): SupabaseSession? =
        withContext(Dispatchers.IO) {
            val url = "$authBaseUrl/token?grant_type=id_token"
            val safeToken = token.replace("\\", "\\\\").replace("\"", "\\\"")
            val body = """{"provider":"$provider","id_token":"$safeToken"}"""
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.setRequestProperty("apikey", config.anonKey)
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                readAuthSession(conn).also { sessionStore.save(it) }
            } finally {
                conn.disconnect()
            }
        }

    override suspend fun signOut() {
        withContext(Dispatchers.IO) {
            val token = sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() }
            if (token != null) {
                val conn = URL("$authBaseUrl/logout").openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.setRequestProperty("apikey", config.anonKey)
                    conn.setRequestProperty("Authorization", "Bearer $token")
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    conn.inputStream.use { it.readBytes() }
                } catch (_: Exception) {
                    // best-effort server logout; local session is cleared regardless
                } finally {
                    conn.disconnect()
                }
            }
        }
        sessionStore.clear()
        onSessionCleared()
    }

    override suspend fun refreshSession(refreshToken: String): Boolean =
        withContext(Dispatchers.IO) {
            val url = "$authBaseUrl/token?grant_type=refresh_token"
            val safeToken = refreshToken.replace("\\", "\\\\").replace("\"", "\\\"")
            val body = """{"refresh_token":"$safeToken"}"""
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.setRequestProperty("apikey", config.anonKey)
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                val refreshed = readAuthSession(conn)
                sessionStore.save(refreshed)
                true
            } catch (error: Exception) {
                // Only an explicit auth rejection invalidates the session.
                // Offline/timeout/DNS/5xx must keep the cached session so
                // Room-backed screens stay usable without a network.
                val httpCode = Regex("Auth failed \\((\\d{3})\\)")
                    .find(error.message.orEmpty())
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (httpCode in listOf(400, 401, 403)) sessionStore.clear()
                false
            } finally {
                conn.disconnect()
            }
        }

    override val currentSession: SupabaseSession?
        get() = sessionStore.session.value

    override val currentUser: SupabaseUser?
        get() = currentSession?.user

    override fun authStateChanges(callback: (SupabaseSession?) -> Unit) {
        callback(currentSession)
    }

    private fun readAuthSession(conn: HttpURLConnection): SupabaseSession {
        val code = try {
            conn.responseCode
        } catch (e: Exception) {
            throw IllegalStateException("Auth network error: ${e.message}")
        }
        val body = try {
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            stream?.use { it.readBytes() } ?: ByteArray(0)
        } catch (_: Exception) {
            ByteArray(0)
        }
        if (code !in 200..299) {
            val raw = String(body, StandardCharsets.UTF_8)
            val detail = try {
                val obj = JSONObject(raw)
                listOf("error_description", "msg", "message", "error")
                    .firstNotNullOfOrNull { key -> obj.optString(key).takeIf { it.isNotBlank() } }
            } catch (_: Exception) {
                null
            }
            throw IllegalStateException("Auth failed ($code): ${detail ?: raw.take(120)}")
        }
        return try {
            val obj = JSONObject(String(body, StandardCharsets.UTF_8))
            val accessToken = obj.optString("access_token").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Auth response missing access_token")
            val refreshToken = obj.optString("refresh_token").takeIf { it.isNotBlank() }
            val expiresIn = obj.optLong("expires_in", 3600L)
            val userObj = obj.optJSONObject("user")
            val meta = userObj?.optJSONObject("user_metadata")
                ?: userObj?.optJSONObject("raw_user_meta_data")
            val identity = userObj?.optJSONArray("identities")
                ?.optJSONObject(0)
                ?.optJSONObject("identity_data")
            val avatarUrl = meta?.optString("avatar_url")?.takeIf { it.isNotBlank() }
                ?: meta?.optString("picture")?.takeIf { it.isNotBlank() }
                ?: identity?.optString("avatar_url")?.takeIf { it.isNotBlank() }
                ?: identity?.optString("picture")?.takeIf { it.isNotBlank() }
            SupabaseSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAt = System.currentTimeMillis() + expiresIn * 1000,
                user = SupabaseUser(
                    id = userObj?.optString("id")?.takeIf { it.isNotBlank() },
                    email = userObj?.optString("email")?.takeIf { it.isNotBlank() },
                    avatarUrl = avatarUrl
                )
            )
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException("Auth response parse failed: ${e.message}")
        }
    }
}