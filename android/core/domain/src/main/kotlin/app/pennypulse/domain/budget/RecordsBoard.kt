package app.pennypulse.domain.budget

import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.Instant
import java.time.LocalDate

/** One stored row as the Records page needs it, with its names already joined in. */
data class RecordTxn(
    val id: String,
    /** "in", "out" or "transfer". */
    val direction: String,
    val transferRole: String?,
    val amount: Money,
    val occurredOn: LocalDate,
    val occurredAt: Instant,
    val createdOn: LocalDate,
    val createdAt: Instant,
    val source: String,
    val isExcluded: Boolean,
    val categoryId: String?,
    /** Null when the category no longer exists (S-RE-5). */
    val categoryName: String?,
    val categoryIcon: String?,
    val bucket: String?,
    val note: String?,
    val accountId: String?,
    val accountName: String?,
    /** For a transfer: the other leg's account. */
    val peerAccountName: String?,
    val version: Int,
    /** Read from a daily note or a bank message; Records marks the row. */
    val origin: EntryOrigin? = null,
    /** Who a bank message says the money went to or came from. */
    val counterparty: String? = null,
)

data class RecordRow(
    val txn: RecordTxn,
    val isTransfer: Boolean,
    val title: String,
    /** The note, else the account's name, else nothing (P7 §0.1.1). For a transfer: "HDFC → Cash · not spending". */
    val subLine: String?,
    val missingCategory: Boolean,
)

data class DayGroup(val date: LocalDate, val isToday: Boolean, val expense: Money, val income: Money, val rows: List<RecordRow>) {
    val label: String get() = (if (isToday) "Today · " else "") + DateLabels.weekdayDayMonth(date)
}

data class RecordsSummary(val expense: Money, val income: Money, val transactionCount: Int, val loggedDays: Int, val elapsedDays: Int) {
    val net: Money get() = income - expense
}

data class RecordsModel(val summary: RecordsSummary, val days: List<DayGroup>) {
    val isEmpty: Boolean get() = days.isEmpty()
}

object RecordsBoard {
    const val DELETED_CATEGORY = "Deleted category"

    /**
     * S-RE-2..S-RE-5. [txns] are the live rows of ONE period. A transfer shows once, as its outgoing leg; neither leg is spending, so
     * the summary and the day totals both leave transfers out (the comp's day total counted the outgoing leg, which is a bug).
     */
    fun build(period: PeriodSpan, asOf: LocalDate, txns: List<RecordTxn>): RecordsModel {
        val visible = txns.filterNot { it.direction == "transfer" && it.transferRole == "to" }
        val counts = { t: RecordTxn -> t.direction != "transfer" && !t.isExcluded }
        val expense = Money(visible.filter { counts(it) && it.direction == "out" }.sumOf { it.amount.minor })
        val income = Money(visible.filter { counts(it) && it.direction == "in" }.sumOf { it.amount.minor })
        val logged = visible.filter { it.source == "manual" && it.direction != "transfer" }.map { it.createdOn }.toSet().size
        val elapsed = PaceCalculator.clock(period, asOf).elapsed
        val days = visible.groupBy { it.occurredOn }.toSortedMap(compareByDescending { it }).map { (date, rows) ->
            DayGroup(
                date,
                date == asOf,
                Money(rows.filter { counts(it) && it.direction == "out" }.sumOf { it.amount.minor }),
                Money(rows.filter { counts(it) && it.direction == "in" }.sumOf { it.amount.minor }),
                rows.sortedWith(compareByDescending<RecordTxn> { it.createdAt }.thenBy { it.id }).map(::row),
            )
        }
        return RecordsModel(RecordsSummary(expense, income, visible.size, logged, elapsed), days)
    }

    /** P7 §0.1.1: the note says what it was; with no note, the account says where it went. Merchant and "why" are not shown. */
    fun subLine(t: RecordTxn): String? = t.note?.takeIf { it.isNotBlank() } ?: t.accountName

    private fun row(t: RecordTxn): RecordRow =
        if (t.direction == "transfer") {
            RecordRow(t, true, "Transfer", "${t.accountName ?: "?"} → ${t.peerAccountName ?: "?"} · not spending", false)
        } else {
            RecordRow(t, false, t.categoryName ?: DELETED_CATEGORY, subLine(t), missingCategory = t.categoryName == null)
        }
}
