package app.pennypulse.core.backup

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class RemoteSnapshot(val id: String, val name: String, val size: Long, val modifiedTime: String, val properties: Map<String, String>)

interface DriveTransport {
    suspend fun list(): List<RemoteSnapshot>
    suspend fun uploadTemp(bytes: ByteArray, properties: Map<String, String>): RemoteSnapshot
    suspend fun verify(remote: RemoteSnapshot, bytes: ByteArray): Boolean
    suspend fun rename(id: String, name: String)
    suspend fun delete(id: String)
    suspend fun download(id: String): ByteArray
}

/** No automatic mutation retries: ambiguous failures must not create duplicate backups.
 * The worker retries whole backups; the coordinator retains only final .ppb snapshots.
 * list() also includes temporary PennyPulse-temp- uploads for explicit cleanup.
 */
class GoogleDriveTransport(private val tokenProvider: suspend () -> String, private val openConnection: (URL) -> HttpURLConnection) : DriveTransport {
    @Inject constructor(auth: GoogleDriveAuthorization) : this(
        { auth.authorizeSilently() },
        { it.openConnection() as HttpURLConnection },
    )

    override suspend fun list(): List<RemoteSnapshot> {
        val snapshots = mutableListOf<RemoteSnapshot>()
        val seenPages = mutableSetOf<String>()
        var page: String? = null
        do {
            val url = "$API/files?spaces=appDataFolder&pageSize=100&fields=" +
                encode("nextPageToken,files($FIELDS)") +
                "&q=" + encode("trashed = false and name contains 'PennyPulse-'") +
                (page?.let { "&pageToken=${encode(it)}" } ?: "")
            val json = request("GET", url).json()
            val files = json.getJSONArray("files")
            for (index in 0 until files.length()) {
                val snapshot = files.getJSONObject(index).snapshot()
                if (snapshot.name.startsWith(FINAL_PREFIX)) snapshots += snapshot
            }
            page = json.optString("nextPageToken").takeIf { it.isNotEmpty() }
            if (page != null && !seenPages.add(page)) throw IOException("Repeated Drive page token")
        } while (page != null)
        return snapshots
    }

