package app.pennypulse.core.actions

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult

/** Port: where writes from voice, chat, SMS and the agent wait for the user (LLD 07, step 5). */
fun interface ReviewSink {
    suspend fun propose(
        name: ActionName,
        input: Any?,
        ctx: ActionContext,
    ): PennyResult<Unit>
}

/** Until the review list exists (step 5) nothing can be proposed. */
object NoReviewSink : ReviewSink {
    override suspend fun propose(
        name: ActionName,
        input: Any?,
        ctx: ActionContext,
    ): PennyResult<Unit> = PennyResult.Err(PennyError.Unavailable(retryable = false))
}

/** What the executor returns when a write went to review: nothing is saved yet. */
data object Proposed
