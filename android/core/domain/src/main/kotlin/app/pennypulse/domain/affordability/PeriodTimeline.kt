package app.pennypulse.domain.affordability

import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import java.time.temporal.ChronoUnit

/** The budget periods from the current one to the end of the horizon: known ones first, then the ones the salary day implies. */
object PeriodTimeline {
    fun build(
        facts: AffordFacts,
        planner: PeriodPlanner,
        horizonDays: Int,
    ): List<PeriodSpan> {
        val spans = facts.periods.map { it.span }.sortedBy { it.startsOn }.toMutableList()
        val end = facts.today.plusDays(horizonDays.toLong())
        var n = 0
        while (spans.last().endsOn < end) {
            n++
            spans += planner.periodAfter(spans.last(), "future-$n", facts.income.salaryDay)
        }
        return spans
    }

    /** Whole days from [today] to [date]; negative for the past. */
    fun dayIndex(
        today: java.time.LocalDate,
        date: java.time.LocalDate,
    ): Int = ChronoUnit.DAYS.between(today, date).toInt()
}
