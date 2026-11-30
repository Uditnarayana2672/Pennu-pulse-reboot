package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.detectors.LEDGER_CLAIMS
import app.pennypulse.domain.behaviour.detectors.RoutineDetector
import app.pennypulse.domain.behaviour.detectors.subjectClaims
import app.pennypulse.domain.money.Money
import java.time.LocalDate

/**
 * The month-end answer's findings (LLD 23 §6.5), in the order they are said: where the period is heading, why, the habits behind
 * it and what changing them would do. Every number is read from the [ForecastResult] the chart is drawn from. Scenarios say
 * "if you…, you'd save…", never what the user should do.
 */
internal object ForecastFindings {
    private const val MAX_CATEGORIES = 2
    private const val MAX_HABITS = 2
    private const val MAX_DUES = 2

    fun of(
        forecast: ForecastResult?,
        closed: Boolean,
        asked: Boolean,
        window: FrameWindow,
        lastDay: LocalDate,
        rules: ForecastRules,
        nextId: () -> String,
    ): List<Finding> {
        val list = Findings(window.from to lastDay, nextId)
        when {
            forecast == null -> list.add(FindingType.FORECAST_THIN, if (closed) "closed" else "scope")
            !forecast.projected -> list.thin(forecast)
            else -> list.outlook(forecast, asked, rules)
        }
        return list.found
    }

    private class Findings(val window: Pair<LocalDate, LocalDate>, val nextId: () -> String) {
        val found = mutableListOf<Finding>()

        fun add(
            type: FindingType,
            variant: String = "",
            metrics: List<Pair<String, FindingValue>> = emptyList(),
            categories: List<String> = emptyList(),
            contribution: Money? = null,
            habit: HabitForecast? = null,
            keep: Boolean = type.isPinned,
        ) {
            found += Finding(
                nextId(), type, metrics.toMap(), variant, categories, window, habit?.routine?.members?.map { it.id }.orEmpty(),
                // A projection is Penny's inference; "too few days" states only what is logged.
                level = if (type == FindingType.FORECAST_THIN) EvidenceLevel.OBSERVED else EvidenceLevel.INFERRED, contribution = contribution,
                overlapGroup = habit?.let { RoutineDetector.overlap(it.routine) },
                nature = habit?.let { SpendNature.ROUTINE },
                allowedClaims = habit?.let { subjectClaims(it.routine.key) } ?: LEDGER_CLAIMS,
                pinned = keep,
                pattern = habit?.routine?.signature,
            )
        }

        fun thin(forecast: ForecastResult) {
            val t = forecast.scope
            add(
                FindingType.FORECAST_THIN,
                if (t.bills.isZero) "" else "bills",
                listOf("actual" to amount(t.actual), "bills" to amount(t.bills)),
            )
        }

        fun outlook(f: ForecastResult, asked: Boolean, rules: ForecastRules) {
            headline(f)
            exceedsLeft(f)
            f.selected?.let { whatIf(f, it) }
            overallTooIfDifferent(f)
            if (asked && f.scopeNames.isEmpty()) categories(f)
            // A habit with nothing left to come has nothing to say about where the period is heading ("₹0 more").
            val habits = f.materialHabits(rules).filter { it.remaining.minor > 0 }.take(MAX_HABITS)
            // Under budget the habits are an aside, so the payments and how the figure is made come first (§6.5 guardrails).
            if (f.anyOver) {
                // §6.5: even in an overspending answer, the main habit and what changing things would do are always said.
                habits.forEachIndexed { i, h -> habit(h, f, keep = !asked && i == 0) }
                scenarios(f, asked)
            }
            if (asked) {
                f.dues.take(MAX_DUES).forEach(::due)
                makeup(f)
                range(f)
                rest(f)
            }
            if (!f.anyOver) habits.forEach { habit(it, f) }
        }

        private fun headline(f: ForecastResult) {
            val t = f.scope
            val scoped = f.scopeNames.isNotEmpty()
            val standing = when {
                t.plan == null -> null
                t.over -> "over"
                else -> "under"
            }
            add(
                FindingType.FORECAST,
                listOfNotNull("scoped".takeIf { scoped }, standing).joinToString("_"),
                listOfNotNull(
                    "total" to amount(t.total),
                    "end" to day(f.period.endsOn),
                    "names" to FindingValue.Names(f.scopeNames),
                    t.plan?.let { "plan" to amount(it) },
                    "over" to amount(t.excess),
                    "left" to amount(t.headroom),
                ),
                contribution = t.total,
            )
        }

