package app.pennypulse.core.ai.harness

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.SearchQuery
import app.pennypulse.core.actions.records.SearchTransactionsAction
import app.pennypulse.core.actions.records.TransactionHit
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.EntryValues

/** [EntryDesk] over the action layer: reads through `search_transactions` and the logger's lookup; deletes only with the dialog as confirmation. */
class ActionEntryDesk(
    private val executor: ActionExecutor,
    private val lookup: TransactionLookup,
    /** Takes a just-saved batch back (the review service's undo). */
    private val undoer: suspend (String) -> PennyResult<Unit>,
) : EntryDesk {
    override suspend fun load(id: String): EntryValues? =
        lookup.prefill(id)?.takeIf { it.mode != AddMode.TRANSFER }?.let { EntryValues(it.amount, it.categoryId, it.accountId, it.date, it.note) }

    override suspend fun search(text: String): List<String> =
        when (val r = executor.execute(SearchTransactionsAction.NAME, SearchQuery(text), ActionContext(Channel.CHAT, locked = false))) {
            is PennyResult.Ok -> (r.value as? List<*>).orEmpty().filterIsInstance<TransactionHit>().filter { it.direction != "transfer" }.map { it.id }
            is PennyResult.Err -> emptyList()
        }

    override suspend fun delete(id: String): PennyResult<Unit> =
        when (val r = executor.execute(DeleteTransactionAction.NAME, id, ActionContext(Channel.CHAT, locked = false, confirmedBy = Confirmation.Dialog))) {
            is PennyResult.Ok -> PennyResult.Ok(Unit)
            is PennyResult.Err -> r
        }

    override suspend fun undoBatch(batchId: String): PennyResult<Unit> = undoer(batchId)
}
