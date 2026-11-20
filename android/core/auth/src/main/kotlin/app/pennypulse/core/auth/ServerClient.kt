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

    /** For a function that answers with text rather than one JSON object (the cloud answer stream). Same refresh-and-retry. */
    suspend fun postText(function: String, body: JsonObject = JsonObject(emptyMap())): ServerResult<String> {
        var token = auth.accessToken() ?: return ServerResult.Failed(signedOutOrOffline())
        var result = sendText(function, body, token)
        if (result is ServerResult.Failed && result.error.status == HTTP_UNAUTHORIZED) {
            token = auth.accessToken(forceRefresh = true) ?: return ServerResult.Failed(signedOutOrOffline())
            result = sendText(function, body, token)
        }
        return result
    }

    private suspend fun send(function: String, body: JsonObject, token: String): ServerResult<JsonObject> = try {
        http.post(config.url(function), body.toString(), token).toResult()
    } catch (_: IOException) {
        ServerResult.Failed(ServerError(ServerError.NETWORK, 0))
    }

    private suspend fun sendText(function: String, body: JsonObject, token: String): ServerResult<String> = try {
        http.post(config.url(function), body.toString(), token).toTextResult()
    } catch (_: IOException) {
        ServerResult.Failed(ServerError(ServerError.NETWORK, 0))
    }

    private fun signedOutOrOffline(): ServerError =
        if (auth.state.value is AuthState.SignedOut) ServerError(ServerError.SIGNED_OUT, HTTP_UNAUTHORIZED) else ServerError(ServerError.NETWORK, 0)

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
    }
}
