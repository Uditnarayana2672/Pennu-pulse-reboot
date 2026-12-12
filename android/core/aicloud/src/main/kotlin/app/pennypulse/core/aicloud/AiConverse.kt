package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.context.TurnCodec
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.models.ModelRouter
import app.pennypulse.core.ai.models.ModelTask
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
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** The allowance the server reported with a finished answer. [usesLeft] and [limit] are null on an unlimited plan. */
data class Allowance(val counted: Boolean, val limit: Int?, val usesLeft: Int?, val resetsOn: LocalDate?)

sealed interface ConverseResult {
    /** [requestId] is the id the answer was given under: a new one only after the server said the first was already used (409). */
    data class Answered(val text: String, val allowance: Allowance, val requestId: String) : ConverseResult

    data class Stopped(val stop: Stop) : ConverseResult
}

/**
 * One call of the `ai-converse` function (LLD 14 §4, docs/server.md): `route`, `log` or `workflow_explain`, with the shaped body the
 * privacy floor produced. One request id per question (PP-D48): a cut connection is tried once more with the SAME id, so the server
 * counts it once; a 409 (that id was already closed) starts the question again under one new id. `qlog` follows the person's
 * question-log switch (PP-D60, default on; the first-use notice and Settings, P13 part H).
 */

/** The purposes of Penny's background calls: summarising a long chat, and learning from an ended one. */
const val SUMMARISE_PURPOSE = "summarise"
const val REFLECT_PURPOSE = "reflect"

private val BACKGROUND_PURPOSES = setOf(SUMMARISE_PURPOSE, REFLECT_PURPOSE)

