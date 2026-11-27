package app.pennypulse.core.ai.workflow

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.BehaviourEngine
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.CategoryFacts
import app.pennypulse.domain.behaviour.FindingSlots
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.LedgerSlice
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.WhatIf
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualSpec
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part E: the forecast chart and the forecast sentences read one result (LLD 23 §6.4), with an accessible summary. */
class ForecastVisualTest {
    private val periods = (8..11).map { m -> PeriodSpan("p$m", LocalDate.of(2026, m, 1), LocalDate.of(2026, m, 1).plusMonths(1).minusDays(1)) }

    private fun days(from: String, to: String) = generateSequence(LocalDate.parse(from)) { it.plusDays(1) }.takeWhile { it <= LocalDate.parse(to) }.toList()

    private var seq = 0

    private fun entry(date: LocalDate, rupees: Long, category: String, note: String? = null) =
        SpendEntry("v${++seq}", date, Money.rupees(rupees), category, category.replaceFirstChar(Char::uppercase), note, date)

    private fun word(i: Int) = "${'a' + i / 26}${'a' + i % 26}"

    private val entries = days("2026-08-01", "2026-11-24").mapIndexed { i, day -> entry(day, 500, "food", "buy ${word(i)}") } +
        (8..10).map { entry(LocalDate.of(2026, it, 28), 1_500, "bills") }

    private val categories = mapOf(
        "food" to CategoryFacts("food", "Food", "food", 3, Money.rupees(14_000)),
        "bills" to CategoryFacts("bills", "Bills", "bills", 2, Money.rupees(1_500)),
    )

    private fun analyse(frame: QuestionFrame, list: List<SpendEntry> = entries): Analysis =
        checkNotNull(BehaviourEngine().analyse(LedgerSlice(periods, list, categories), frame, LocalDate.parse("2026-11-24"), BehaviourRules()))

    private val forecast = QuestionFrame(asks = setOf(SpendAsk.FORECAST))

    private fun VisualSpec.end(role: String) = series.single { it.role == role }.points.last().y

    private fun amountIn(a: Analysis, type: FindingType, key: String) =
        (a.findings.first { it.type == type }.metrics.getValue(key) as FindingValue.Amount).money.minor

    @Test fun theChartEndsWhereTheTextDoes() {
        val a = analyse(forecast.copy(whatIfs = listOf(WhatIf.MoreOccasion(Money.rupees(3_000)))))
        val result = checkNotNull(a.forecast)
        val spec = checkNotNull(ForecastVisual.spec(result, Language.EN, 2026))
        assertEquals(emptyList(), spec.validate())
        assertEquals(amountIn(a, FindingType.FORECAST, "total"), spec.end(Series.ROLE_FORECAST))
        assertEquals(amountIn(a, FindingType.WHAT_IF, "total"), spec.end(Series.ROLE_WHAT_IF))
        assertEquals(amountIn(a, FindingType.FORECAST, "plan"), spec.end(Series.ROLE_LIMIT))
        assertEquals(result.scope.actual.minor, spec.series.first().points.last().y)
        assertEquals(23, spec.todayIndex)
        // The bill's mark sits on its own day: 28 Nov is axis position 27.
        assertEquals(listOf(27), spec.marks.map { it.index })
        assertEquals("Bills ₹1,500 due 28 Nov", spec.marks.single().label)
    }

    @Test fun theSummaryForScreenReadersSaysEveryFigureTheChartShows() {
        val a = analyse(forecast)
        val result = checkNotNull(a.forecast)
        val alt = checkNotNull(ForecastVisual.spec(result, Language.EN, 2026)).alt
        for (money in listOf(result.scope.actual, result.scope.total, checkNotNull(result.scope.plan))) {
            assertTrue(FindingSlots.Plain.money("F1", "x", money) in alt, alt)
        }
        assertTrue("Bills ₹1,500 due 28 Nov" in alt, alt)
        Language.entries.forEach { language ->
            val spec = checkNotNull(ForecastVisual.spec(result, language, 2026))
            assertTrue('{' !in spec.alt && '{' !in spec.title && spec.marks.none { '{' in it.label })
        }
    }

    @Test fun tooLittleLoggedDrawsWhatIsKnownAndSaysSo() {
        val few = listOf(entry(LocalDate.parse("2026-11-03"), 400, "food"), entry(LocalDate.parse("2026-11-20"), 300, "food"))
        val spec = checkNotNull(ForecastVisual.spec(checkNotNull(analyse(forecast, few).forecast), Language.EN, 2026))
        assertTrue(spec.series.none { it.role == Series.ROLE_FORECAST || it.role == Series.ROLE_WHAT_IF })
        assertEquals("Not enough logged days to project the rest", spec.note)
        assertNull(spec.marks.singleOrNull()?.index)
    }

    @Test fun aCategoryChartIsNamedAndShowsItsOwnBudget() {
        val spec = checkNotNull(ForecastVisual.spec(checkNotNull(analyse(forecast.copy(categoryIds = setOf("food"))).forecast), Language.EN, 2026))
        assertEquals("Where Food is heading", spec.title)
        assertEquals(1_400_000, spec.end(Series.ROLE_LIMIT))
        assertTrue(spec.marks.isEmpty(), "bills are outside Food")
    }
}
