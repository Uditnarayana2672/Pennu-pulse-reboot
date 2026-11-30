package app.pennypulse.domain.behaviour

import app.pennypulse.domain.period.PeriodSpan
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay

/** What a spending question asks (LLD 23 §8.1, SB12). Parts C–E answer all but CUT (part G). */
enum class SpendAsk { TOTAL, RANK, PEAK_DAY, BIGGEST_ENTRY, OVERRUN, WHEN, WHY, PATTERNS, OCCASION_COST, FORECAST, WHAT_IF, CUT }

/** The frame's dates. Budget periods run salary day to salary day, never calendar months (DS-06). */
sealed interface FramePeriod {
    data object ThisPeriod : FramePeriod

    data object LastPeriod : FramePeriod

    data class Period(val id: String) : FramePeriod

    data class Dates(val from: LocalDate, val to: LocalDate) : FramePeriod

    /** The first [days] days of the running budget period ("first 20 days"). */
    data class FirstDays(val days: Int) : FramePeriod

    /** From the start of one selection to the end of another ("from last period to today"). */
    data class Between(val from: FramePeriod, val to: FramePeriod) : FramePeriod
}

/** What to leave out before anything is ranked or summed ("apart from EMI", "without that dinner"). */
data class Exclusions(val categoryIds: Set<String> = emptySet(), val entryIds: Set<String> = emptySet(), val natures: Set<SpendNature> = emptySet()) {
    val isEmpty: Boolean get() = categoryIds.isEmpty() && entryIds.isEmpty() && natures.isEmpty()
}

enum class RankBy { SPEND, OVERRUN }

/** [WEEKLY]: week by week over the latest six ("a pattern or one bad week?", §8.6). */
enum class Comparison { BUDGET, LAST_PERIOD_SAME_ELAPSED, USUAL, SIMILAR_OCCASIONS, WEEKLY }

enum class SpendMetric { GROSS, PERSONAL_COST, CASH }

/**
 * A spending question, resolved (LLD 23 §8.1). Understanding fills it; a follow-up changes only the parts it mentions (part F keeps it in
 * session state). [comparison] null means the default: the budget when a limit exists, else last period's same elapsed days.
 */
data class QuestionFrame(
    val asks: Set<SpendAsk> = setOf(SpendAsk.OVERRUN, SpendAsk.WHEN),
    val period: FramePeriod = FramePeriod.ThisPeriod,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val categoryIds: Set<String> = emptySet(),
    val words: String? = null,
    val exclusions: Exclusions = Exclusions(),
    val rank: Int = 1,
    val rankBy: RankBy = RankBy.SPEND,
    val comparison: Comparison? = null,
    val metric: SpendMetric = SpendMetric.GROSS,
    /** The same day a year earlier also has entries (DS-18): the answer says which year it used. */
    val otherYear: LocalDate? = null,
    /** Changes to try on the forecast; they never change data (P9). */
    val whatIfs: List<WhatIf> = emptyList(),
    /** The thing a cost question named ("what did that dinner cost me"): looked for in the payments' notes. */
    val about: String? = null,
)

/** The entry's own note holds the word a cost question named ("dinner"). */
internal fun SpendEntry.noteNames(word: String): Boolean = word in NoteKey.of(note).split(' ')

/** The frame's dates, resolved. [budget] is the budget period the window belongs to (for limits); [wholePeriod] when it is one. */
data class FrameWindow(val from: LocalDate, val to: LocalDate, val budget: PeriodSpan?, val wholePeriod: Boolean) {
    val singleDay: Boolean get() = from == to

    operator fun contains(date: LocalDate) = date in from..to
}

object FrameWindows {
    fun resolve(period: FramePeriod, periods: List<PeriodSpan>, today: LocalDate): FrameWindow? {
        val (from, to) = range(period, periods, today) ?: return null
        val whole = periods.firstOrNull { it.startsOn == from && it.endsOn == to }
        val budget = whole ?: periods.firstOrNull { minOf(to, today) in it } ?: periods.firstOrNull { from in it }
        return FrameWindow(from, to, budget, whole != null)
    }

    private fun range(period: FramePeriod, periods: List<PeriodSpan>, today: LocalDate): Pair<LocalDate, LocalDate>? = when (period) {
        FramePeriod.ThisPeriod -> periods.firstOrNull { today in it }?.let { it.startsOn to it.endsOn }
        FramePeriod.LastPeriod -> periods.lastOrNull { it.endsOn < today }?.let { it.startsOn to it.endsOn }
        is FramePeriod.Period -> periods.firstOrNull { it.id == period.id }?.let { it.startsOn to it.endsOn }
        is FramePeriod.Dates -> (period.from to period.to).takeIf { period.from <= period.to }
        is FramePeriod.FirstDays -> periods.firstOrNull { today in it }?.takeIf { period.days > 0 }
            ?.let { it.startsOn to minOf(it.endsOn, it.startsOn.plusDays(period.days - 1L)) }
        is FramePeriod.Between -> {
            val start = range(period.from, periods, today)?.first
            val end = range(period.to, periods, today)?.second
            if (start != null && end != null && start <= end) start to end else null
        }
    }
}

/**
 * Year and period ambiguity (LLD 23 §8.1, DS-18): a day without a year is the nearest one not in the future ("27 December" asked in
 * November is last December). The other year matters only when both have entries; a date inside the last 31 days is decided by recency.
 */
object YearResolver {
    private const val RECENT_DAYS = 31L

    data class Resolved(val date: LocalDate, val otherYear: LocalDate?)

    fun resolve(day: MonthDay, today: LocalDate, hasEntries: (LocalDate) -> Boolean): Resolved {
        val thisYear = day.atYear(today.year)
        val date = if (thisYear > today) day.atYear(today.year - 1) else thisYear
        val earlier = day.atYear(date.year - 1)
        val recent = !date.isBefore(today.minusDays(RECENT_DAYS))
        val other = earlier.takeIf { !recent && hasEntries(date) && hasEntries(it) }
        return Resolved(date, other)
    }
}
