package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.result.PennyResult

/** `delete_transaction` (LLD 04 §5): soft delete; a transfer's two legs go together. Input: the transaction id. Confirms first. */
class DeleteTransactionAction(private val deleter: TransactionDeleter) : Action<String, Unit> {
    override val spec =
        ActionSpec(NAME, ActionKind.DESTRUCTIVE, FeatureKey.SCREENS_ALL, lockSafe = false, outputFields = emptyList())

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<Unit> = deleter.deleteTransaction(input)

    companion object {
        val NAME = ActionName("delete_transaction")
    }
}
