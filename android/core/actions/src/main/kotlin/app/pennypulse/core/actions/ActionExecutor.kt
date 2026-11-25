package app.pennypulse.core.actions

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.result.map
import java.util.concurrent.atomic.AtomicReference

/**
 * The one way in for every action call (LLD 04 §3). Unknown names are never guessed.
 * The caller passes the input type the named action expects; JSON decoding arrives with the harness.
 */
class ActionExecutor(private val catalog: ActionCatalog, private val policy: PolicyEngine, private val reviewSink: ReviewSink) {
    data class WriteState(val revision: Long = 0, val active: Int = 0)

    private val writes = AtomicReference(WriteState())
    val writeState: WriteState get() = writes.get()

    /** Include the outer transaction when actions are nested in a reviewed batch. */
    internal suspend fun <T> trackWrite(block: suspend () -> T): T {
        writes.updateAndGet { WriteState(it.revision + 1, it.active + 1) }
        return try {
            block()
        } finally {
            writes.updateAndGet { WriteState(it.revision + 1, it.active - 1) }
        }
    }

    suspend fun execute(
        name: ActionName,
        input: Any?,
        ctx: ActionContext,
    ): PennyResult<Any?> {
        val action = catalog.find(name) ?: return PennyResult.Err(PennyError.NotFound)
        return when (val decision = policy.decide(action.spec, ctx)) {
            is PolicyDecision.Deny ->
                PennyResult.Err(
                    if (decision.reason == DenyReason.LOCKED) PennyError.Locked else PennyError.NotAllowed(decision.reason.key),
                )
            PolicyDecision.Confirm -> PennyResult.Err(PennyError.NeedsConfirmation("confirm_${action.spec.name.value}"))
            PolicyDecision.ToReview -> reviewSink.propose(action.spec.name, input, ctx).map { Proposed }
            PolicyDecision.Run -> {
                @Suppress("UNCHECKED_CAST")
                val typed = action as Action<Any?, Any?>
                if (action.spec.kind == ActionKind.WRITE || action.spec.kind == ActionKind.DESTRUCTIVE) {
                    trackWrite { typed.run(input, ctx) }
                } else {
                    typed.run(input, ctx)
                }
            }
        }
    }

    /**
     * [execute] for a caller that knows the action's output type: a screen, with [ActionContext.MANUAL] or a confirmed dialog.
     * Those never go to review, so the value is the action's own output, never [Proposed].
     */
    suspend fun <O> run(
        name: ActionName,
        input: Any?,
        ctx: ActionContext = ActionContext.MANUAL,
    ): PennyResult<O> {
        @Suppress("UNCHECKED_CAST")
        return execute(name, input, ctx) as PennyResult<O>
    }
}