class AiConverse(
    private val auth: AuthSession,
    private val client: ServerClient,
    private val integrity: IntegrityTokenSource,
    private val usage: UsageTracker,
    private val clock: Clock,
    private val newRequestId: () -> String,
    private val consent: CloudConsent? = null,
    private val router: ModelRouter = ModelRouter(),
    private val gate: FeatureGate? = null,
) {
    // Server remains authoritative after process death. Only a previously counted call may use the last allowance again.
    private val counted = java.util.Collections.synchronizedMap(object : LinkedHashMap<Pair<String, String>, Boolean>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, String>, Boolean>?) = size > 64
    })

    fun alreadyCounted(id: String): Boolean {
        val sid = (auth.state.value as? AuthState.SignedIn)?.sid ?: return false
        return counted[sid to id] == true
    }

    private sealed interface Attempt {
        data class Done(val result: ConverseResult) : Attempt

        data object Network : Attempt

        data object Reused : Attempt
    }

    /**
     * [onDelta] sees text as it streams (explanations, part F); a retried attempt streams again from the start. [onRetry] is told
     * before the one retry of a cut connection, so the trace can show the failed attempt and the retry (same request id).
     */
    suspend fun call(
        requestId: String,
        purpose: String,
        body: JsonObject,
        context: JsonObject,
        onDelta: suspend (String) -> Unit = {},
        keepId: Boolean = false,
        onRetry: suspend (String) -> Unit = {},
    ): ConverseResult {
        val sid = (auth.state.value as? AuthState.SignedIn)?.sid ?: return ConverseResult.Stopped(Stop.NeedsSignIn)
        val task = when (purpose) {
            TurnCodec.PURPOSE, "open_loop" -> ModelTask.LOOP
            "workflow_explain" -> ModelTask.EXPLAIN
            "compose" -> ModelTask.COMPOSE
            "afford_ask" -> ModelTask.AFFORD_ASK
            in BACKGROUND_PURPOSES -> ModelTask.BACKGROUND
            else -> if (body["pending_ask"] is JsonObject) ModelTask.ASK_REPLY else ModelTask.UNDERSTAND
        }
        unavailable(task, sid, requestId)?.let { return ConverseResult.Stopped(it) }
        // Gate 6 also here: a message the local model handed on to the cloud (part I) did not pass the harness's cloud gates.
        if (consent != null && !consent.noticeSeen.first()) return ConverseResult.Stopped(Stop.NeedsCloudNotice)
        var id = requestId
        var networkTries = 0
        var renewed = false
        while (true) {
            when (val a = attempt(id, purpose, body, context, task, onDelta)) {
                is Attempt.Done -> {
                    val result = a.result
                    if (result is ConverseResult.Answered && result.allowance.counted) counted[sid to id] = true
                    if (result == ConverseResult.Stopped(Stop.Busy)) router.busy()
                    return result
                }
                Attempt.Network -> if (++networkTries >= ATTEMPTS) return ConverseResult.Stopped(Stop.Offline) else onRetry(NO_ANSWER)
                Attempt.Reused -> {
                    if (renewed || keepId || task != ModelTask.UNDERSTAND) return ConverseResult.Stopped(Stop.Failed(REUSED))
                    renewed = true
                    id = newRequestId()
                }
            }
        }
    }

    private fun unavailable(task: ModelTask, sid: String, requestId: String): Stop? = when (val access = gate?.canUse(FeatureKeys.CLOUD_ALLOWANCE)) {
        null, GateDecision.Allowed -> null
        is GateDecision.LimitReached -> if (counted[sid to requestId] == true || task in UNCOUNTED_AT_THE_LIMIT) {
            null
        } else {
            Stop.LimitReached(access.used, access.limit, access.resetsOn)
        }
        else -> Stop.Locked()
    } ?: if ("cloud.small" !in router.chain(task, false, false, true)) Stop.Offline else null

    private suspend fun attempt(
        requestId: String,
        purpose: String,
        body: JsonObject,
        context: JsonObject,
        task: ModelTask,
        onDelta: suspend (String) -> Unit,
    ): Attempt {
        val token = when (val t = integrity.token(IntegrityBinding.of("$requestId:$purpose"))) {
            is IntegrityResult.Ok -> t.token
            is IntegrityResult.Unavailable -> return Attempt.Done(ConverseResult.Stopped(Stop.DeviceNotVerified))
        }
        // A chat's transcript and summary never reach the question log (S10b-C9), whatever the switch says.
        val qlog = purpose !in BACKGROUND_PURPOSES && (consent?.questionLog?.first() ?: false)
        val request = buildJsonObject {
            put("requestId", requestId)
            put("purpose", purpose)
            put("integrityToken", token)
            put("qlog", qlog)
            put("body", body)
            put("context", context)
        }
        val reader = SseReader()
        val text = StringBuilder()
        var done: JsonObject? = null
        var error: String? = null
        suspend fun take(e: SseEvent?) {
            e ?: return
            val json = try {
                Json.parseToJsonElement(e.data).jsonObject
            } catch (_: IllegalArgumentException) {
                error = error ?: BAD_STREAM
                return
            }
            when (e.event) {
                "turn" -> if (purpose == TurnCodec.PURPOSE) (json["text"] as? JsonPrimitive)?.contentOrNull?.let(text::append)
                "delta" -> (json["text"] as? JsonPrimitive)?.contentOrNull?.let {
                    if (purpose != TurnCodec.PURPOSE) text.append(it)
                    onDelta(it)
                }
                "done" -> done = json
                "error" -> error = error ?: (json["code"] as? JsonPrimitive)?.contentOrNull ?: "error"
            }
        }
        AgentMetrics.record("model.${task.key}.cloud_small")
        return when (val r = client.postStream(FUNCTION, request) { take(reader.feed(it)) }) {
            is ServerResult.Failed -> failure(r.error)
            is ServerResult.Ok -> {
                take(reader.finish())
                if (done != null && AgentMetrics.sink != null) {
                    AgentMetrics.cloudAnswered(requestId, body.toString().length + context.toString().length, text.length)
                }
                val d = done
                val err = error
                when {
                    err != null -> Attempt.Done(ConverseResult.Stopped(Stop.Failed(err)))
                    d == null -> Attempt.Done(ConverseResult.Stopped(Stop.Failed(NO_DONE))) // a cut stream is no answer and is not counted
                    else -> Attempt.Done(ConverseResult.Answered(text.toString(), allowance(d), requestId))
                }
            }
        }
    }

    private fun allowance(d: JsonObject): Allowance {
        val a = Allowance(
            counted = (d["counted"] as? JsonPrimitive)?.booleanOrNull ?: false,
            limit = (d["limit"] as? JsonPrimitive)?.intOrNull,
            usesLeft = (d["usesLeft"] as? JsonPrimitive)?.intOrNull,
            resetsOn = date((d["resetsOn"] as? JsonPrimitive)?.contentOrNull),
        )
        a.resetsOn?.let { usage.answered(a.limit, a.usesLeft, it) }
        return a
    }

    private fun failure(e: ServerError): Attempt =
        when (e.code) {
            ServerError.NETWORK -> Attempt.Network
            "RequestIdReused" -> Attempt.Reused
            else -> Attempt.Done(ConverseResult.Stopped(stopFor(e)))
        }

    private fun stopFor(e: ServerError): Stop =
        when (e.code) {
            ServerError.SIGNED_OUT -> Stop.NeedsSignIn
            "QuotaExhausted" -> {
                val limit = e.detailInt("limit") ?: 0
                val resetsOn = date(e.detail("resetsOn")) ?: LocalDate.now(clock.withZone(USAGE_ZONE)).withDayOfMonth(1).plusMonths(1)
                val used = e.detailInt("used") ?: limit
                usage.exhausted(used, limit, resetsOn)
                Stop.LimitReached(used, limit, resetsOn)
            }
            "FeatureLocked" -> Stop.Locked()
            "RateLimited" -> Stop.RateLimited
            "ServiceBusy" -> Stop.Busy
            "IntegrityFailed" -> Stop.DeviceNotVerified
            else -> Stop.Failed(e.code)
        }

    private fun date(text: String?): LocalDate? =
        try {
            text?.let(LocalDate::parse)
        } catch (_: DateTimeParseException) {
            null
        }

    companion object {
        private val UNCOUNTED_AT_THE_LIMIT = setOf(ModelTask.ASK_REPLY, ModelTask.LOOP, ModelTask.BACKGROUND)
        const val FUNCTION = "ai-converse"
        const val ATTEMPTS = 2
        const val BAD_STREAM = "bad_stream"
        const val NO_DONE = "no_done"
        const val REUSED = "request_id_reused"

        /** A cut connection: the trace's failed attempt before the retry. */
        const val NO_ANSWER = "no_answer"
    }
}
