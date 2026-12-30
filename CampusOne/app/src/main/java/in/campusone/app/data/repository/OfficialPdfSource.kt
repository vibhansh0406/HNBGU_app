package `in`.campusone.app.data.repository

import java.io.ByteArrayOutputStream
import java.net.URI
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal object OfficialPdfSource {
    private const val LIMIT = 24 * 1024 * 1024

    fun isDirectPdf(source: String): Boolean = runCatching {
        val uri = URI(source)
        uri.scheme == "https" && uri.rawAuthority in setOf("hnbgu.ac.in", "www.hnbgu.ac.in") &&
            uri.rawPath.orEmpty().startsWith("/sites/default/files/") && uri.path.orEmpty().endsWith(".pdf", ignoreCase = true)
    }.getOrDefault(false)

    fun fetch(source: String, expected: String?): ByteArray? {
        val uri = URI(source)
        if (uri.scheme != "https" || uri.rawAuthority !in setOf("hnbgu.ac.in", "www.hnbgu.ac.in") ||
            !uri.rawPath.orEmpty().startsWith("/sites/default/files/") ||
            (expected == null && !uri.path.endsWith(".pdf", ignoreCase = true)) ||
            (expected != null && !expected.matches(Regex("[0-9a-f]{64}")))
        ) return null
        val connection = uri.toURL().openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3000
            connection.readTimeout = 7500
            if (connection.responseCode != 200 || connection.contentLengthLong > LIMIT) return null
            val digest = MessageDigest.getInstance("SHA-256")
            val output = ByteArrayOutputStream()
            connection.inputStream.use { stream ->
                val buffer = ByteArray(32768)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > LIMIT) return null
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (expected != null && actual != expected) return null
            val bytes = output.toByteArray()
            return bytes.takeIf { it.size >= 5 && String(it, 0, 5, Charsets.US_ASCII) == "%PDF-" }
        } finally {
            connection.disconnect()
        }
    }
}
