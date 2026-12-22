package app.pennypulse.core.config

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Clock
import javax.net.ssl.HttpsURLConnection

/** `InputStream.readNBytes(Int)` needs API 33 (minSdk is 26): read at most [limit] bytes, stopping at the end of the stream. */
internal fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(READ_BUFFER)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

private const val READ_BUFFER = 8192

sealed interface HttpResult {
    data object NotModified : HttpResult

    data class Ok(val body: String, val etag: String?) : HttpResult

    /** [code] is redacted and safe to log, e.g. "config_http_500" or "config_network". */
    data class Failed(val code: String) : HttpResult
}

fun interface ConfigHttp {
    fun fetch(url: String, etag: String?): HttpResult
}

/** GET with If-None-Match over HTTPS only. Any error becomes a [HttpResult.Failed] code; nothing is thrown. */
class HttpsConfigHttp : ConfigHttp {
    @Suppress("TooGenericExceptionCaught")
    override fun fetch(url: String, etag: String?): HttpResult {
        if (!url.startsWith("https://")) return HttpResult.Failed("config_not_https")
        var connection: HttpsURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpsURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            if (etag != null) connection.setRequestProperty("If-None-Match", etag)
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> HttpResult.NotModified
                HttpURLConnection.HTTP_OK -> {
                    val body = connection.inputStream.use { it.readAtMost(MAX_BYTES + 1) }
                    if (body.size >
                        MAX_BYTES
                    ) {
                        HttpResult.Failed("config_too_large")
                    } else {
                        HttpResult.Ok(body.decodeToString(), connection.getHeaderField("ETag"))
                    }
                }
                else -> HttpResult.Failed("config_http_$code")
            }
        } catch (_: Exception) {
            HttpResult.Failed("config_network")
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val MAX_BYTES = 256 * 1024
    }
}

enum class RefreshOutcome { UPDATED, NOT_MODIFIED, REJECTED, FAILED }

/** One refresh: fetch, hand to the repository, keep the ETag only for a file that was applied. */
class ConfigRefresher(
    private val repository: ConfigRepository,
    private val state: ConfigState,
    private val http: ConfigHttp,
    private val url: String,
    private val clock: Clock,
    private val log: ConfigLog,
) {
    suspend fun refresh(): RefreshOutcome {
        val result = http.fetch(url, state.etag())
        if (result !is HttpResult.Failed) state.checked(clock.millis())
        return when (result) {
            HttpResult.NotModified -> RefreshOutcome.NOT_MODIFIED
            is HttpResult.Failed -> {
                log.log("config fetch failed code=${result.code}")
                RefreshOutcome.FAILED
            }
            is HttpResult.Ok -> when (val accepted = repository.accept(result.body)) {
                is Accepted.Applied -> {
                    state.accepted(accepted.version, result.etag)
                    RefreshOutcome.UPDATED
                }
                is Accepted.Rejected -> RefreshOutcome.REJECTED
            }
        }
    }

    companion object {
        const val REFRESH_HOURS = 6L

        /** Opening the app checks again once this long has passed, so a newly published config arrives the same day. */
        const val ON_OPEN_MINUTES = 60L

        /** True when no check has happened yet or the last one is older than six hours. */
        fun isStale(lastCheckedAt: Long?, nowMillis: Long): Boolean =
            lastCheckedAt == null || nowMillis - lastCheckedAt >= REFRESH_HOURS * 60 * 60 * 1000

        /** True when the app has just opened and the last check is older than [ON_OPEN_MINUTES]. */
        fun isStaleOnOpen(lastCheckedAt: Long?, nowMillis: Long): Boolean =
            lastCheckedAt == null || nowMillis - lastCheckedAt >= ON_OPEN_MINUTES * 60 * 1000
    }
}
