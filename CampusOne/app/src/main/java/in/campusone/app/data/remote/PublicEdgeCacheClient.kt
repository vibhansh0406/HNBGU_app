package `in`.campusone.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cloudflare KV public edge cache client (`campusone-public-cache` Worker).
 *
 * Security boundary:
 * - ONLY fetches strictly public university-wide datasets (public notices and
 *   public academic calendar events) over HTTPS.
 * - NEVER sends Authorization headers, API keys, JWTs, or private identifiers.
 * - Validates every row against [PublicCachePolicy] before caching or returning.
 * - Uses ETag / If-None-Match (304 Not Modified), gzip decompression, in-flight
 *   request coalescing, epoch-guarded clears, and a fail-open circuit breaker.
 */
@Singleton
class PublicEdgeCacheClient @Inject constructor(
    private val config: SupabaseConfig
) {
    private data class CachedEntry(val etag: String, val rows: List<Map<String, Any>>)

    private val etagCache = ConcurrentHashMap<String, CachedEntry>()
    private val coalescer = InFlightCoalescer<String, List<Map<String, Any>>?>()
    private val circuitBreaker = CircuitBreaker(failureThreshold = 3, openDurationMs = 60_000L)
    private val cacheEpoch = AtomicInteger(0)

    fun isConfigured(): Boolean = PublicCachePolicy.isValidPublicCacheUrl(config.publicCacheUrl)

    suspend fun fetchPublicNotices(): List<Map<String, Any>>? =
        fetchPublicList("/v1/public/notices", PublicCachePolicy::isPublicNoticeEligible)

    suspend fun fetchPublicAcademicCalendar(): List<Map<String, Any>>? =
        fetchPublicList("/v1/public/calendar", PublicCachePolicy::isPublicCalendarEligible)

    fun clearCache() {
        cacheEpoch.incrementAndGet()
        etagCache.clear()
        circuitBreaker.reset()
    }

    private suspend fun fetchPublicList(
        path: String,
        validator: (Map<String, Any>) -> Boolean
    ): List<Map<String, Any>>? {
        val base = config.publicCacheUrl.trim().trimEnd('/')
        if (!PublicCachePolicy.isValidPublicCacheUrl(base) || !circuitBreaker.allowRequest()) return null
        val startEpoch = cacheEpoch.get()

        return coalescer.coalesce("$startEpoch:$path") {
            withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    val url = "$base$path"
                    conn = (URL(url).openConnection() as HttpURLConnection)
                    conn.requestMethod = "GET"
                    conn.setRequestProperty("Accept", "application/json")
                    conn.setRequestProperty("Accept-Encoding", "gzip")
                    if (cacheEpoch.get() == startEpoch) {
                        etagCache[path]?.etag?.let { conn.setRequestProperty("If-None-Match", it) }
                    }
                    conn.connectTimeout = 5_000
                    conn.readTimeout = 6_000

                    val code = conn.responseCode
                    if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                        circuitBreaker.recordSuccess()
                        return@withContext if (cacheEpoch.get() == startEpoch) etagCache[path]?.rows else null
                    }
                    if (code !in 200..299) {
                        circuitBreaker.recordFailure()
                        return@withContext null
                    }
                    val raw = readStream(conn.inputStream, conn.contentEncoding)
                    val parsed = parseRows(String(raw, StandardCharsets.UTF_8))
                    if (parsed == null || !parsed.all(validator)) {
                        circuitBreaker.recordFailure()
                        return@withContext null
                    }
                    val etag = conn.getHeaderField("ETag")?.trim().orEmpty()
                    if (etag.isNotBlank() && cacheEpoch.get() == startEpoch) {
                        etagCache[path] = CachedEntry(etag, parsed)
                    }
                    circuitBreaker.recordSuccess()
                    if (cacheEpoch.get() == startEpoch) parsed else null
                } catch (_: Exception) {
                    circuitBreaker.recordFailure()
                    null
                } finally {
                    conn?.disconnect()
                }
            }
        }
    }

    private fun readStream(stream: InputStream, encoding: String?): ByteArray {
        val decoded = if (encoding?.contains("gzip", ignoreCase = true) == true) {
            GZIPInputStream(stream)
        } else {
            stream
        }
        return decoded.use { it.readBytes() }
    }

    private fun parseRows(json: String): List<Map<String, Any>>? = runCatching<List<Map<String, Any>>?> {
        val trimmed = json.trimStart()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("data") ?: return@runCatching null
            else -> return@runCatching null
        }
        buildList<Map<String, Any>> {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: return@runCatching null
                add(obj.toMapAny())
            }
        }
    }.getOrNull()

    private fun JSONObject.toMapAny(): Map<String, Any> {
        val map = mutableMapOf<String, Any?>()
        val keys = keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = convert(opt(key))
        }
        @Suppress("UNCHECKED_CAST")
        return map as Map<String, Any>
    }

    private fun convert(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> value.toMapAny()
        is JSONArray -> (0 until value.length()).map { convert(value.opt(it)) }
        else -> value
    }
}