    override suspend fun uploadTemp(bytes: ByteArray, properties: Map<String, String>): RemoteSnapshot {
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES) { "Backup must be 1 byte to 64 MiB" }
        // No financial summaries, account names, balances, or row counts in plaintext metadata.
        require(properties.keys.all { it in METADATA_KEYS }) { "Unsupported backup metadata key" }
        require(properties.values.all { it.toByteArray(Charsets.UTF_8).size <= 100 }) {
            "Backup metadata value is too long"
        }
        val metadata = JSONObject().put("name", "PennyPulse-temp-${UUID.randomUUID()}")
            .put("parents", org.json.JSONArray().put("appDataFolder"))
            .put("mimeType", "application/octet-stream")
            .put("appProperties", JSONObject(properties))
        val session = request(
            "POST",
            "$UPLOAD/files?uploadType=resumable&fields=${encode(FIELDS)}",
            metadata.toString().toByteArray(Charsets.UTF_8),
            mapOf(
                "Content-Type" to "application/json; charset=UTF-8",
                "X-Upload-Content-Type" to "application/octet-stream",
                "X-Upload-Content-Length" to bytes.size.toString(),
            ),
        ).location ?: throw IOException("Drive did not return an upload session")
        // Never send bearer credentials to an arbitrary Location host or redirect.
        val sessionUrl = URL(session)
        require(
            sessionUrl.protocol == "https" &&
                sessionUrl.host == "www.googleapis.com" &&
                sessionUrl.port in listOf(-1, 443) &&
                sessionUrl.userInfo == null,
        ) {
            "Unexpected Drive upload session URL"
        }
        return request(
            "PUT",
            session,
            bytes,
            mapOf(
                "Content-Type" to "application/octet-stream",
                "Content-Range" to "bytes 0-${bytes.size - 1}/${bytes.size}",
            ),
        ).json().snapshot()
    }

    override suspend fun verify(remote: RemoteSnapshot, bytes: ByteArray): Boolean {
        require(bytes.size <= MAX_BYTES) { "Backup exceeds 64 MiB" }
        val metadata = request("GET", "$API/files/${fileId(remote.id)}?fields=${encode(FIELDS)}")
            .json().snapshot()
        if (metadata.size != bytes.size.toLong()) return false
        val downloaded = download(remote.id)
        return downloaded.size == bytes.size && MessageDigest.isEqual(sha256(bytes), sha256(downloaded))
    }

    override suspend fun rename(id: String, name: String) {
        require(name.startsWith(FINAL_PREFIX) && !name.startsWith("PennyPulse-temp-") && name.endsWith(".ppb")) {
            "Final backup name must start with PennyPulse-, end with .ppb, and not use the temp prefix"
        }
        request(
            "POST", // HttpURLConnection rejects PATCH on supported Android versions.
            "$API/files/${fileId(id)}",
            JSONObject().put("name", name).toString().toByteArray(Charsets.UTF_8),
            mapOf("Content-Type" to "application/json; charset=UTF-8", "X-HTTP-Method-Override" to "PATCH"),
        )
    }

    override suspend fun delete(id: String) {
        request("DELETE", "$API/files/${fileId(id)}")
    }

    override suspend fun download(id: String): ByteArray =
        request("GET", "$API/files/${fileId(id)}?alt=media", limit = MAX_BYTES).bytes

    private data class Response(val bytes: ByteArray, val location: String?) {
        fun json() = JSONObject(bytes.toString(Charsets.UTF_8))
    }

    // HTTP failure, declared size, and streamed size need separate guards; the latter
    // two enforce the same bound even when Content-Length is absent or inaccurate.
    @Suppress("ThrowsCount")
    private suspend fun request(
        method: String,
        url: String,
        body: ByteArray? = null,
        headers: Map<String, String> = emptyMap(),
        limit: Int = 1024 * 1024,
    ): Response {
        val token = tokenProvider() // Re-authorize for every HTTP request, including session PUT.
        return withContext(Dispatchers.IO) {
            val connection = openConnection(URL(url))
            try {
                connection.requestMethod = method
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 30_000
                connection.readTimeout = 60_000
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Accept-Encoding", "identity")
                headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                if (body != null) {
                    connection.doOutput = true
                    connection.setFixedLengthStreamingMode(body.size)
                    connection.outputStream.use { output ->
                        var offset = 0
                        while (offset < body.size) {
                            currentCoroutineContext().ensureActive()
                            val count = minOf(8192, body.size - offset)
                            output.write(body, offset, count)
                            offset += count
                        }
                    }
                }
                val status = connection.responseCode
                if (status !in 200..299) {
                    // Do not expose Google's raw body, which may contain user data.
                    val reasons = if (status == 403) rateLimitReasons(connection) else emptySet()
                    throw DriveHttpException(status, connection.getHeaderField("Retry-After"), reasons)
                }
                if (connection.contentLengthLong > limit) throw DriveResponseTooLargeException()
                val output = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size().toLong() + count > limit) throw DriveResponseTooLargeException()
                        output.write(buffer, 0, count)
                    }
                }
                Response(output.toByteArray(), connection.getHeaderField("Location"))
            } finally {
                connection.disconnect()
            }
        }
    }

    // Only retain recognized machine-readable reasons, never Google's raw message/body.
    private fun rateLimitReasons(connection: HttpURLConnection): Set<String> = try {
        val bytes = connection.errorStream?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(1024)
            while (output.size() < 16 * 1024) {
                val count = input.read(buffer, 0, minOf(buffer.size, 16 * 1024 - output.size()))
                if (count < 0) break
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val errors = bytes?.let { JSONObject(it.toString(Charsets.UTF_8)) }
            ?.optJSONObject("error")?.optJSONArray("errors")
        buildSet {
            if (errors != null) {
                for (index in 0 until errors.length()) {
                    val reason = errors.optJSONObject(index)?.optString("reason")
                    if (reason == "rateLimitExceeded" || reason == "userRateLimitExceeded") add(reason)
                }
            }
        }
    } catch (_: Exception) {
        emptySet()
    }

    private fun JSONObject.snapshot(): RemoteSnapshot {
        val properties = optJSONObject("appProperties")
        val values = mutableMapOf<String, String>()
        properties?.keys()?.forEach { key -> values[key] = properties.getString(key) }
        return RemoteSnapshot(
            getString("id"),
            getString("name"),
            getString("size").toLong(),
            getString("modifiedTime"),
            values,
        )
    }

    companion object {
        const val FINAL_PREFIX = "PennyPulse-"
        const val MAX_BYTES = 64 * 1024 * 1024
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        private const val FIELDS = "id,name,size,modifiedTime,appProperties"
        private val METADATA_KEYS = setOf("version", "date", "created", "device", "schema")
        private fun fileId(id: String): String {
            require(id.matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid Drive file ID" }
            return id
        }
        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
    }
}

class DriveResponseTooLargeException : IOException("Drive response exceeds size limit")

class DriveHttpException(val statusCode: Int, val retryAfter: String?, private val reasons: Set<String> = emptySet()) :
    IOException("Google Drive request failed (HTTP $statusCode)") {
    val retryable: Boolean get() = statusCode == 429 ||
        statusCode in 500..599 ||
        (statusCode == 403 && reasons.any { it == "rateLimitExceeded" || it == "userRateLimitExceeded" })
}
