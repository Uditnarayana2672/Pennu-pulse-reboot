package app.pennypulse.core.auth

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HttpReply(val status: Int, val body: String)

/** The one way the app talks to the thin server: a JSON POST. Throws [IOException] when the network fails. */
interface ServerHttp {
    suspend fun post(url: String, body: String, bearer: String?): HttpReply
}

class UrlConnectionServerHttp : ServerHttp {
    override suspend fun post(url: String, body: String, bearer: String?): HttpReply = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) throw IOException("server_not_https")
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("content-type", "application/json; charset=utf-8")
            if (bearer != null) connection.setRequestProperty("authorization", "Bearer $bearer")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status < HttpURLConnection.HTTP_BAD_REQUEST) connection.inputStream else connection.errorStream
            HttpReply(
                status,
                stream?.use { it.readNBytes(MAX_BYTES + 1) }?.also {
                    if (it.size >
                        MAX_BYTES
                    ) {
                        throw IOException("server_too_large")
                    }
                }?.decodeToString().orEmpty(),
            )
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000
        const val MAX_BYTES = 1024 * 1024
    }
}
