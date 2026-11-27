package app.pennypulse.domain.behaviour

import java.time.LocalDate

/** Which days Penny has actually observed (LLD 23 §4.5, SB8). Unknown is not zero (P6). */
enum class DayStatus(val observed: Boolean) {
    /** At least one entry that day. */
    ENTRIES(true),

    /** The user said nothing was spent (`habit_log.zero_spend_confirmed`; no writer yet). */
    ZERO_CONFIRMED(true),

    /** The SMS reader was healthy that day (LLD 12; not built yet). */
    SMS_HEALTHY(true),

    /** No entries, but logged the day before and after and on most recent days: an observed zero, half weight in frequencies. */
    BRACKETED(true),

    UNKNOWN(false),
}

/** Coverage of a window. [observed] counts bracketed days fully; [weightHalves] counts them half (for frequencies, §5.3). */
data class WindowCoverage(val from: LocalDate, val to: LocalDate, val days: Int, val observed: Int, val bracketed: Int, val withEntries: Int) {
    val unknown: Int get() = days - observed

    /** Observed days in halves: entries, zero-confirmed and SMS days count 2, bracketed days 1. */
    val weightHalves: Int get() = (observed - bracketed) * 2 + bracketed

    /** Whole percent of the window observed, rounded down. */
    val sharePct: Int get() = if (days == 0) 0 else observed * 100 / days

    /** Too little to compute rates, routines or an ordinary forecast; totals, rankings and dates are still answered. */
    fun thin(rules: CoverageRules): Boolean = sharePct < rules.minSharePct || observed < rules.minObservedDays
}

object Coverage {
    /** The status of every day from [from] through [to]. A day after [today] is unknown: nothing about it is observed yet. */
    fun statuses(slice: LedgerSlice, from: LocalDate, to: LocalDate, today: LocalDate, rules: CoverageRules): Map<LocalDate, DayStatus> {
        val spendDays = slice.entries.mapTo(HashSet()) { it.date }
        val logged = slice.entries.flatMapTo(HashSet()) { listOf(it.date, it.createdOn) }
        return days(from, to).associateWith { day ->
            when {
                day > today -> DayStatus.UNKNOWN
                day in spendDays -> DayStatus.ENTRIES
                day in slice.zeroConfirmed -> DayStatus.ZERO_CONFIRMED
                day in slice.smsHealthy -> DayStatus.SMS_HEALTHY
                bracketed(day, logged, today, rules) -> DayStatus.BRACKETED
                else -> DayStatus.UNKNOWN
            }
        }
    }

    fun window(slice: LedgerSlice, from: LocalDate, to: LocalDate, today: LocalDate, rules: CoverageRules): WindowCoverage {
        val statuses = statuses(slice, from, to, today, rules).values
        return WindowCoverage(
            from,
            to,
            statuses.size,
            statuses.count { it.observed },
            statuses.count { it == DayStatus.BRACKETED },
            statuses.count { it == DayStatus.ENTRIES },
        )
    }

    /** Logged the day before and the day after, and on at least the configured share of the [CoverageRules.bracketLookbackDays] before. */
    private fun bracketed(day: LocalDate, logged: Set<LocalDate>, today: LocalDate, rules: CoverageRules): Boolean {
        val after = day.plusDays(1)
        if (after > today || day.minusDays(1) !in logged || after !in logged) return false
        val lookback = (1..rules.bracketLookbackDays).count { day.minusDays(it.toLong()) in logged }
        return lookback * 100 >= rules.bracketLoggedSharePct * rules.bracketLookbackDays
    }

    internal fun days(from: LocalDate, to: LocalDate): List<LocalDate> =
        if (to < from) emptyList() else generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()
}
