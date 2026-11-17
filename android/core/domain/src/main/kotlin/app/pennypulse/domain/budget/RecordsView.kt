package app.pennypulse.domain.budget

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan

/** One screenful for the Records page (was `RecordsData` in :core:data). */
data class RecordsView(val periodId: String, val span: PeriodSpan, val hasPrevious: Boolean, val hasNext: Boolean, val model: RecordsModel)

/** The Records chips (THEME.md comp, P8 part A). "To review" arrives with proposals in step 5. */
enum class RecordFilter { ALL, EXPENSE, INCOME }

/**
 * The days a chip shows. Expense and Income keep only their own rows; transfers appear only under All; a day left
 * with no rows is dropped; each day's totals are the rows shown. The summary card is not touched: it is the whole period.
 */
fun RecordsModel.filtered(filter: RecordFilter): RecordsModel {
    val direction =
        when (filter) {
            RecordFilter.ALL -> return this
            RecordFilter.EXPENSE -> "out"
            RecordFilter.INCOME -> "in"
        }
    val days =
        days.mapNotNull { day ->
            val rows = day.rows.filter { !it.isTransfer && it.txn.direction == direction }
            if (rows.isEmpty()) {
                null
            } else {
                day.copy(
                    rows = rows,
                    expense = if (filter == RecordFilter.EXPENSE) day.expense else Money.ZERO,
                    income = if (filter == RecordFilter.INCOME) day.income else Money.ZERO,
                )
            }
        }
    return copy(days = days)
}
