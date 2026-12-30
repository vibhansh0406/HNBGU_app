package `in`.campusone.app.data.remote

import java.security.MessageDigest

/** Reconstruct only the two public text fields. Never trust an unverified edge row. */
internal object VerifiedEdgeNoticePayload {
    fun hydrate(head: String, tail: String, title: Any?, body: Any?, expected: String, secondField: String = "body"): String? {
        if ((title != null && title !is String) || (body != null && body !is String)) return null
        if (secondField != "body" && secondField != "description") return null
        val payload = head + quote(title as String?) + ",\"$secondField\":" + quote(body as String?) + tail
        val actual = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        return payload.takeIf { actual == expected }
    }

    // PostgreSQL row_to_json uses unescaped UTF-8 and standard JSON control escapes.
    // Any different serialization fails the full-row digest and falls back to v2.
    private fun quote(value: String?): String {
        if (value == null) return "null"
        return buildString {
            append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\b' -> append("\\b")
                    '\u000c' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 32) append("\\u" + ch.code.toString(16).padStart(4, '0')) else append(ch)
                }
            }
            append('"')
        }
    }
}
