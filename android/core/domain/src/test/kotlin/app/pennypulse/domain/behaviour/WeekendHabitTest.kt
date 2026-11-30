package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.BehaviourFixtures.analyse
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.behaviour.BehaviourFixtures.slice
import app.pennypulse.domain.money.Money
import java.time.DayOfWeek
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A habit seen only on Saturdays and Sundays is expected only on them. Found on a phone on 29 Nov 2026: a "weekend dinner" habit
 * was expected to add money when only Monday the 30th was left.
 */
class WeekendHabitTest {
    private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    private fun word(i: Int) = "${'a' + i / 26}${'a' + i % 26}"

    private val dinners = Coverage.days(d("2026-11-01"), d("2026-11-29")).filter { it.dayOfWeek in weekend }
        .map { e(it.toString(), 450, "food", "weekend dinner") }

    private val filler = Coverage.days(d("2026-11-01"), d("2026-11-29"))
        .mapIndexed { i, day -> e(day.toString(), 20, "other", "misc ${word(i)}") }

    private fun answer(today: String, choices: SpendChoiceData = SpendChoiceData()) = analyse(
        slice(dinners.filter { it.date <= d(today) } + filler.filter { it.date <= d(today) }, cat("food", 3_000), cat("other"))
            .copy(choices = choices),
        QuestionFrame(asks = setOf(SpendAsk.PATTERNS, SpendAsk.FORECAST, SpendAsk.WHAT_IF, SpendAsk.CUT)),
        today,
    )

    private fun habit(a: Analysis) = checkNotNull(a.forecast).habits.single { it.categoryName.equals("food", ignoreCase = true) }

    @Test fun withOnlyAMondayLeftNothingMoreIsExpected() {
        val a = answer("2026-11-29")
        assertEquals(DayType.WEEKENDS, habit(a).routine.dayType)
        assertEquals(Money.ZERO, habit(a).remaining)
        assertEquals(0, habit(a).expectedTimes)
        assertTrue(a.findings.none { it.type == FindingType.HABIT_AHEAD && it.pattern == habit(a).routine.signature }, a.en().toString())
        assertTrue(a.en().none { "₹0 more" in it }, a.en().toString())
        assertTrue(a.en().any { "weekend days (8)" in it }, a.en().toString())
    }

    /** The habit isn't fixed or kept; there is just no weekend left for it. */
    @Test fun whatCanIDoSaysItIsNotExpectedAgainRatherThanFixed() {
        val said = answer("2026-11-29").en()
        assertTrue(said.any { "none that could change is expected again" in it }, said.toString())
        assertTrue(said.none { "fixed or something you keep" in it }, said.toString())
    }

    /** Friday the 20th: of the ten days left, only 21, 22, 28 and 29 can hold it, and it came on every weekend day so far. */
    @Test fun onlyTheWeekendsLeftAreForecast() {
        val ahead = habit(answer("2026-11-20"))
        assertEquals(4, ahead.remainingDays)
        assertEquals(4, ahead.expectedTimes)
        assertEquals(Money.rupees(1_800), ahead.remaining)
    }

    /** Before weekends were told apart, such a habit's saved choices were kept under "any day". They still apply to it. */
    @Test fun aChoiceSavedBeforeWeekendsWereToldApartStillApplies() {
        val signature = habit(answer("2026-11-20")).routine.signature
        val old = checkNotNull(PatternSignature.parse(signature)).copy(dayType = DayType.ANY).value
        val kept =
            habit(
                answer(
                    "2026-11-20",
                    SpendChoiceData(preferences = listOf(SpendPreference(PreferenceTarget.PATTERN, old, PreferenceValue.Protect, periodId = null))),
                ),
            )
        assertEquals(false, kept.flexible)
        assertTrue(SpendChoiceData(dismissals = listOf(Dismissal(old))).hidden(signature, d("2026-11-20")))
        assertEquals("brunch", SpendChoiceData(labels = listOf(BehaviourLabel(old, LabelKind.PATTERN, "brunch"))).label(signature))
    }
}