        /** "The lunches alone exceed what is left." */
        private fun exceedsLeft(f: ForecastResult) {
            val plan = f.scope.plan ?: return
            if (f.scopeNames.isEmpty() || !f.scope.over) return
            val left = plan - f.scope.actual
            val habit = f.habits.firstOrNull { !it.hidden && left.minor > 0 && it.remaining > left } ?: return
            add(
                FindingType.HABIT_EXCEEDS_LEFT,
                metrics = listOf("subject" to subject(habit), "remaining" to amount(habit.remaining), "left" to amount(left)),
                categories = listOfNotNull(habit.routine.categoryId),
                habit = habit,
            )
        }

        /** §6.2: said when the whole plan's conclusion differs from the asked scope's. */
        private fun overallTooIfDifferent(f: ForecastResult) {
            val plan = f.overall.plan ?: return
            if (f.scopeNames.isEmpty() || f.overall.over == f.scope.over) return
            add(
                FindingType.FORECAST_OVERALL,
                if (f.overall.over) "over" else "under",
                listOf(
                    "total" to amount(f.overall.total),
                    "plan" to amount(plan),
                    "over" to amount(f.overall.excess),
                    "left" to amount(f.overall.headroom),
                ),
            )
        }

        private fun categories(f: ForecastResult) {
            f.categories.filter { it.trajectory.over }.take(MAX_CATEGORIES).forEach { c ->
                val t = c.trajectory
                val limit = checkNotNull(t.plan)
                val crossing = t.crossing?.takeIf { it > f.asOf }
                add(
                    FindingType.FORECAST_CATEGORY,
                    if (crossing != null) "cross" else "",
                    listOfNotNull(
                        "names" to FindingValue.Names(listOf(c.name)),
                        "total" to amount(t.total),
                        "over" to amount(t.excess),
                        "limit" to amount(limit),
                        "end" to day(f.period.endsOn),
                        crossing?.let { "crossing" to day(it) },
                    ),
                    listOfNotNull(c.categoryId),
                    contribution = t.excess,
                )
            }
        }

        private fun habit(habit: HabitForecast, f: ForecastResult, keep: Boolean = false) = add(
            FindingType.HABIT_AHEAD,
            metrics = listOf(
                "subject" to subject(habit),
                "sofar" to amount(habit.soFar),
                "remaining" to amount(habit.remaining),
                "monthend" to amount(habit.monthEnd),
                "end" to day(f.period.endsOn),
            ),
            categories = listOfNotNull(habit.routine.categoryId),
            contribution = habit.monthEnd,
            habit = habit,
            keep = keep,
        )

        /** The biggest habit's halve-or-stop, an over category at its daily rate, and everything together. */
        private fun scenarios(f: ForecastResult, asked: Boolean) {
            if (!asked) {
                // Only the one line that sums it up, so the overspending answer stays about what happened.
                val one = f.combined ?: f.scenarios.firstOrNull { it.kind != ScenarioKind.STOP_HABIT }
                one?.let { scenario(f, it, keep = true) }
                return
            }
            f.scenarios.firstOrNull { it.kind == ScenarioKind.HALVE_HABIT }?.let { scenario(f, it) }
            f.scenarios.firstOrNull { it.kind == ScenarioKind.AT_ALLOWANCE }?.let { scenario(f, it) }
            f.combined?.let { scenario(f, it) }
        }

