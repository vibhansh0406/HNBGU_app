package `in`.campusone.app.ui.components

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Converts supported HTTPS video URLs into trusted provider embed URLs.
 * Unknown hosts, non-HTTPS URLs and malformed provider identifiers are rejected.
 */
internal fun campusVideoEmbedUrl(rawUrl: String): String? {
    val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
    if (!uri.isAbsolute || uri.scheme?.lowercase() != "https") return null
    if (uri.userInfo != null || (uri.port != -1 && uri.port != 443)) return null

    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }

    fun queryValue(key: String): String? = uri.rawQuery
        ?.split('&')
        ?.firstNotNullOfOrNull { part ->
            val pair = part.split('=', limit = 2)
            if (pair.size == 2 && pair[0] == key) {
                runCatching { URLDecoder.decode(pair[1], StandardCharsets.UTF_8.name()) }.getOrNull()
            } else null
        }

    val youtubeHosts = setOf("youtube.com", "m.youtube.com", "youtube-nocookie.com", "youtu.be")
    if (host in youtubeHosts) {
        val id = when {
            host == "youtu.be" -> segments.firstOrNull()
            segments.firstOrNull() in setOf("shorts", "embed", "live", "v") -> segments.getOrNull(1)
            segments.firstOrNull() == "watch" -> queryValue("v")
            else -> queryValue("v")
        }?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{6,20}")) } ?: return null
        return "https://www.youtube-nocookie.com/embed/$id?playsinline=1&rel=0"
    }

    if (host == "vimeo.com" || host == "player.vimeo.com") {
        val id = if (host == "player.vimeo.com" && segments.firstOrNull() == "video") {
            segments.getOrNull(1)
        } else {
            segments.firstOrNull()
        }?.takeIf { it.matches(Regex("[0-9]{5,12}")) } ?: return null
        return "https://player.vimeo.com/video/$id?playsinline=1"
    }

    if (host == "dailymotion.com" || host == "dai.ly") {
        val id = if (host == "dai.ly") segments.firstOrNull()
        else if (segments.firstOrNull() == "video") segments.getOrNull(1)
        else null
        val safeId = id?.takeIf { it.matches(Regex("[A-Za-z0-9]{6,16}")) } ?: return null
        return "https://www.dailymotion.com/embed/video/$safeId"
    }

    return null
}
