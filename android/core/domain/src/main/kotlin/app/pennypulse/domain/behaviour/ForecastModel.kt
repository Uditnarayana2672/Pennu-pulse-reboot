package app.pennypulse.domain.behaviour

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/** `behaviour.forecast` (LLD 23 §6, §6.5, SB9). */
data class ForecastRules(
    /** Finished periods the ordinary rate and recurring occasions are read from (the slice holds three). */
    val historyPeriods: Int = 3,
    /** With no usable history, this period's own observed days needed before ordinary spend is projected. */
    val minObservedDaysThisPeriod: Int = 10,
    /** The range is the lowest to the highest weekly rate of this many latest weeks. */
    val rangeWeeks: Int = 3,
    /** A week joins the range only with this many observed days; the range needs two such weeks. */
    val rangeMinWeekDays: Int = 4,
    /** Over budget, a habit outside the over categories is shown from this share of the excess. */
    val habitSharePctOfExcess: Int = 5,
    /** Under budget, a habit is shown only from this share of what is left. */
    val habitSharePctOfHeadroom: Int = 10,
    /** Never offered as a scenario, besides fixed spending and flexibility 1 (LLD 23 §7.1 seeded defaults). */
    val protectedTemplates: Set<String> = setOf("family_support", "health"),
)

/** A change to try (LLD 23 §6.1, P9: it never changes data). */
sealed interface WhatIf {
    /** Skip [times] expected occasions of a habit ([habit] is its id, "H1"); null times means all of them. */
    data class SkipHabit(val habit: String, val times: Int? = null) : WhatIf

    /** One more one-off like the biggest of this period, or [amount]. */
    data class MoreOccasion(val amount: Money? = null) : WhatIf

    /** This period without the one-off spending of [date]. */
    data class WithoutOccasion(val date: LocalDate) : WhatIf
}

/** A running total at the end of a day. */
data class DayAmount(val date: LocalDate, val amount: Money)

/**
 * One scope's period (LLD 23 §6.1): what is spent plus what is expected, each rupee in one bucket. [actualByDay] and
 * [forecastByDay] are running totals; the forecast starts at today's actual and ends at [total], so the chart and the text
 * can't disagree. Without a projection only [actual] and [bills] are known and [forecastByDay] is empty.
 */
data class Trajectory(
    val projected: Boolean,
    val actual: Money,
    val bills: Money,
    val habits: Money,
    val ordinary: Money,
    val occasions: Money,
    /** The limits of the scope together; null when it has none. */
    val plan: Money?,
    val actualByDay: List<DayAmount>,
    val forecastByDay: List<DayAmount>,
    val low: Money? = null,
    val high: Money? = null,
) {
    val total: Money get() = actual + bills + habits + ordinary + occasions
    val remaining: Money get() = total - actual
    val excess: Money get() = plan?.let { (total - it).coerceAtLeast(Money.ZERO) } ?: Money.ZERO
    val headroom: Money get() = plan?.let { (it - total).coerceAtLeast(Money.ZERO) } ?: Money.ZERO
    val over: Boolean get() = excess.minor > 0

    /** The first day the running total is above the plan. */
    val crossing: LocalDate? get() = plan?.let { limit -> (actualByDay + forecastByDay).firstOrNull { it.amount > limit }?.date }
}

/** A committed payment still to come (§4.3). [unseen]: its usual day has passed and it hasn't shown up; it is counted once. */
data class DueBill(val categoryId: String, val name: String, val amount: Money, val dueOn: LocalDate?, val unseen: Boolean)

