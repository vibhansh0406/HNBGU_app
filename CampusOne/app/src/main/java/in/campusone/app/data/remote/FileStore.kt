package `in`.campusone.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

interface FileStore {
    suspend fun upload(
        bucket: String,
        path: String,
        bytes: ByteArray,
        contentType: String,
        onProgress: suspend (Int) -> Unit
    ): Result<String>

    suspend fun download(url: String): Result<ByteArray>

    fun isWorkerUrl(url: String): Boolean

    suspend fun createSignedUrl(url: String, expiresInSeconds: Int = 3600): Result<String>
}

object StorageBuckets {
    const val STUDY_RESOURCES = "study-resources"
    const val HNBGU_OFFICIAL_DOCUMENTS = "hnbgu-official-documents"
    const val LOST_FOUND = "lost-found"
}

@Singleton
class SupabaseFileStore @Inject constructor(
    private val config: SupabaseConfig,
    private val sessionStore: SessionStore
) : FileStore {

    private val storageBase = config.url.trimEnd('/') + "/storage/v1"
    private val workerBase = config.storageApiUrl.trimEnd('/')

    private fun bearer(): String =
        sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() } ?: config.anonKey

    override suspend fun upload(
        bucket: String,
        path: String,
        bytes: ByteArray,
        contentType: String,
        onProgress: suspend (Int) -> Unit
    ): Result<String> {
        // Notice attachments use the same bucket but have no study_resources link.
        if (workerBase.isNotBlank() && bucket == StorageBuckets.STUDY_RESOURCES &&
            path.startsWith("resources/") && bytes.size <= 5 * 1024 * 1024 &&
            contentType in setOf("application/pdf", "image/jpeg")
        ) {
            return uploadThroughWorker(bucket, path, bytes, contentType, onProgress)
        }
        return uploadToLegacySupabaseStorage(bucket, path, bytes, contentType, onProgress)
    }

    private suspend fun uploadThroughWorker(
        bucket: String,
        path: String,
        bytes: ByteArray,
        contentType: String,
        onProgress: suspend (Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (bytes.isEmpty()) throw IllegalStateException("Nothing to upload: file is empty")
            val accessToken = sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Sign in before uploading")
            val boundary = "CampusOne" + UUID.randomUUID().toString().replace("-", "")
            val filename = path.substringAfterLast('/').ifBlank { "upload.bin" }
                .replace("\"", "_").replace("\r", "").replace("\n", "")
            val prefix = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Disposition: form-data; name=\"bucket\"\r\n\r\n")
                append(bucket).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Disposition: form-data; name=\"path\"\r\n\r\n")
                append(path).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Disposition: form-data; name=\"file\"; filename=\"")
                    .append(filename).append("\"\r\n")
                append("Content-Type: ").append(contentType).append("\r\n\r\n")
            }.toByteArray(Charsets.UTF_8)
            val suffix = "\r\n--".plus(boundary).plus("--\r\n").toByteArray(Charsets.UTF_8)
            val totalLength = prefix.size.toLong() + bytes.size.toLong() + suffix.size.toLong()

            val conn = URL("$workerBase/v1/objects").openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("Authorization", "Bearer $accessToken")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setFixedLengthStreamingMode(totalLength)

            try {
                conn.outputStream.use { out ->
                    out.write(prefix)
                    val chunk = 64 * 1024
                    var offset = 0
                    while (offset < bytes.size) {
                        val len = minOf(chunk, bytes.size - offset)
                        out.write(bytes, offset, len)
                        offset += len
                        onProgress((offset * 100L / bytes.size).toInt())
                    }
                    out.write(suffix)
                    out.flush()
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    throw IllegalStateException("Storage Worker upload failed ($code): ${body.take(200)}")
                }
                val id = JSONObject(body).getString("id")
                if (id.isBlank()) throw IllegalStateException("Storage Worker returned no object ID")
                "$workerBase/v1/objects/$id/download"
            } finally {
                conn.disconnect()
            }
        }
    }

    private suspend fun uploadToLegacySupabaseStorage(
        bucket: String,
        path: String,
        bytes: ByteArray,
        contentType: String,
        onProgress: suspend (Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (bytes.isEmpty()) throw IllegalStateException("Nothing to upload: file is empty")
            val conn = URL("$storageBase/object/$bucket/$path").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("apikey", config.anonKey)
            conn.setRequestProperty("Authorization", "Bearer ${bearer()}")
            conn.setRequestProperty("Content-Type", contentType)
            // Objects are content-addressed (resources/<sha256>.<ext>); never overwrite existing ones.
            conn.setRequestProperty("x-upsert", "false")
            conn.setFixedLengthStreamingMode(bytes.size)
            try {
                conn.outputStream.use { out ->
                    val chunk = 64 * 1024
                    var offset = 0
                    while (offset < bytes.size) {
                        val len = minOf(chunk, bytes.size - offset)
                        out.write(bytes, offset, len)
                        offset += len
                        onProgress((offset * 100L / bytes.size).toInt())
                    }
                    out.flush()
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
                // Same content hash already stored => identical bytes, treat as success.
                val alreadyExists = code == 409 ||
                    (code == 400 && (body.contains("Duplicate", ignoreCase = true) ||
                        body.contains("already exists", ignoreCase = true)))
                if (code !in 200..299 && !alreadyExists) {
                    throw IllegalStateException("Storage upload failed ($code): ${body.take(200)}")
                }
                "$storageBase/object/authenticated/$bucket/$path"
            } finally {
                conn.disconnect()
            }
        }
    }

    override suspend fun createSignedUrl(url: String, expiresInSeconds: Int): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(StorageUrlPolicy.isValidExpiry(expiresInSeconds)) {
                    "Signed URL expiry must be between 60 seconds and 24 hours"
                }
                when (val target = StorageUrlPolicy.classify(url, storageBase, workerBase)) {
                    StorageUrlTarget.Worker -> throw IllegalStateException(
                        "Storage Worker attachments can be previewed in-app but do not support external signed links"
                    )
                    is StorageUrlTarget.AlreadySigned -> target.url
                    is StorageUrlTarget.StorageObject -> {
                        require(target.bucket in setOf(StorageBuckets.STUDY_RESOURCES, StorageBuckets.HNBGU_OFFICIAL_DOCUMENTS, StorageBuckets.LOST_FOUND)) {
                            "Attachment does not point to an allowed CampusOne storage object"
                        }
                        val encodedPath = target.path.split('/').joinToString("/") { segment ->
                            val decoded = URLDecoder.decode(segment, "UTF-8")
                            URLEncoder.encode(decoded, "UTF-8").replace("+", "%20")
                        }
                        val conn = URL("$storageBase/object/sign/${target.bucket}/$encodedPath")
                            .openConnection() as HttpURLConnection
                        conn.requestMethod = "POST"
                        conn.doOutput = true
                        conn.connectTimeout = 15_000
                        conn.readTimeout = 30_000
                        conn.setRequestProperty("apikey", config.anonKey)
                        conn.setRequestProperty("Authorization", "Bearer ${bearer()}")
                        conn.setRequestProperty("Content-Type", "application/json")
                        conn.setRequestProperty("Accept", "application/json")
                        try {
                            val body = JSONObject().put("expiresIn", expiresInSeconds).toString()
                            conn.outputStream.use { out ->
                                out.write(body.toByteArray(Charsets.UTF_8))
                                out.flush()
                            }
                            val code = conn.responseCode
                            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                            if (code !in 200..299) {
                                throw IllegalStateException(
                                    "Could not create a private attachment link ($code): ${response.take(160)}"
                                )
                            }
                            val json = JSONObject(response)
                            val signed = json.optString("signedURL")
                                .ifBlank { json.optString("signedUrl") }
                            if (signed.isBlank()) {
                                throw IllegalStateException("Storage returned no signed attachment URL")
                            }
                            when {
                                signed.startsWith("https://") || signed.startsWith("http://") -> signed
                                signed.startsWith("/storage/v1/") -> config.url.trimEnd('/') + signed
                                signed.startsWith("/") -> storageBase + signed
                                else -> storageBase + "/" + signed
                            }
                        } finally {
                            conn.disconnect()
                        }
                    }
                    StorageUrlTarget.Rejected -> throw IllegalArgumentException("Unsupported attachment URL")
                }
            }
        }

    override fun isWorkerUrl(url: String): Boolean =
        workerBase.isNotBlank() && url.startsWith("$workerBase/v1/objects/")

    override suspend fun download(url: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val workerAttachment = isWorkerUrl(url)
            require(workerAttachment || url.startsWith("$storageBase/object/")) {
                "Untrusted storage origin"
            }
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 120_000
            if (workerAttachment) {
                val accessToken = sessionStore.session.value?.accessToken?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Sign in before downloading this file")
                conn.setRequestProperty("Authorization", "Bearer $accessToken")
            } else {
                conn.setRequestProperty("apikey", config.anonKey)
                conn.setRequestProperty("Authorization", "Bearer ${bearer()}")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val message = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException("File download failed ($code): ${message.take(160)}")
            }
            val result = conn.inputStream.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(64 * 1024)
                var read: Int
                while (input.read(chunk).also { read = it } != -1) {
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
            conn.disconnect()
            result
        }
    }
}
