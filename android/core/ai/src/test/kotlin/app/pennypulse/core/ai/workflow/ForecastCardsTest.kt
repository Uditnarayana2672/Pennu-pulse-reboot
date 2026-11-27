package app.pennypulse.core.ai.workflow

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.BehaviourEngine
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.CategoryFacts
import app.pennypulse.domain.behaviour.LedgerSlice
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualSpec
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part E2: the LLD 23 §6.5 cards, with the limits Udit approved (28 Nov), read from the same forecast as the text. */
class ForecastCardsTest {
    private val rules = BehaviourRules()
    private val today = LocalDate.parse("2026-11-20")
    private val periods = (8..11).map { m -> PeriodSpan("p$m", LocalDate.of(2026, m, 1), LocalDate.of(2026, m, 1).plusMonths(1).minusDays(1)) }

    private var seq = 0

    private fun entry(date: LocalDate, rupees: Long, category: String, note: String? = null) =
        SpendEntry("c${++seq}", date, Money.rupees(rupees), category, category.replaceFirstChar(Char::uppercase), note, date)

    private fun days(from: String, to: String) = generateSequence(LocalDate.parse(from)) { it.plusDays(1) }.takeWhile { it <= LocalDate.parse(to) }.toList()

    private fun word(i: Int) = "${'a' + i / 26}${'a' + i % 26}"

    private val history = days("2026-08-01", "2026-11-20")

    /** Food and Travel run above their limits, Shopping is two purchases, and a coffee habit sits in Cafe, within its limit. */
    private val entries = history.mapIndexed { i, d -> entry(d, 300, "food", "meal ${word(i)}") } +
        history.mapIndexed { i, d -> entry(d, 200, "travel", "ride ${word(i)}") } +
        listOf(entry(LocalDate.parse("2026-11-08"), 2_600, "shopping", "jacket"), entry(LocalDate.parse("2026-11-15"), 1_700, "shopping", "shoes")) +
        days("2026-10-26", "2026-11-20").filter { it.dayOfWeek.value in setOf(1, 3, 5) }.map { entry(it, 35, "cafe", "namma coffee") }

    private fun category(id: String, limit: Long) = id to CategoryFacts(id, id.replaceFirstChar(Char::uppercase), id, 3, Money.rupees(limit))

    private val categories = mapOf(category("food", 6_000), category("travel", 5_000), category("shopping", 3_000), category("cafe", 5_000))

    private fun analyse(frame: QuestionFrame = QuestionFrame(asks = setOf(SpendAsk.FORECAST)), limits: Map<String, CategoryFacts> = categories): Analysis =
        checkNotNull(BehaviourEngine().analyse(LedgerSlice(periods, entries, limits), frame, today, rules))

    private fun cards(a: Analysis, language: Language = Language.EN) = ForecastCards.all(a, rules.forecast, language, 2026)

    private fun List<VisualSpec>.of(variant: String) = filter { it.variant == variant }

    private fun List<VisualSpec>.categoryCards() = filter { it.badge != null }

    @Test fun theCardsComeInOrderWithAtMostTwoCategoriesAndOneHabit() {
        val a = analyse()
        assertTrue(checkNotNull(a.forecast).categories.count { it.trajectory.over } >= 3)
        val cards = cards(a)
        assertEquals(
            listOf("forecast", "split", "forecast", "forecast", "habit", "changes"),
            cards.map { it.variant },
        )
        cards.forEach { assertEquals(emptyList(), it.validate(), it.title) }
        assertEquals(2, cards.categoryCards().size)
        cards.forEach { assertEquals(it, VisualCodec.decode(VisualCodec.encode(it))) }
    }

    @Test fun theSplitBarAddsUpToTheExcessAndCategoryCardsEndAtTheirForecast() {
        val a = analyse()
        val forecast = checkNotNull(a.forecast)
        val cards = cards(a)
        val split = cards.of(VisualSpec.VARIANT_SPLIT).single()
        val breakdown = checkNotNull(forecast.breakdown)
        val back = (-breakdown.other.minor).coerceAtLeast(0)
        assertEquals(breakdown.excess.minor, split.series.single().points.sumOf { it.y } - back)
        cards.categoryCards().zip(forecast.categories).forEach { (card, category) ->
            assertEquals(category.name, card.title)
            assertEquals(category.trajectory.total.minor, card.series[1].points.last().y)
            assertNull(card.todayLabel)
        }
        val shopping = cards.categoryCards().firstOrNull { it.title == "Shopping" }
        if (shopping != null) {
            assertEquals("Over limit", shopping.badge)
            assertEquals("From 2 purchases: 8 Nov ₹2,600 · 15 Nov ₹1,700", shopping.lines.first())
        }
    }

    @Test fun theHabitCardIsTheCalendarOfTheDaysItWasPaid() {
        val a = analyse()
        val card = cards(a).of(VisualSpec.VARIANT_HABIT).single()
        val habit = checkNotNull(a.forecast).materialHabits(rules.forecast).maxBy { it.monthEnd }
        assertEquals(listOf(habit.soFar.minor, habit.remaining.minor, habit.monthEnd.minor), card.stats.map { it.value })
        assertEquals(30, card.series.single().points.size)
        assertEquals(19, card.todayIndex)
        assertEquals(6, card.leadingBlanks, "1 Nov 2026 is a Sunday")
        assertEquals(habit.soFar.minor, card.series.single().points.sumOf { it.y })
        assertTrue(card.series.single().points.drop(20).all { it.y == 0L }, "nothing after today is shown as paid")
    }

    @Test fun theChangesListsEachSavingLargestFirstAndNeverCountsARupeeTwice() {
        val a = analyse()
        val forecast = checkNotNull(a.forecast)
        val card = cards(a).of(VisualSpec.VARIANT_CHANGES).single()
        val savings = card.series.single().points.map { it.y }
        assertEquals(savings.sortedDescending(), savings)
        val combined = checkNotNull(forecast.combined)
        assertTrue(card.lines.first().endsWith("save ${MoneyFormatter.format(combined.saving)}"), card.lines.toString())
        assertTrue(card.series.single().points.all { it.x.startsWith("If ") })
        assertTrue("should" !in card.alt)
    }

    @Test fun withinBudgetThereIsOnlyTheChart() {
        val roomy = mapOf(category("food", 60_000), category("travel", 60_000), category("shopping", 60_000), category("cafe", 60_000))
        val only = cards(analyse(limits = roomy)).single()
        assertEquals(VisualKind.LINE, only.kind)
        assertNull(only.badge)
    }

    @Test fun aQuestionAboutOneCategoryHasNoSecondChartOfIt() {
        val cards = cards(analyse(QuestionFrame(asks = setOf(SpendAsk.FORECAST), categoryIds = setOf("food"))))
        assertTrue(cards.categoryCards().isEmpty())
        assertTrue(cards.of(VisualSpec.VARIANT_SPLIT).isEmpty())
        assertNotNull(cards.of(VisualSpec.VARIANT_CHANGES).singleOrNull())
    }

    @Test fun everyCardIsWrittenInThreeLanguagesWithNothingLeftToFill() {
        val a = analyse()
        for (language in Language.entries) {
            cards(a, language).forEach { card ->
                val texts = listOfNotNull(card.title, card.subtitle, card.badge, card.note, card.alt) + card.lines + card.stats.map { it.label } +
                    card.series.filter { card.variant != VisualSpec.VARIANT_CHANGES }.map { it.name } + card.series.flatMap { s -> s.points.map { it.x } }
                assertTrue(texts.none { '{' in it }, "${language.stored} ${card.variant}: $texts")
            }
        }
    }
}