/** A habit's period (§5.5): [soFar], what is still expected if it continues, over [remainingDays] comparable days. */
data class HabitForecast(
    val id: String,
    val routine: Routine,
    val categoryName: String,
    val soFar: Money,
    val remaining: Money,
    val remainingDays: Int,
    /** Expected further days with it, rounded. */
    val expectedTimes: Int,
    val perTime: Money,
    /** What may be done with it (§7.1), and who said so. */
    val choice: Choice,
    /** What this period paid on it, by day: the habit card's calendar. Adds up to [soFar]. */
    val paidByDay: Map<LocalDate, Money> = emptyMap(),
    /** The user asked not to be shown it. It still counts in every total. */
    val hidden: Boolean = false,
) {
    /** May appear in a what-if (§6.5): not fixed and not protected. Unknown is only information until the user asks for actions. */
    val flexible: Boolean get() = choice.canCut || choice.mustAsk

    val monthEnd: Money get() = soFar + remaining
}

data class CategoryForecast(val categoryId: String?, val name: String, val kind: SpendKind?, val trajectory: Trajectory)

/** One recurring kind of one-off expected again before the period ends. */
data class ExpectedOccasion(val categoryId: String?, val amount: Money, val date: LocalDate)

/**
 * The projected excess over the whole plan, each rupee once (§6.5): [categories] over their own limits, [habitsOutside] those,
 * and [other] everything else (negative when categories under their limits take some back). The three add up to [excess].
 */
data class ExcessBreakdown(val excess: Money, val categories: List<Pair<String, Money>>, val habitsOutside: Money, val other: Money)

enum class ScenarioKind { HALVE_HABIT, STOP_HABIT, AT_ALLOWANCE, COMBINED, SELECTED }

/** A code-computed what-if (§6.5): information, never applied. [saving] is negative when it adds spending. */
data class Scenario(
    val kind: ScenarioKind,
    val saving: Money,
    val total: Money,
    val plan: Money?,
    val byDay: List<DayAmount>,
    val habitId: String? = null,
    val categoryId: String? = null,
    /** The daily rate an allowance scenario holds to. */
    val rate: Money? = null,
) {
    val gap: Money get() = plan?.let { (total - it).coerceAtLeast(Money.ZERO) } ?: Money.ZERO
    val within: Boolean get() = plan != null && total <= plan
}

/** The one forecast both the sentences and the chart read (LLD 23 §6.4). [scope] is what was asked; [overall] is the whole plan. */
data class ForecastResult(
    val period: PeriodSpan,
    val asOf: LocalDate,
    val scope: Trajectory,
    /** The asked categories' names; empty when the question is about everything. */
    val scopeNames: List<String>,
    val overall: Trajectory,
    val categories: List<CategoryForecast>,
    /** Active habits in scope, largest month-end first. */
    val habits: List<HabitForecast>,
    val dues: List<DueBill>,
    val breakdown: ExcessBreakdown?,
    /** Largest saving first; the combined one, when there is one, is last. */
    val scenarios: List<Scenario>,
    /** The what-if the question asked for. */
    val selected: Scenario?,
) {
    val projected: Boolean get() = scope.projected

    /** The overall plan, or any budgeted category in scope, is heading over (or already is). */
    val anyOver: Boolean get() = overall.over || scope.over || categories.any { it.trajectory.over }

    val combined: Scenario? get() = scenarios.firstOrNull { it.kind == ScenarioKind.COMBINED }

    /** The chart's second dashed line: what was asked, else all the changes together. */
    val chartWhatIf: Scenario? get() = selected ?: combined

    fun category(categoryId: String): CategoryForecast? = categories.firstOrNull { it.categoryId == categoryId }

    /** Habits worth saying (§6.5): in an over category or a real share of the excess; under budget, a real share of what's left. */
    fun materialHabits(rules: ForecastRules): List<HabitForecast> {
        val overIds = categories.filter { it.trajectory.over }.map { it.categoryId }.toSet()
        return habits.filter { !it.hidden }.filter { h ->
            val minor = h.monthEnd.minor
            if (anyOver) {
                h.routine.categoryId in overIds || (overall.over && minor * 100 >= overall.excess.minor * rules.habitSharePctOfExcess)
            } else {
                scope.plan != null && minor * 100 >= scope.headroom.minor * rules.habitSharePctOfHeadroom
            }
        }
    }
}
