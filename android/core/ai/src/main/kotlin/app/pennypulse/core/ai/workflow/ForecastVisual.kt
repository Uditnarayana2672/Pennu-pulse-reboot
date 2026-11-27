package app.pennypulse.core.ai.workflow

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.DayAmount
import app.pennypulse.domain.behaviour.FindingTemplates
import app.pennypulse.domain.behaviour.ForecastResult
import app.pennypulse.domain.behaviour.ForecastTemplates
import app.pennypulse.domain.behaviour.ScenarioKind
import app.pennypulse.domain.behaviour.Trajectory
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualMark
import app.pennypulse.formats.VisualSpec

/**
 * The forecast chart (LLD 23 §6.4), built from the same [ForecastResult] the sentences are read from, with a text summary for
 * screen readers. It is made and drawn on the phone: none of its numbers goes to the model.
 */
object ForecastVisual {
    fun spec(result: ForecastResult, language: Language, currentYear: Int): VisualSpec? {
        val words = ForecastTemplates.chart(language)
        val scope = result.scope
        fun day(point: DayAmount) = FindingTemplates.date(point.date, language, currentYear)
        fun points(line: List<DayAmount>) = line.map { Point(day(it), it.amount.minor) }
        val title = if (result.scopeNames.isEmpty()) {
            words.title
        } else {
            words.titleScoped.replace("{names}", FindingTemplates.join(result.scopeNames, language))
        }
        // On the period's last day there is no day ahead to draw a line to.
        val ahead = scope.forecastByDay.takeIf { it.size > 1 }.orEmpty()
        val whatIf = result.chartWhatIf?.takeIf { ahead.isNotEmpty() }
        val whatIfName = if (whatIf?.kind == ScenarioKind.SELECTED) words.whatIf else words.withChanges
        val series = buildList {
            add(Series(words.spent, points = points(scope.actualByDay)))
            if (ahead.isNotEmpty()) add(Series(words.usual, Series.ROLE_FORECAST, points = points(ahead)))
            if (whatIf != null) add(Series(whatIfName, Series.ROLE_WHAT_IF, points = points(whatIf.byDay)))
            val low = scope.low
            val high = scope.high
            if (ahead.isNotEmpty() && low != null && high != null) {
                add(Series(words.range, Series.ROLE_RANGE_LOW, points = points(band(scope, low))))
                add(Series(words.range, Series.ROLE_RANGE_HIGH, points = points(band(scope, high))))
            }
            scope.plan?.let { plan ->
                add(
                    Series(
                        words.plan,
                        Series.ROLE_LIMIT,
                        points = listOf(Point(FindingTemplates.date(result.period.endsOn, language, currentYear), plan.minor)),
                    ),
                )
            }
        }
        val axis = scope.actualByDay.map { it.date } + ahead.drop(1).map { it.date }
        val marks = result.dues.map { bill ->
            // A bill not seen on its day, or with no usual day, is counted on the next day or at the end, as the forecast places it.
            val placed = minOf(maxOf(bill.dueOn ?: result.period.endsOn, result.asOf.plusDays(1)), result.period.endsOn)
            val label = words.due.replace("{names}", bill.name)
                .replace("{amount}", MoneyFormatter.format(bill.amount))
                .replace("{day}", FindingTemplates.date(bill.dueOn ?: placed, language, currentYear))
            VisualMark(label, axis.indexOf(placed).takeIf { it >= 0 })
        }
        val note = words.thin.takeIf { !scope.projected }
        val spec = VisualSpec(
            v = VisualSpec.FORECAST_VERSION,
            kind = VisualKind.LINE,
            title = title,
            unit = Visuals.UNIT_MONEY,
            series = series,
            xAxis = "TIME",
            alt = alt(result, title, whatIfName.takeIf { whatIf != null }, marks, note, language, currentYear),
            variant = VisualSpec.VARIANT_FORECAST,
            todayIndex = scope.actualByDay.lastIndex,
            todayLabel = words.today,
            marks = marks,
            note = note,
        )
        return spec.takeIf { it.validate().isEmpty() }
    }

    /** The band widens from today's actual to the low or high end in step with the usual line. */
    private fun band(scope: Trajectory, end: Money): List<DayAmount> {
        val start = scope.actual.minor
        val usual = scope.total.minor - start
        val last = scope.forecastByDay.lastIndex
        return scope.forecastByDay.mapIndexed { i, point ->
            val change = when {
                i == last -> end.minor - start
                usual == 0L -> 0
                else -> Math.multiplyExact(point.amount.minor - start, end.minor - start) / usual
            }
            DayAmount(point.date, Money(start + change))
        }
    }

    private fun alt(
        result: ForecastResult,
        title: String,
        whatIfName: String?,
        marks: List<VisualMark>,
        note: String?,
        language: Language,
        currentYear: Int,
    ): String {
        val words = ForecastTemplates.chart(language)
        val scope = result.scope
        fun money(m: Money) = MoneyFormatter.format(m)
        fun line(name: String, value: String) = words.altLine.replace("{name}", name).replace("{amount}", value)
        fun dated(template: String, amount: Money, date: java.time.LocalDate) =
            template.replace("{amount}", money(amount)).replace("{day}", FindingTemplates.date(date, language, currentYear))
        return buildList {
            add(title)
            add(dated(words.altSpent, scope.actual, result.asOf))
            if (scope.projected) add(line(words.usual, dated(words.altUsual, scope.total, result.period.endsOn)))
            val low = scope.low
            val high = scope.high
            if (low != null && high != null) add(line(words.range, "${money(low)} – ${money(high)}"))
            if (whatIfName != null) add(line(whatIfName, money(checkNotNull(result.chartWhatIf).total)))
            scope.plan?.let { add(line(words.plan, money(it))) }
            marks.forEach { add(it.label) }
            note?.let(::add)
        }.joinToString(". ")
    }
}
