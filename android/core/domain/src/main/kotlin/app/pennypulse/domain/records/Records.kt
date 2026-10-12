package app.pennypulse.domain.records

import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

enum class TxnDirection {
    OUT,
    IN,
    TRANSFER,
    ;

    companion object {
        fun parse(stored: String): TxnDirection = when (stored) {
            "in" -> IN
            "transfer" -> TRANSFER
            else -> OUT
        }
    }
}

/** One live txn row of a period, joined to the names the list needs. Category/account names are null when the row is gone. */
data class RecordTxn(
    val id: String,
    val direction: TxnDirection,
    val amount: Money,
    val occurredOn: LocalDate,
    val createdOn: LocalDate,
    /** ISO instant text; orders rows inside a day, newest first. */
    val createdAt: String,
    val source: String,
    val isExcluded: Boolean,
    val categoryId: String?,
    val categoryName: String?,
    val categoryIcon: String?,
    val merchant: String?,
    val why: String?,
    val note: String?,
    val accountName: String?,
    /** "from" / "to" for a transfer leg, else null. */
    val transferRole: String? = null,
    val peerAccountName: String? = null,
)

sealed interface RecordRow {
    val id: String

    data class Entry(
        override val id: String,
        /** Null name: the category was hard-deleted (S-RE-5); the UI renders "Deleted category". */
        val categoryName: String?,
        val icon: String?,
        /** `merchant · why · note`; null means "No details". */
        val subLine: String?,
        val amount: Money,
        val income: Boolean,
    ) : RecordRow

    /** A transfer, shown once as its outgoing leg (S-RE-4). Account names are null when unknown. */
    data class Transfer(override val id: String, val from: String?, val to: String?, val amount: Money) : RecordRow
}

data class RecordDay(val date: LocalDate, val isToday: Boolean, val expense: Money, val income: Money, val rows: List<RecordRow>) {
    /** "Tue 11 Aug"; the UI prefixes "Today · " from resources when [isToday] (S-RE-3). */
    val label: String get() = DateLabels.weekdayDayMonth(date)

    /** "−₹1,240   +₹26,250"; transfers never count (the comp counts the out leg, a bug). */
    val totals: String
        get() = listOfNotNull(
            expense.takeIf { !it.isZero }?.let { "−" + MoneyFormatter.format(it) },
            income.takeIf { !it.isZero }?.let { "+" + MoneyFormatter.format(it) },
        ).joinToString("   ")
}

data class RecordsSummary(
    val expense: Money,
    val income: Money,
    /** Rows shown, a transfer counted once. */
    val count: Int,
    /** Distinct local creation days of manual entries in this period (the streak's notion of logging). */
    val loggedDays: Int,
    /** Days of the period so far: every day for a closed period, none for a future one. */
    val daysSoFar: Int,
) {
    val net: Money get() = income - expense
}

data class RecordsModel(val summary: RecordsSummary, val days: List<RecordDay>) {
    val isEmpty: Boolean get() = days.isEmpty()
}

object RecordsBuilder {
    /** Signed display: "−₹260" / "+₹26,250" with the U+2212 minus everywhere, so rows and the net agree. */
    fun signed(amount: Money, income: Boolean): String = (if (income) "+" else "−") + MoneyFormatter.format(amount.abs())

    /** Net in whole rupees, signed consistently with the rows. */
    fun net(net: Money): String = (if (net.isNegative) "−" else "") + MoneyFormatter.formatRounded(net.abs())

    fun subLine(merchant: String?, why: String?, note: String?): String? =
        listOf(merchant, why, note).mapNotNull { it?.trim()?.ifEmpty { null } }.joinToString(" · ").ifEmpty { null }

    fun build(period: PeriodSpan, today: LocalDate, txns: List<RecordTxn>): RecordsModel {
        val shown = txns.filter { !(it.direction == TxnDirection.TRANSFER && it.transferRole == "to") }

        // Budget figures exclude transfers and excluded rows, both legs (S-G-6, S-RE-2).
        fun counts(t: RecordTxn) = t.direction != TxnDirection.TRANSFER && !t.isExcluded
        val days = shown.groupBy { it.occurredOn }.toSortedMap(reverseOrder()).map { (date, rows) ->
            RecordDay(
                date = date,
                isToday = date == today,
                expense = Money(rows.filter { counts(it) && it.direction == TxnDirection.OUT }.sumOf { it.amount.minor }),
                income = Money(rows.filter { counts(it) && it.direction == TxnDirection.IN }.sumOf { it.amount.minor }),
                rows = rows.sortedByDescending { it.createdAt }.map(::row),
            )
        }
        val daysSoFar = when {
            today.isBefore(period.startsOn) -> 0
            today.isAfter(period.endsOn) -> period.lengthInDays
            else -> PaceCalculator.clock(period, today).elapsed
        }
        val summary = RecordsSummary(
            expense = Money(shown.filter { counts(it) && it.direction == TxnDirection.OUT }.sumOf { it.amount.minor }),
            income = Money(shown.filter { counts(it) && it.direction == TxnDirection.IN }.sumOf { it.amount.minor }),
            count = shown.size,
            loggedDays = txns.filter { it.source == "manual" && it.direction != TxnDirection.TRANSFER }.map { it.createdOn }.toSet().size,
            daysSoFar = daysSoFar,
        )
        return RecordsModel(summary, days)
    }

    private fun row(t: RecordTxn): RecordRow = when (t.direction) {
        TxnDirection.TRANSFER -> RecordRow.Transfer(t.id, t.accountName, t.peerAccountName, t.amount)
        else -> RecordRow.Entry(t.id, t.categoryName, t.categoryIcon, subLine(t.merchant, t.why, t.note), t.amount, t.direction == TxnDirection.IN)
    }
}

/** What the transaction sheet may offer (S-RE-9, C-24). */
object TxnActions {
    fun canDuplicate(direction: TxnDirection): Boolean = direction != TxnDirection.TRANSFER
}
