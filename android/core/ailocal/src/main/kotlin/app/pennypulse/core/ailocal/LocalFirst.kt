package app.pennypulse.core.ailocal

import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.LocalModelReady
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyResult
import java.io.File

/** Which way a message goes: on the phone, to the cloud first (a MARGINAL model while the plan has cloud), or no local model at all. */
enum class LocalRoute { LOCAL, CLOUD_FIRST, NONE }

/**
 * The local model as the harness sees it (S7-C13): usable only when one is installed and READY or MARGINAL and the plan allows
 * `slm_logging` (only canUse decides, S7-C14). A MARGINAL model is kept but the cloud is preferred when the plan has it (LLD 15 §1).
 */
class LocalPath(
    private val store: LocalModelStore,
    private val host: ModelHost,
    private val gate: FeatureGate,
    private val thresholds: LocalThresholds = LocalThresholds(),
) : LocalModelReady {
    suspend fun route(): LocalRoute {
        val model = store.read().settled()
        if (!model.usable || gate.canUse(FeatureKeys.SLM_LOGGING) != GateDecision.Allowed) return LocalRoute.NONE
        return if (model.state == InstallState.MARGINAL && cloudAllowed()) LocalRoute.CLOUD_FIRST else LocalRoute.LOCAL
    }

    override suspend fun ready(): Boolean = route() == LocalRoute.LOCAL

    suspend fun understand(input: PreparedInput): PennyResult<Understanding> =
        host.use(store.read().settled().path?.let(::File)) { LocalUnderstander(it, thresholds).understand(input) }

    fun cloudAllowed(): Boolean = gate.canUse(FeatureKeys.CLOUD_ALLOWANCE) == GateDecision.Allowed
}

/**
 * The understanders behind the harness (I6, R10): the local model first when [LocalPath] says so. When it can't answer (not loaded,
 * over 2 s, crashed) or leaves a part UNCLEAR (its pass B covers logs and questions only), the message goes to the cloud if the
 * plan's gate allows cloud questions; if not, nothing is sent and the chat says "Couldn't read that. Try again, or use the + page."
 * Which plan gets the cloud is config (canUse), never code.
 */
class LocalFirstUnderstanders(private val local: LocalPath, private val cloud: UnderstanderFactory) : UnderstanderFactory {
    override fun forQuestion(call: CloudCall): Understander =
        Understander { input ->
            if (local.route() != LocalRoute.LOCAL) return@Understander cloud.forQuestion(call).understand(input)
            when (val r = local.understand(input)) {
                is PennyResult.Ok ->
                    if (r.value.segments.any { it.intent == Intent.UNCLEAR } && local.cloudAllowed()) {
                        cloud.forQuestion(call).understand(input)
                    } else {
                        r
                    }
                is PennyResult.Err ->
                    if (local.cloudAllowed()) {
                        cloud.forQuestion(call).understand(input)
                    } else {
                        call.sink.stopped(Stop.LocalUnavailable)
                        r
                    }
            }
        }
}
