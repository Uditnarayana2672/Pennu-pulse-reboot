package app.pennypulse.core.auth

import java.io.IOException
import kotlinx.serialization.json.JsonObject

/**
 * Calls a server function as the signed-in user. A session that the server calls expired is refreshed once and the call
 * repeated; anything else is returned as it is. Never logs a body.
 */
class ServerClient(private val config: ServerConfig, private val http: ServerHttp, private val auth: AuthSession) {
    suspend fun post(function: String, body: JsonObject = JsonObject(emptyMap())): ServerResult<JsonObject> {
        var token = auth.accessToken() ?: return ServerResult.Failed(signedOutOrOffline())
        var result = send(function, body, token)
        if (result is ServerResult.Failed && result.error.status == HTTP_UNAUTHORIZED) {
            token = auth.accessToken(forceRefresh = true) ?: return ServerResult.Failed(signedOutOrOffline())
            result = send(function, body, token)
        }
        return result
    }

    /**
     * For the cloud answer stream (P13 part E): each line of a successful reply goes to [onLine] as it arrives. Same refresh-and-retry
     * as [post]; a 401 carries no lines, so the retry never repeats a line. A network failure mid-stream is [ServerError.NETWORK]
     * after the lines already delivered.
     */
    suspend fun postStream(function: String, body: JsonObject, onLine: suspend (String) -> Unit): ServerResult<Unit> {
        var token = auth.accessToken() ?: return ServerResult.Failed(signedOutOrOffline())
        var result = sendStream(function, body, token, onLine)
        if (result is ServerResult.Failed && result.error.status == HTTP_UNAUTHORIZED) {
            token = auth.accessToken(forceRefresh = true) ?: return ServerResult.Failed(signedOutOrOffline())
            result = sendStream(function, body, token, onLine)
        }
        return result
    }

    private suspend fun send(function: String, body: JsonObject, token: String): ServerResult<JsonObject> = try {
        http.post(config.url(function), body.toString(), token).toResult()
    } catch (_: IOException) {
        ServerResult.Failed(ServerError(ServerError.NETWORK, 0))
    }

    private suspend fun sendStream(function: String, body: JsonObject, token: String, onLine: suspend (String) -> Unit): ServerResult<Unit> = try {
        val reply = http.postStream(config.url(function), body.toString(), token, onLine)
        if (reply.status in ServerHttp.HTTP_OK_RANGE) {
            ServerResult.Ok(Unit)
        } else {
            when (val failed = reply.toResult()) {
                is ServerResult.Failed -> failed
                is ServerResult.Ok -> ServerResult.Failed(ServerError(ServerError.BAD_REPLY, reply.status))
            }
        }
    } catch (_: IOException) {
        ServerResult.Failed(ServerError(ServerError.NETWORK, 0))
    }

    private fun signedOutOrOffline(): ServerError =
        if (auth.state.value is AuthState.SignedOut) ServerError(ServerError.SIGNED_OUT, HTTP_UNAUTHORIZED) else ServerError(ServerError.NETWORK, 0)

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
    }
}
