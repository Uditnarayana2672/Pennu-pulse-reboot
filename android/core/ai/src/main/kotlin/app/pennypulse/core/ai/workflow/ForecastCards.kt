package app.pennypulse.core.ai.workflow

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.CardTemplates
import app.pennypulse.domain.behaviour.CategoryForecast
import app.pennypulse.domain.behaviour.DayType
import app.pennypulse.domain.behaviour.FindingTemplates
import app.pennypulse.domain.behaviour.ForecastResult
import app.pennypulse.domain.behaviour.ForecastRules
import app.pennypulse.domain.behaviour.HabitForecast
import app.pennypulse.domain.behaviour.PaceVerdict
import app.pennypulse.domain.behaviour.Scenario
import app.pennypulse.domain.behaviour.ScenarioKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualSpec
import app.pennypulse.formats.VisualStat
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The month-end cards (LLD 23 §6.5, approved comp), in order: the forecast chart, then only when something is heading over, where
 * the excess comes from, at most two category cards, at most one habit card and what changes would do. Every figure is read from
 * the same [ForecastResult] as the sentences. They are built and drawn on the phone, display only.
 */
object ForecastCards {
    private const val MAX_CATEGORIES = 2
    private const val MAX_SPLIT_CATEGORIES = 5
    private const val MAX_CHANGES = 5
    private const val TOP_DAYS = 3
    private const val FEW_PURCHASES = 3
    private const val TIME_SAID_BELOW_PCT = 80

    fun all(analysis: Analysis, rules: ForecastRules, language: Language, currentYear: Int): List<VisualSpec> {
        val result = analysis.forecast ?: return emptyList()
        val cards = Cards(analysis, result, CardTemplates.of(language), language, currentYear)
        val chart = ForecastVisual.spec(result, language, currentYear)
        if (!result.projected || !result.anyOver) return listOfNotNull(chart)
        // A question about one category has that category's chart already.
        val categories = if (analysis.frame.categoryIds.size == 1) {
            emptyList()
        } else {
            result.categories.filter { it.trajectory.over }.take(MAX_CATEGORIES)
        }
        val habit = result.materialHabits(rules).maxByOrNull { it.monthEnd }
        return (listOfNotNull(chart, cards.split()) + categories.map(cards::category) + listOfNotNull(habit?.let(cards::habit), cards.changes()))
            .filter { it.validate().isEmpty() }
    }

    private class Cards(val analysis: Analysis, val result: ForecastResult, val words: CardTemplates.Words, val language: Language, val currentYear: Int) {
        private val end = date(result.period.endsOn)

        private fun date(day: LocalDate) = FindingTemplates.date(day, language, currentYear)

        private fun money(m: Money) = MoneyFormatter.format(m)

        private fun String.fill(vararg values: Pair<String, String>) = values.fold(this) { text, (key, value) -> text.replace("{$key}", value) }

        private fun card(
            kind: VisualKind,
            variant: String,
            title: String,
            series: List<Series>,
            said: List<String>,
        ) = VisualSpec(
            v = VisualSpec.FORECAST_VERSION,
            kind = kind,
            variant = variant,
            title = title,
            unit = Visuals.UNIT_MONEY,
            series = series,
            // The same words and figures the card shows, for screen readers.
            alt = (listOf(title) + said).joinToString(". "),
        )

        /** The excess over the whole plan, each rupee once. Only for a question about everything. */
        fun split(): VisualSpec? {
            val b = result.breakdown?.takeIf { result.scopeNames.isEmpty() } ?: return null
            val shown = b.categories.take(MAX_SPLIT_CATEGORIES)
            val folded = b.categories.drop(MAX_SPLIT_CATEGORIES).sumOf { it.second.minor }
            val parts = shown.map { Point(it.first, it.second.minor) } + listOfNotNull(
                Point(words.otherOver, folded).takeIf { folded > 0 },
                Point(words.habitsElsewhere, b.habitsOutside.minor).takeIf { it.y > 0 },
                Point(words.everythingElse, b.other.minor).takeIf { it.y > 0 },
            )
            if (parts.isEmpty()) return null
            // Categories under their limits can take some back: that is said, never drawn as a negative slice.
            val back = listOfNotNull(words.takenBack.fill("amount" to money(b.other.abs())).takeIf { b.other.isNegative })
            val title = words.splitTitle.fill("amount" to money(b.excess))
            return card(
                VisualKind.HBAR,
                VisualSpec.VARIANT_SPLIT,
                title,
                listOf(Series(title, points = parts)),
                parts.map { "${it.x} ${money(Money(it.y))}" } + back,
            ).copy(lines = back, greyIndex = parts.indexOfFirst { it.x == words.everythingElse }.takeIf { it >= 0 })
        }