        private fun scenario(f: ForecastResult, s: Scenario, keep: Boolean = false) {
            when (s.kind) {
                ScenarioKind.HALVE_HABIT -> {
                    val habit = f.habits.first { it.id == s.habitId }
                    val stop = f.scenarios.first { it.kind == ScenarioKind.STOP_HABIT && it.habitId == s.habitId }
                    add(
                        FindingType.SCENARIO_HABIT,
                        standing(stop),
                        listOf(
                            "subject" to subject(habit),
                            "half" to amount(s.saving),
                            "half_total" to amount(s.total),
                            "all" to amount(stop.saving),
                            "all_total" to amount(stop.total),
                            *against(stop),
                        ),
                        listOfNotNull(habit.routine.categoryId),
                        habit = habit,
                        keep = keep,
                    )
                }
                ScenarioKind.AT_ALLOWANCE -> add(
                    FindingType.SCENARIO_ALLOWANCE,
                    standing(s),
                    listOf(
                        "names" to FindingValue.Names(listOfNotNull(f.categories.firstOrNull { it.categoryId == s.categoryId }?.name)),
                        "rate" to amount(checkNotNull(s.rate)),
                        "saving" to amount(s.saving),
                        "total" to amount(s.total),
                        *against(s),
                    ),
                    listOfNotNull(s.categoryId),
                    keep = keep,
                )
                ScenarioKind.COMBINED -> {
                    val allowance = f.scenarios.any { it.kind == ScenarioKind.AT_ALLOWANCE }
                    val habits = f.scenarios.any { it.kind == ScenarioKind.HALVE_HABIT }
                    val what = when {
                        allowance && habits -> "both"
                        allowance -> "limits"
                        else -> "habits"
                    }
                    add(
                        FindingType.SCENARIO_COMBINED,
                        "${what}_${standing(s)}",
                        listOf("saving" to amount(s.saving), "total" to amount(s.total), *against(s)),
                        keep = keep,
                    )
                }
                ScenarioKind.STOP_HABIT, ScenarioKind.SELECTED -> Unit
            }
        }

        private fun whatIf(f: ForecastResult, s: Scenario) {
            val direction = if (s.saving.isNegative) "extra" else "less"
            add(
                FindingType.WHAT_IF,
                "${direction}_${standing(s)}",
                listOf("total" to amount(s.total), "change" to amount(s.saving.abs()), "was" to amount(f.scope.total), *against(s)),
            )
        }

        private fun due(bill: DueBill) {
            val dueOn = bill.dueOn
            add(
                FindingType.FORECAST_DUE,
                when {
                    bill.unseen -> "unseen"
                    dueOn != null -> "dated"
                    else -> ""
                },
                listOfNotNull(
                    "names" to FindingValue.Names(listOf(bill.name)),
                    "amount" to amount(bill.amount),
                    dueOn?.let { "day" to day(it) },
                ),
                listOf(bill.categoryId),
            )
        }

        private fun makeup(f: ForecastResult) {
            val t = f.scope
            val more = t.habits + t.ordinary + t.occasions
            add(
                FindingType.FORECAST_MAKEUP,
                if (t.bills.isZero) "" else "bills",
                listOf("actual" to amount(t.actual), "bills" to amount(t.bills), "more" to amount(more)),
            )
        }

        private fun range(f: ForecastResult) {
            val low = f.scope.low ?: return
            val high = f.scope.high ?: return
            add(FindingType.FORECAST_RANGE, metrics = listOf("low" to amount(low), "high" to amount(high)))
        }

        private fun rest(f: ForecastResult) {
            val b = f.breakdown?.takeIf { f.scopeNames.isEmpty() } ?: return
            val over = "over" to amount(b.excess)
            if (b.habitsOutside.minor > 0) add(FindingType.EXCESS_REST, "habits", listOf("amount" to amount(b.habitsOutside), over))
            if (b.other.minor > 0) add(FindingType.EXCESS_REST, "other", listOf("amount" to amount(b.other), over))
            if (b.other.isNegative) add(FindingType.EXCESS_REST, "offset", listOf("amount" to amount(b.other.abs()), over))
        }

        private fun standing(s: Scenario) = when {
            s.plan == null -> "open"
            s.within -> "within"
            else -> "over"
        }

        private fun against(s: Scenario): Array<Pair<String, FindingValue>> =
            listOfNotNull(s.plan?.let { "plan" to amount(it) }, "gap" to amount(s.gap)).toTypedArray()

        private fun subject(habit: HabitForecast) = FindingValue.Subject(habit.routine.shownAs, habit.categoryName)

        private fun amount(money: Money) = FindingValue.Amount(money)

        private fun day(date: LocalDate) = FindingValue.Day(date)
    }
}
