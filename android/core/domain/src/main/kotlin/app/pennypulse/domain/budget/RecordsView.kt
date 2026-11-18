package app.pennypulse.domain.budget

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan

/** One screenful for the Records page (was `RecordsData` in :core:data). */
data class RecordsView(val periodId: String, val span: PeriodSpan, val hasPrevious: Boolean, val hasNext: Boolean, val model: RecordsModel)

/** The Records chips (PP-D64): All, Expense, Income and, from step 5, To review (entries saved from voice or SMS still to check). */
enum class RecordFilter { ALL, EXPENSE, INCOME, TO_REVIEW }

/**
 * The days a chip shows. Expense and Income keep only their own rows; transfers appear only under All; To review keeps the rows in
 * [toReview], transfers included; a day left with no rows is dropped; each day's totals are the rows shown. The summary card is not
 * touched: it is the whole period.
 */
fun RecordsModel.filtered(
    filter: RecordFilter,
    toReview: Set<String> = emptySet(),
): RecordsModel {
    val keep: (RecordRow) -> Boolean =
        when (filter) {
            RecordFilter.ALL -> return this
            RecordFilter.EXPENSE -> { row -> !row.isTransfer && row.txn.direction == "out" }
            RecordFilter.INCOME -> { row -> !row.isTransfer && row.txn.direction == "in" }
            RecordFilter.TO_REVIEW -> { row -> row.txn.id in toReview }
        }
    val days =
        days.mapNotNull { day ->
            val rows = day.rows.filter(keep)
            if (rows.isEmpty()) {
                null
            } else {
                when (filter) {
                    RecordFilter.EXPENSE -> day.copy(rows = rows, income = Money.ZERO)
                    RecordFilter.INCOME -> day.copy(rows = rows, expense = Money.ZERO)
                    else -> day.copy(
                        rows = rows,
                        expense = Money(rows.filter { !it.isTransfer && it.txn.direction == "out" }.sumOf { it.txn.amount.minor }),
                        income = Money(rows.filter { !it.isTransfer && it.txn.direction == "in" }.sumOf { it.txn.amount.minor }),
                    )
                }
            }
        }
    return copy(days = days)
}
