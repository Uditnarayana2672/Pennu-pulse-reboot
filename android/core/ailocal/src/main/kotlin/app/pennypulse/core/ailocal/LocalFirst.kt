package app.pennypulse.core.ailocal

import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.LocalModelReady
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.models.ModelRouter
import app.pennypulse.core.ai.models.ModelTask
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File

enum class LocalRoute { LOCAL, NONE }

/** Supplies installation, self-test and residency information to the per-task model policy. */
class LocalPath(
    private val store: LocalModelStore,
    private val host: ModelHost,
    private val gate: FeatureGate,
    private val thresholds: LocalThresholds = LocalThresholds(),
    private val router: ModelRouter = ModelRouter(),
) : LocalModelReady {
    suspend fun chain(task: ModelTask): List<String> {
        val model = store.read().settled()
        val ready = model.state == InstallState.READY && model.usable && gate.canUse(FeatureKeys.SLM_LOGGING) == GateDecision.Allowed
        val admitted = cloudAllowed() || (task == ModelTask.ASK_REPLY && gate.canUse(FeatureKeys.CLOUD_ALLOWANCE) is GateDecision.LimitReached)
        return router.chain(task, ready, host.isLoaded, admitted).filterNot { it == "code" }
    }

    suspend fun route(): LocalRoute {
        val candidates = chain(ModelTask.UNDERSTAND)
        return if (candidates.firstOrNull() == "local.understand") LocalRoute.LOCAL else LocalRoute.NONE
    }

    override suspend fun ready(): Boolean = route() == LocalRoute.LOCAL

    /** Home's note box: on the phone or not at all, so a slow model, a hot phone or battery saver doesn't rule it out as in [chain]. */
    suspend fun readsNotes(): Boolean = store.read().settled().readsNotes && gate.canUse(FeatureKeys.SLM_LOGGING) == GateDecision.Allowed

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
            val task = if (input.pendingAsk != null) ModelTask.ASK_REPLY else ModelTask.UNDERSTAND
            var last: PennyResult<Understanding> = PennyResult.Err(PennyError.Unavailable(retryable = true))
            val chain = local.chain(task)
            for ((index, worker) in chain.withIndex()) {
                if (index > 0) AgentMetrics.record("fallback.understander")
                if (worker == "local.understand") AgentMetrics.record("model.${task.key}.local")
                val step = if (worker == "local.understand") call.localStep() else null
                last = if (worker == "local.understand") local.understand(input) else cloud.forQuestion(call).understand(input)
                when (last) {
                    is PennyResult.Err -> step?.fail("Could not understand")
                    is PennyResult.Ok -> {
                        val uncertain = last.value.segments.any { it.intent == Intent.UNCLEAR } ||
                            last.value.confidence.any { (key, value) -> key.startsWith("workflow[") && value.permille < 500 }
                        step?.finish(if (uncertain) "Low confidence" else last.value.modelId)
                        if (!uncertain || index == chain.lastIndex) break
                    }
                }
            }
            if (last is PennyResult.Err && "cloud.small" !in chain) call.sink.stopped(Stop.LocalUnavailable)
            last
        }
}
