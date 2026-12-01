package app.pennypulse.domain.debt

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

/**
 * The schedule maths for Debt categories (P18, DT-C4..C6, DT-C8). Pure: the only clock is the injected [clock] (CLAUDE.md rule 5),
 * and everything that needs "today" also takes it as a parameter so a test can name the day.
 *
 * An EMI falls due on [DebtDetail.dueDay] of each month up to and including [DebtDetail.lastDueMonth], clamped to the month's length
 * (day 31 in February is the 28th or 29th). With no due day it is assumed once per period, on the period's first day.
 */
class DebtSchedule(private val clock: Clock) {
    fun today(): LocalDate = LocalDate.now(clock)

    /**
     * The day an EMI falls in [month]: [dueDay] clamped to the month's length. A day outside 1..31 is clamped too, so a bad value
     * never throws here; [DebtValidator] is what reports it.
     */
    fun dueDateIn(
        month: YearMonth,
        dueDay: Int,
    ): LocalDate = month.atDay(dueDay.coerceIn(1, month.lengthOfMonth()))

    /** Every EMI due date inside [span], oldest first. Empty for a debt that is not an EMI or is past its last month. */
    fun emiDueDates(
        detail: DebtDetail,
        span: PeriodSpan,
    ): List<LocalDate> {
        val last = detail.lastDueMonth ?: return emptyList()
        if (detail.type != DebtType.EMI) return emptyList()
        // With no payment day a period counts as the month it ends in (a 28th-to-27th period is that month's), so "14 left" is 14 periods.
        val dueDay = detail.dueDay ?: return if (YearMonth.from(span.endsOn) <= last) listOf(span.startsOn) else emptyList()
        val first = YearMonth.from(span.startsOn)
        val dates = mutableListOf<LocalDate>()
        var month = first
        val end = YearMonth.from(span.endsOn)
        while (month <= end && month <= last) {
            val date = dueDateIn(month, dueDay)
            if (date in span) dates += date
            month = month.plusMonths(1)
        }
        return dates
    }

    /**
     * The limit a debt puts on [span], or null when it puts none (DT-C4, DT-C5, DT-C6).
     * EMI: the amount times the due dates in the period. Borrowed and one-time: what is still owed, in the period holding the due date.
     * [spentBeforePeriod] is what was logged to the category from the day the debt was entered up to the day before [span] starts, so
     * payments made inside the period do not shrink the limit they are compared with.
     */
    fun periodLimit(
        detail: DebtDetail,
        span: PeriodSpan,
        spentBeforePeriod: Money,
    ): Money? =
        when (detail.type) {
            DebtType.EMI -> {
                val emi = detail.emiAmount
                val count = emiDueDates(detail, span).size
                if (emi == null || count == 0) null else Money(Math.multiplyExact(emi.minor, count.toLong()))
            }
            DebtType.BORROWED, DebtType.ONE_TIME -> {
                val due = detail.dueOn
                val owed = remainingOwed(detail, spentBeforePeriod)
                if (due == null || due !in span || owed.minor <= 0L) null else owed
            }
        }

    /**
     * EMIs the user still has to pay on [today], counted by month: this month's (until it is logged) and every later one up to the last.
     * Counting by month, not by due date, keeps "EMIs left" and the board's count the same number (Udit, 2 Dec).
     */
    fun emisLeft(
        detail: DebtDetail,
        today: LocalDate = today(),
    ): Int {
        val last = detail.lastDueMonth ?: return 0
        if (detail.type != DebtType.EMI) return 0
        val months = YearMonth.from(today).until(last, java.time.temporal.ChronoUnit.MONTHS) + 1
        return months.coerceAtLeast(0).toInt()
    }

    /** The month of the last EMI when [emisLeft] are still to come: the inverse of [emisLeft] (DT-C2: "Last EMI: Mar 2028"). */
    fun lastEmiMonth(
        emisLeft: Int,
        today: LocalDate = today(),
    ): YearMonth {
        require(emisLeft >= 1) { "emis_left_at_least_one" }
        return YearMonth.from(today).plusMonths(emisLeft - 1L)
    }

    /**
     * The viewed period's EMI picture: its due dates, how many are paid (what was spent in it buys whole EMIs, oldest first), the
     * oldest one still unpaid, and the EMIs left: this period's unpaid ones plus every due date after the period (Udit, 2 Dec).
     */
    fun emiPosition(
        detail: DebtDetail,
        span: PeriodSpan,
        spentInPeriod: Money,
    ): EmiPosition {
        val dates = emiDueDates(detail, span)
        val emi = detail.emiAmount?.minor ?: 0L
        val paid = if (emi > 0L) (spentInPeriod.minor / emi).coerceIn(0L, dates.size.toLong()).toInt() else 0
        val last = detail.lastDueMonth
        val after = if (last == null) 0 else afterPeriod(detail, span, last)
        return EmiPosition(dates, paid, dates.getOrNull(paid), (dates.size - paid) + after)
    }

    private fun afterPeriod(
        detail: DebtDetail,
        span: PeriodSpan,
        last: YearMonth,
    ): Int {
        val dueDay = detail.dueDay
        var count = 0
        var month = YearMonth.from(span.endsOn)
        while (month <= last) {
            val date = if (dueDay == null) month.atDay(1) else dueDateIn(month, dueDay)
            if (date.isAfter(span.endsOn)) count++
            month = month.plusMonths(1)
        }
        return count
    }

    /** What is still owed: the total less what was logged to the category since the debt was entered, never below zero. */
    fun remainingOwed(
        detail: DebtDetail,
        spentSinceCreated: Money,
    ): Money = ((detail.totalOwed ?: Money.ZERO) - spentSinceCreated).coerceAtLeast(Money.ZERO)

    /** The day of the last EMI: its due day in the last month, or that month's end when it has no due day. */
    fun lastEmiDate(detail: DebtDetail): LocalDate? {
        val last = detail.lastDueMonth ?: return null
        return detail.dueDay?.let { dueDateIn(last, it) } ?: last.atEndOfMonth()
    }

    /** DT-C6: an EMI is finished the day after its last EMI; a borrowed or one-time debt when nothing is owed. */
    fun isFinished(
        detail: DebtDetail,
        spentSinceCreated: Money,
        today: LocalDate = today(),
    ): Boolean =
        when (detail.type) {
            DebtType.EMI -> lastEmiDate(detail)?.let { today.isAfter(it) } ?: false
            DebtType.BORROWED, DebtType.ONE_TIME -> remainingOwed(detail, spentSinceCreated).isZero
        }
}

/** One period's EMIs: [dueDates] in it, [paid] of them (oldest first), the [nextUnpaid] one, and [left] EMIs still to pay in all. */
data class EmiPosition(val dueDates: List<LocalDate>, val paid: Int, val nextUnpaid: LocalDate?, val left: Int)
