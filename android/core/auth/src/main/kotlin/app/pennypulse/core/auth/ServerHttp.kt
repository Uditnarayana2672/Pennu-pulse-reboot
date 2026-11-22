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

    /**
     * A POST whose successful reply is read line by line as it arrives (the cloud answer stream, P13 part E). Each line of a 2xx reply
     * goes to [onLine] and the returned body is empty; any other reply comes back whole, as from [post]. The default reads the whole
     * reply first, which is right for anything that does not stream.
     */
    suspend fun postStream(url: String, body: String, bearer: String?, onLine: suspend (String) -> Unit): HttpReply {
        val reply = post(url, body, bearer)
        if (reply.status !in HTTP_OK_RANGE) return reply
        reply.body.lines().forEach { onLine(it) }
        return HttpReply(reply.status, "")
    }

    companion object {
        val HTTP_OK_RANGE = 200..299
    }
}

class UrlConnectionServerHttp : ServerHttp {
    override suspend fun post(url: String, body: String, bearer: String?): HttpReply = withContext(Dispatchers.IO) {
        val connection = open(url, body, bearer)
        try {
            val status = connection.responseCode
            val stream = if (status < HttpURLConnection.HTTP_BAD_REQUEST) connection.inputStream else connection.errorStream
            HttpReply(status, readWhole(stream))
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun postStream(url: String, body: String, bearer: String?, onLine: suspend (String) -> Unit): HttpReply =
        withContext(Dispatchers.IO) {
            val connection = open(url, body, bearer, STREAM_READ_TIMEOUT_MS)
            try {
                val status = connection.responseCode
                if (status !in ServerHttp.HTTP_OK_RANGE) return@withContext HttpReply(status, readWhole(connection.errorStream ?: connection.inputStream))
                var read = 0L
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        read += line.length + 1
                        if (read > MAX_BYTES) throw IOException("server_too_large")
                        onLine(line)
                    }
                }
                HttpReply(status, "")
            } finally {
                connection.disconnect()
            }
        }

    private fun open(url: String, body: String, bearer: String?, readTimeoutMs: Int = TIMEOUT_MS): HttpsURLConnection {
        if (!url.startsWith("https://")) throw IOException("server_not_https")
        val connection = URL(url).openConnection() as HttpsURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = readTimeoutMs
        connection.instanceFollowRedirects = false
        connection.doOutput = true
        connection.setRequestProperty("content-type", "application/json; charset=utf-8")
        if (bearer != null) connection.setRequestProperty("authorization", "Bearer $bearer")
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        return connection
    }

    private fun readWhole(stream: java.io.InputStream?): String =
        stream?.use { it.readNBytes(MAX_BYTES + 1) }?.also { if (it.size > MAX_BYTES) throw IOException("server_too_large") }?.decodeToString().orEmpty()

    private companion object {
        const val TIMEOUT_MS = 20_000

        /**
         * The cloud answer stream sends nothing until the model has answered, and the server gives the model 20 s in all (its retry
         * included). The phone must wait longer than that, or a slow answer times out here a moment before the server delivers it.
         */
        const val STREAM_READ_TIMEOUT_MS = 30_000
        const val MAX_BYTES = 1024 * 1024
    }
}
