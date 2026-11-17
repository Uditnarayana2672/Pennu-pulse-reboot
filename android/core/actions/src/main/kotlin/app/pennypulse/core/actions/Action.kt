package app.pennypulse.core.actions

import app.pennypulse.domain.result.PennyResult

/** One use case behind one name (LLD 04 §1). An action delegates to a use case and holds no business rules. */
interface Action<I, O> {
    val spec: ActionSpec

    suspend fun run(
        input: I,
        ctx: ActionContext,
    ): PennyResult<O>
}
