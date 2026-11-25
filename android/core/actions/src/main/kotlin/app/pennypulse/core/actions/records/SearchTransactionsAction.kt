package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** Find transactions whose note, category or account contains [text] (any case). [periodId] null means the current period. */
data class SearchQuery(val text: String, val periodId: String? = null)

/** One match. [direction] is `out`, `in` or `transfer`. */
data class TransactionHit(
    val id: String,
    val date: LocalDate,
    val direction: String,
    val amount: Money,
    val category: String?,
    val note: String?,
    val account: String?,
)

/**
 * `search_transactions` (READ, P8 part G): rows are PUBLIC, the note is NOTE (the user's own words), account names are CORE.
 * Wraps the Records port; a transfer shows once, as Records shows it.
 */
class SearchTransactionsAction(private val periods: PeriodNavigator, private val records: RecordsReader) : Action<SearchQuery, List<TransactionHit>> {
    override val spec =
        ActionSpec(
            NAME,
            ActionKind.READ,
            FeatureKey.READS_BASIC,
            lockSafe = false,
            outputFields =
            listOf(
                OutputField("id", Sensitivity.PUBLIC),
                OutputField("date", Sensitivity.PUBLIC),
                OutputField("direction", Sensitivity.PUBLIC),
                OutputField("amount", Sensitivity.PUBLIC),
                OutputField("category", Sensitivity.PUBLIC),
                OutputField("note", Sensitivity.NOTE),
                OutputField("account", Sensitivity.CORE),
            ),
        )

    override suspend fun run(
        input: SearchQuery,
        ctx: ActionContext,
    ): PennyResult<List<TransactionHit>> {
        val needle = input.text.trim()
        if (needle.isEmpty()) return PennyResult.Err(PennyError.Validation(mapOf("text" to "search_text_required")))
        // The period holding today is prepared the same way every screen prepares it on open (housekeeping, idempotent).
        val periodId = input.periodId ?: periods.prepareCurrent()
        val view = records.observe(periodId).first() ?: return PennyResult.Err(PennyError.NotFound)
        val hits =
            view.model.days.flatMap { it.rows }.map { it.txn }.filter { t ->
                t.matchesSearch(needle)
            }.map { TransactionHit(it.id, it.occurredOn, it.direction, it.amount, it.categoryName, it.note, it.accountName) }
        return PennyResult.Ok(hits)
    }

    companion object {
        val NAME = ActionName("search_transactions")
    }
}

internal fun RecordTxn.matchesSearch(needle: String): Boolean =
    listOfNotNull(note, categoryName, accountName, peerAccountName).any { it.contains(needle, ignoreCase = true) }