        fun category(category: CategoryForecast): VisualSpec {
            val t = category.trajectory
            val limit = checkNotNull(t.plan)
            val verdict = analysis.verdicts.firstOrNull { it.categoryId == category.categoryId }
            val badge = when {
                t.actual > limit && category.kind?.fixed == true -> words.overPlan
                t.actual > limit -> words.overLimit
                verdict?.verdict == PaceVerdict.OVER_PACE -> words.overPace
                else -> words.headingOver
            }
            val subtitle = words.categorySubtitle.fill("spent" to money(t.actual), "over" to money(t.excess), "end" to end)
            val lines = categoryLines(category)
            val ahead = t.forecastByDay.takeIf { it.size > 1 }.orEmpty()
            val series = listOfNotNull(
                Series(category.name, points = t.actualByDay.map { Point(date(it.date), it.amount.minor) }),
                Series(words.expected, Series.ROLE_FORECAST, points = ahead.map { Point(date(it.date), it.amount.minor) }).takeIf { ahead.isNotEmpty() },
                Series(words.limit, Series.ROLE_LIMIT, points = listOf(Point(end, limit.minor))),
            )
            val said = listOf(badge, subtitle, "${words.expected} ${money(t.total)}", "${words.limit} ${money(limit)}") + lines
            // No today word: the small chart has no axis of its own.
            return card(VisualKind.LINE, VisualSpec.VARIANT_FORECAST, category.name, series, said)
                .copy(xAxis = "TIME", todayIndex = t.actualByDay.lastIndex, subtitle = subtitle, badge = badge, lines = lines)
        }

        /** A few purchases are listed as they are; otherwise the highest days, then the days above the daily allowance. */
        private fun categoryLines(category: CategoryForecast): List<String> {
            val entries = analysis.entries.filter { it.categoryId == category.categoryId }
            if (entries.isEmpty()) return emptyList()
            fun listed(items: List<Pair<LocalDate, Long>>) = items.joinToString(" · ") { "${date(it.first)} ${money(Money(it.second))}" }
            val first = if (entries.size <= FEW_PURCHASES) {
                val purchases = listed(entries.sortedBy { it.date }.map { it.date to it.amount.minor })
                if (entries.size == 1) {
                    words.fromOnePurchase.fill("days" to purchases)
                } else {
                    words.fromPurchases.fill("count" to entries.size.toString(), "days" to purchases)
                }
            } else {
                val days = entries.groupBy { it.date }.map { (day, list) -> day to list.sumOf { it.amount.minor } }
                    .sortedWith(compareByDescending<Pair<LocalDate, Long>> { it.second }.thenBy { it.first })
                words.highest.fill("days" to listed(days.take(TOP_DAYS)))
            }
            val allowance = analysis.verdicts.firstOrNull { it.categoryId == category.categoryId }?.allowance?.takeIf { it.overDays > 0 }
            val above = allowance?.let { a ->
                val weekend = a.weekendRate
                val template = when {
                    weekend != null -> words.daysAboveSplit
                    a.overDays == 1 -> words.oneDayAbove
                    else -> words.daysAbove
                }
                template.fill("count" to a.overDays.toString(), "rate" to money(a.weekdayRate), "weekend" to weekend?.let(::money).orEmpty())
            }
            return listOfNotNull(first, above)
        }

