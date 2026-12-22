package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock

/** The app's version name, sent in the request context (question log, PP-D91). */
data class AppVersion(val name: String)

/**
 * The cloud adapter of the [Understander] port (LLD 21 §5.4, S7-C7) for one question: privacy floor → canary check on the exact
 * payload (nothing is sent if it finds anything) → `ai-converse` → the reply's tool calls parsed into an [Understanding]. What it did
 * goes to [CloudCall.sink] as it happens, for the trace. [purpose] is `route` (Ask Penny) or `log` (typed logging).
 */
class CloudUnderstander(
    private val converse: AiConverse,
    private val call: CloudCall,
    private val clock: Clock,
    private val appVersion: AppVersion,
    private val purpose: String = ROUTE,
) : Understander {
    override suspend fun understand(input: PreparedInput): PennyResult<Understanding> {
        val start = clock.millis()
        val built = RouteRequest.build(input, call, appVersion.name)
        val end = clock.millis()
        if (built.leaks.isNotEmpty()) {
            call.sink.blocked(built.leaks, start, end)
            call.sink.stopped(Stop.PrivacyBlocked)
            return PennyResult.Err(errorFor(Stop.PrivacyBlocked))
        }
        call.sink.shaped(built.payload, built.shaped.text, built.kept, start, end)
        return when (
            val r = converse.call(
                call.requestId,
                purpose,
                built.body,
                built.context,
                onRetry = call.sink::retried,
                keepId = input.pendingAsk != null || purpose == ROUTE,
            )
        ) {
            is ConverseResult.Answered -> {
                call.sink.replied(r.text)
                PennyResult.Ok(RouteReplyParser.parse(r.text, input, built.shaped.accountTokens))
            }
            is ConverseResult.Stopped -> {
                call.sink.stopped(r.stop)
                PennyResult.Err(errorFor(r.stop))
            }
        }
    }

    companion object {
        const val ROUTE = "route"
        const val LOG = "log"

        /** The port returns a [PennyError]; the exact reason goes to the sink, so the chat can say which one. */
        fun errorFor(stop: Stop): PennyError =
            when (stop) {
                Stop.NeedsSignIn -> PennyError.NotAllowed("sign_in")
                is Stop.Locked -> PennyError.NotAllowed("feature_locked")
                Stop.NeedsCloudNotice -> PennyError.NotAllowed("cloud_notice")
                Stop.DeviceNotVerified -> PennyError.NotAllowed("integrity")
                Stop.PrivacyBlocked -> PennyError.NotAllowed("privacy_blocked")
                Stop.AppLocked -> PennyError.Locked
                Stop.LocalUnavailable -> PennyError.Unavailable(retryable = true)
                is Stop.LimitReached -> PennyError.QuotaExhausted(stop.resetsOn)
                Stop.Offline, Stop.Busy, Stop.RateLimited -> PennyError.Unavailable(retryable = true)
                is Stop.Failed -> PennyError.Unexpected(stop.code)
            }
    }
}

/** One [CloudUnderstander] per question, so the request id and the token table never outlive it (LLD 09). */
class CloudUnderstanderFactory(
    private val converse: AiConverse,
    private val clock: Clock,
    private val appVersion: AppVersion,
    private val purpose: String = CloudUnderstander.ROUTE,
) : UnderstanderFactory {
    override fun forQuestion(call: CloudCall): Understander = CloudUnderstander(converse, call, clock, appVersion, purpose)

    /** For typed entries (Home's note box): the server's logging prompt, which only ever records. */
    fun forLogging(): UnderstanderFactory = CloudUnderstanderFactory(converse, clock, appVersion, CloudUnderstander.LOG)
}
