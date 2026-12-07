package `in`.campusone.app.data.remote

import java.net.URI

internal sealed interface StorageUrlTarget {
    data class StorageObject(val bucket: String, val path: String) : StorageUrlTarget
    data class AlreadySigned(val url: String) : StorageUrlTarget
    data object Worker : StorageUrlTarget
    data object Rejected : StorageUrlTarget
}

internal object StorageUrlPolicy {
    const val MIN_EXPIRY_SECONDS = 60
    const val MAX_EXPIRY_SECONDS = 86_400

    private const val AUTHENTICATED_MARKER = "/storage/v1/object/authenticated/"
    private const val PUBLIC_MARKER = "/storage/v1/object/public/"
    private const val SIGNED_MARKER = "/storage/v1/object/sign/"
    private const val WORKER_MARKER = "/v1/objects/"

    fun isValidExpiry(seconds: Int): Boolean = seconds in MIN_EXPIRY_SECONDS..MAX_EXPIRY_SECONDS

    fun classify(url: String, storageBase: String, workerBase: String): StorageUrlTarget {
        if (workerBase.isNotBlank() && url.startsWith(workerBase.trimEnd('/') + WORKER_MARKER)) {
            return StorageUrlTarget.Worker
        }
        val parsed = runCatching { URI(url) }.getOrNull() ?: return StorageUrlTarget.Rejected
        val scheme = parsed.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") return StorageUrlTarget.Rejected
        val storageHost = runCatching { URI(storageBase).host }.getOrNull()
            ?: return StorageUrlTarget.Rejected
        if (!parsed.host.equals(storageHost, ignoreCase = true)) return StorageUrlTarget.Rejected

        val path = parsed.path.orEmpty()
        if (path.startsWith(SIGNED_MARKER)) return StorageUrlTarget.AlreadySigned(url)
        val objectPath = when {
            path.contains(AUTHENTICATED_MARKER) -> path.substringAfter(AUTHENTICATED_MARKER, "")
            path.contains(PUBLIC_MARKER) -> path.substringAfter(PUBLIC_MARKER, "")
            else -> return StorageUrlTarget.Rejected
        }
        val bucket = objectPath.substringBefore('/', "")
        val objectName = objectPath.substringAfter('/', "")
        if (bucket.isBlank() || objectName.isBlank()) return StorageUrlTarget.Rejected
        return StorageUrlTarget.StorageObject(bucket, objectName)
    }
}
