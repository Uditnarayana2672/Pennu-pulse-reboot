package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.result.PennyResult

/**
 * `log_transaction` (LLD 04 §5): an expense, an income or, with mode TRANSFER, a transfer. Lock-safe, because quick-add works on the
 * lock screen. The draft's id makes it idempotent (C-30). Account names are CORE; everything else in the summary is PUBLIC.
 */
class LogTransactionAction(private val writer: TransactionWriter) : Action<TransactionDraft, SaveSummary> {
    override val spec =
        ActionSpec(
            name = NAME,
            kind = ActionKind.WRITE,
            featureKey = FeatureKey.SCREENS_ALL,
            lockSafe = true,
            outputFields =
            listOf(
                OutputField("mode", Sensitivity.PUBLIC),
                OutputField("amount", Sensitivity.PUBLIC),
                OutputField("category_name", Sensitivity.PUBLIC),
                OutputField("account_name", Sensitivity.CORE),
                OutputField("to_account_name", Sensitivity.CORE),
                OutputField("remaining", Sensitivity.PUBLIC),
                OutputField("streak", Sensitivity.PUBLIC),
                OutputField("duplicate", Sensitivity.PUBLIC),
            ),
        )

    override suspend fun run(
        input: TransactionDraft,
        ctx: ActionContext,
    ): PennyResult<SaveSummary> = writer.saveTransaction(input.copy(channel = ctx.channel))

    companion object {
        val NAME = ActionName("log_transaction")
    }
}

/** What `edit_transaction` takes: which transaction, and what it becomes. */
data class EditTransactionInput(val id: String, val edit: TxnEdit)

/** `edit_transaction` (LLD 04 §5): rewrites the row(s) of one transaction; a transfer's two legs change together (C-25). */
class EditTransactionAction(private val writer: TransactionWriter) : Action<EditTransactionInput, Unit> {
    override val spec =
        ActionSpec(NAME, ActionKind.WRITE, FeatureKey.SCREENS_ALL, lockSafe = false, outputFields = emptyList())

    override suspend fun run(
        input: EditTransactionInput,
        ctx: ActionContext,
    ): PennyResult<Unit> = writer.editTransaction(input.id, input.edit.copy(channel = ctx.channel))

    companion object {
        val NAME = ActionName("edit_transaction")
    }
}
