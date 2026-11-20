package app.pennypulse.core.aicloud

import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.IntegrityBinding
import app.pennypulse.core.auth.IntegrityResult
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.auth.ServerError
import app.pennypulse.core.auth.ServerResult
import app.pennypulse.core.entitlements.USAGE_ZONE
import app.pennypulse.core.entitlements.UsageTracker
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class DefaultCloudAsker(
    private val auth: AuthSession,
    private val client: ServerClient,
    private val integrity: IntegrityTokenSource,
    private val usage: UsageTracker,
    private val clock: Clock,
    private val newRequestId: () -> String,
) : CloudAsker {
    override suspend fun ask(): AskOutcome {
        if (auth.state.value !is AuthState.SignedIn) return AskOutcome.NeedsSignIn
        // One question = one request id: if Android cuts the connection the phone asks again with the SAME id, and the server
        // counts it once (PP-D48).
        val requestId = newRequestId()
        var last: AskOutcome = AskOutcome.Offline
        repeat(ATTEMPTS) {
            last = attempt(requestId)
            if (last != AskOutcome.Offline) return last
        }
        return last
    }

    private suspend fun attempt(requestId: String): AskOutcome {
        val token = when (val t = integrity.token(IntegrityBinding.of("$requestId:$PURPOSE"))) {
            is IntegrityResult.Ok -> t.token
            is IntegrityResult.Unavailable -> return AskOutcome.DeviceNotVerified
        }
        val body = buildJsonObject {
            put("requestId", requestId)
            put("purpose", PURPOSE)
            put("integrityToken", token)
            put("qlog", false) // the question log is off until its Settings opt-out and the privacy layer exist
            put("body", buildJsonObject { put("question", CloudAsker.STUB_QUESTION) })
        }
        return when (val r = client.postText("ai-converse", body)) {
            is ServerResult.Ok -> parseStream(r.value)
            is ServerResult.Failed -> failure(r.error)
        }
    }

    private fun failure(e: ServerError): AskOutcome = when (e.code) {
        ServerError.NETWORK -> AskOutcome.Offline
        ServerError.SIGNED_OUT -> AskOutcome.NeedsSignIn
        "QuotaExhausted" -> {
            val limit = e.detailInt("limit") ?: 0
            val resetsOn = date(e.detail("resetsOn")) ?: LocalDate.now(clock.withZone(USAGE_ZONE)).withDayOfMonth(1).plusMonths(1)
            val used = e.detailInt("used") ?: limit
            usage.exhausted(used, limit, resetsOn)
            AskOutcome.QuotaExhausted(used, limit, resetsOn)
        }
        "FeatureLocked" -> AskOutcome.Locked
        "RateLimited" -> AskOutcome.RateLimited
        "ServiceBusy" -> AskOutcome.Busy
        "IntegrityFailed" -> AskOutcome.DeviceNotVerified
        else -> AskOutcome.Failed(e.code)
    }

    /** `event: delta` lines build the text; `event: done` carries the allowance; `event: error` means nothing was counted. */
    private fun parseStream(body: String): AskOutcome {
        val text = StringBuilder()
        var done: JsonObject? = null
        for (block in body.split("\n\n")) {
            val event = block.lineSequence().firstOrNull { it.startsWith("event:") }?.removePrefix("event:")?.trim() ?: continue
            val data = block.lineSequence().firstOrNull { it.startsWith("data:") }?.removePrefix("data:")?.trim().orEmpty()
            val json = try {
                Json.parseToJsonElement(data).jsonObject
            } catch (_: IllegalArgumentException) {
                return AskOutcome.Failed("bad_stream")
            }
            when (event) {
                "delta" -> text.append((json["text"] as? JsonPrimitive)?.contentOrNull.orEmpty())
                "done" -> done = json
                "error" -> return AskOutcome.Failed((json["code"] as? JsonPrimitive)?.contentOrNull ?: "error")
            }
        }
        val d = done ?: return AskOutcome.Failed("no_done") // a cut stream is not an answer and is not counted
        val limit = (d["limit"] as? JsonPrimitive)?.intOrNull
        val usesLeft = (d["usesLeft"] as? JsonPrimitive)?.intOrNull
        val resetsOn = date((d["resetsOn"] as? JsonPrimitive)?.contentOrNull)
        val counted = (d["counted"] as? JsonPrimitive)?.booleanOrNull ?: false
        if (resetsOn != null) usage.answered(limit, usesLeft, resetsOn)
        return AskOutcome.Answered(text.toString(), usesLeft, limit, resetsOn, counted)
    }

    private fun date(text: String?): LocalDate? = try {
        text?.let(LocalDate::parse)
    } catch (_: DateTimeParseException) {
        null
    }

    private companion object {
        const val PURPOSE = "open_loop"
        const val ATTEMPTS = 2
    }
}