        fun habit(habit: HabitForecast): VisualSpec {
            val routine = habit.routine
            val window = routine.window
            val title = FindingTemplates.routineName(routine.shownAs, habit.categoryName, language)
            val timed = window?.takeIf { routine.timedCount * 100 < routine.members.size * TIME_SAID_BELOW_PCT }
                ?.let { words.timed.fill("count" to routine.timedCount.toString(), "all" to routine.members.size.toString()) }
            val subtitle = listOfNotNull(
                habit.categoryName,
                words.about.fill("amount" to money(routine.typical)),
                window?.let { "${FindingTemplates.time(it.earliest)} – ${FindingTemplates.time(it.latest)}" },
                timed,
                FindingTemplates.dayKind(routine.dayType, language).takeIf { routine.dayType == DayType.WEEKDAYS },
            ).joinToString(" · ")
            val stats = listOf(
                VisualStat(words.soFar, habit.soFar.minor),
                VisualStat(words.stillExpected, habit.remaining.minor),
                VisualStat(words.byDay.fill("end" to end), habit.monthEnd.minor),
            )
            val from = result.period.startsOn
            val days = (0 until result.period.lengthInDays).map { from.plusDays(it.toLong()) }
            val points = days.map { Point(date(it), habit.paidByDay[it]?.minor ?: 0) }
            val said = listOf(subtitle) + stats.map { "${money(Money(it.value))} ${it.label}" } +
                habit.paidByDay.keys.sorted().joinToString(", ", transform = ::date)
            return card(VisualKind.CALENDAR, VisualSpec.VARIANT_HABIT, title, listOf(Series(title, points = points)), said).copy(
                subtitle = subtitle,
                stats = stats,
                columns = words.weekdays,
                leadingBlanks = from.dayOfWeek.value - 1,
                todayIndex = ChronoUnit.DAYS.between(from, result.asOf).toInt(),
                note = words.legend,
            )
        }

        /** Halving each habit and holding each over category to its daily rate, the largest saving first, then all of them. */
        fun changes(): VisualSpec? {
            val singles = result.scenarios.filter { it.kind == ScenarioKind.HALVE_HABIT || it.kind == ScenarioKind.AT_ALLOWANCE }
                .sortedByDescending { it.saving }
            if (singles.isEmpty()) return null
            val shown = singles.take(MAX_CHANGES)
            val points = shown.map { Point(describe(it), it.saving.minor) }
            val total = result.combined ?: shown.single()
            val lines = footer(total, singles.size, singles.sumOf { it.saving.minor })
            val said = points.map { "${it.x}: ${words.save.fill("value" to money(Money(it.y)))}" } + lines
            return card(VisualKind.TABLE, VisualSpec.VARIANT_CHANGES, words.changesTitle, listOf(Series(words.save, points = points)), said)
                .copy(lines = lines)
        }

        private fun describe(s: Scenario): String = if (s.kind == ScenarioKind.AT_ALLOWANCE) {
            val name = result.categories.firstOrNull { it.categoryId == s.categoryId }?.name.orEmpty()
            words.ifAllowance.fill("name" to name, "rate" to money(checkNotNull(s.rate)))
        } else {
            val habit = result.habits.first { it.id == s.habitId }
            val name = FindingTemplates.routineName(habit.routine.shownAs, habit.categoryName, language)
            words.ifHalf.fill("name" to name.replaceFirstChar { it.lowercase() })
        }

        /** The first line is the total's own (only when there is more than one change); the next says where it leaves the user. */
        private fun footer(total: Scenario, count: Int, apart: Long): List<String> {
            val together = result.combined?.let {
                val template = when (count) {
                    2 -> words.both
                    3 -> words.allThree
                    else -> words.allTogether
                }
                template.fill("amount" to money(it.saving))
            }
            val was = result.scope.excess
            val plan = total.plan
            val standing = when {
                plan == null || was.isZero -> words.finishInstead.fill("total" to money(total.total), "was" to money(result.scope.total))
                total.within -> words.withinInstead.fill("plan" to money(plan), "was" to money(was))
                else -> words.overInstead.fill("gap" to money(total.gap), "was" to money(was))
            }
            val once = words.countedOnce.takeIf { together != null && total.saving.minor < apart }
            return listOfNotNull(together, standing, once)
        }
    }
}
