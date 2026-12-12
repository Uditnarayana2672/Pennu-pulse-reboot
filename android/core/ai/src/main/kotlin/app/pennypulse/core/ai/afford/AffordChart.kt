package app.pennypulse.core.ai.afford

import app.pennypulse.core.actions.affordability.AffordAnswer
import app.pennypulse.core.ai.workflow.Visuals
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.FindingTemplates
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualMark
import app.pennypulse.formats.VisualSpec

/**
 * The chart of the report card (LLD 24 N30, AF19): the month-end balance of the chosen way to pay, as the LLD 23 forecast line, with the
 * cushion as its limit line and a marker at each payment. It is built and drawn on the phone from the engine's own month-by-month balances;
 * none of its numbers goes to the model (AF-C9). Without a chosen way to pay, or when the spec does not validate, there is no chart.
 */
object AffordChart {
    private class Words(val title: String, val balance: String, val cushion: String, val today: String, val payment: String, val altBalance: String)

    private fun words(language: Language) = when (language) {
        Language.EN -> Words("Your balance, month by month", "Balance", "Cushion", "Today", "Payment", "Balance at the end of")
        Language.HINGLISH -> Words("Aapka balance, mahine ke hisaab se", "Balance", "Cushion", "Aaj", "Payment", "Balance mahine ke ant par")
        Language.HI -> Words("आपका बैलेंस, महीने दर महीने", "बैलेंस", "कुशन", "आज", "भुगतान", "महीने के अंत में बैलेंस")
    }

    fun spec(
        answer: AffordAnswer,
        language: Language,
        currentYear: Int,
    ): VisualSpec? {
        val decision = answer.decision
        val chosen = decision.chosen ?: return null
        val months = answer.pack.months.firstOrNull { it.index == decision.options.indexOf(chosen) }?.months?.takeIf { it.isNotEmpty() } ?: return null
        val w = words(language)
        fun day(date: java.time.LocalDate) = FindingTemplates.date(date, language, currentYear)
        val today = Point(day(answer.state.today), answer.state.opening)
        val ahead = listOf(today) + months.map { Point(day(it.monthEnd), it.balance) }
        val marks = chosen.payments.mapNotNull { p ->
            val at = months.indexOfFirst { it.monthEnd >= p.date }.takeIf { it >= 0 }?.plus(1) ?: return@mapNotNull null
            VisualMark("${w.payment} ${day(p.date)}", at)
        }.distinctBy { it.index }.take(MAX_MARKS)
        val cushion = answer.state.cushionKept.amount
        val series = buildList {
            add(Series(w.balance, points = listOf(today)))
            add(Series(w.balance, Series.ROLE_FORECAST, points = ahead))
            if (cushion > 0) add(Series(w.cushion, Series.ROLE_LIMIT, points = listOf(Point(ahead.last().x, cushion))))
        }
        val alt = buildList {
            add(w.title)
            months.forEach { add("${w.altBalance} ${day(it.monthEnd)}: ${MoneyFormatter.format(Money(it.balance))}") }
            if (cushion > 0) add("${w.cushion}: ${MoneyFormatter.format(Money(cushion))}")
            marks.forEach { add(it.label) }
        }.joinToString(". ")
        val spec = VisualSpec(
            v = VisualSpec.FORECAST_VERSION,
            kind = VisualKind.LINE,
            title = w.title,
            unit = Visuals.UNIT_MONEY,
            series = series,
            xAxis = "TIME",
            alt = alt,
            variant = VisualSpec.VARIANT_FORECAST,
            todayIndex = 0,
            todayLabel = w.today,
            marks = marks,
        )
        return spec.takeIf { it.validate().isEmpty() }
    }

    private const val MAX_MARKS = 12
}
