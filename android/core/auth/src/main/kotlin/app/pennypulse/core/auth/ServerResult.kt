package app.pennypulse.core.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What the server said went wrong: its stable [code] (docs: error envelope), or `network` / `signed_out` made here. */
data class ServerError(val code: String, val status: Int, val details: JsonObject = JsonObject(emptyMap())) {
    fun detail(name: String): String? = (details[name] as? JsonPrimitive)?.contentOrNull

    fun detailInt(name: String): Int? = (details[name] as? JsonPrimitive)?.intOrNull

    companion object {
        const val NETWORK = "network"
        const val SIGNED_OUT = "signed_out"
        const val BAD_REPLY = "bad_reply"
    }
}

sealed interface ServerResult<out T> {
    data class Ok<T>(val value: T) : ServerResult<T>

    data class Failed(val error: ServerError) : ServerResult<Nothing>
}

internal val ServerJson = Json { ignoreUnknownKeys = true }

/** Turns a reply into the JSON object on success, or the server's `{ "error": { "code", ... } }` envelope on failure. */
internal fun HttpReply.toResult(): ServerResult<JsonObject> {
    val json = try {
        ServerJson.parseToJsonElement(body).jsonObject
    } catch (_: IllegalArgumentException) {
        return ServerResult.Failed(ServerError(ServerError.BAD_REPLY, status))
    }
    if (status in 200..299) return ServerResult.Ok(json)
    val error = json["error"] as? JsonObject
    val code = error?.get("code")?.jsonPrimitive?.contentOrNull ?: ServerError.BAD_REPLY
    return ServerResult.Failed(ServerError(code, status, JsonObject(error?.filterKeys { it != "code" && it != "message" }.orEmpty())))
}
