package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.money.Money
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part G (LLD 23 §7, §10): choices, names and hidden items as the engine applies them. */
class SpendChoiceEngineTest {
    private val today = "2026-11-20"

    /** "lunch" ₹180 and "tea" ₹100 every weekday, plus a one-off, against ₹8,000. */
    private val entries = Coverage.days(d("2026-11-02"), d(today)).filter { it.dayOfWeek.value <= 5 }
        .flatMap { listOf(e(it.toString(), 180, "food", "lunch"), e(it.toString(), 100, "food", "tea")) } +
        e("2026-11-14", 3_400, "food", "party order")

    /** [own]: a category the user made, with nothing said about it. */
    private fun slice(choices: SpendChoiceData = SpendChoiceData(), own: Boolean = false) = BehaviourFixtures.slice(
        entries,
        if (own) CategoryFacts("food", "Food", null, 3, Money.rupees(8_000)) else cat("food", 8_000),
    ).copy(choices = choices)

    private fun analyse(slice: LedgerSlice, vararg asks: SpendAsk) =
        BehaviourFixtures.analyse(slice, QuestionFrame(asks = asks.toSet(), categoryIds = setOf("food")), today)

    private fun cut(slice: LedgerSlice) = analyse(slice, SpendAsk.FORECAST, SpendAsk.WHAT_IF, SpendAsk.CUT)

    private fun signature(name: String) = checkNotNull(analyse(slice(), SpendAsk.FORECAST).forecast).habits
        .first { it.routine.shownAs == RoutineKey.Words(name) }.routine.signature

    private fun prefers(signature: String, value: PreferenceValue, period: String? = null) =
        SpendChoiceData(listOf(SpendPreference(PreferenceTarget.PATTERN, signature, value, period)))

    @Test fun aTemplatesOwnValueIsADefaultSoSuggestionsNeedNoQuestionAndSayWhatTheyCover() {
        val a = cut(slice())
        assertNull(a.cutQuestion)
        assertTrue(a.en().any { it.startsWith("If your \"lunch\" payments came half as often") }, a.en().toString())
        assertTrue(a.en().any { it.endsWith("the ₹1,280 you're heading over would be covered.") }, a.en().toString())
    }

    @Test fun aCategoryTheUserMadeIsAskedAboutOnlyWhenActionsAreAskedFor() {
        assertNull(analyse(slice(own = true), SpendAsk.OVERRUN, SpendAsk.WHY, SpendAsk.PATTERNS).cutQuestion)
        val a = cut(slice(own = true))
        assertEquals(RoutineKey.Words("lunch"), assertNotNull(a.cutQuestion).routine.shownAs)
        assertTrue(a.findings.none { it.type == FindingType.CUT_OPTION }, "nothing unknown is suggested before it is asked")
    }

    @Test fun aKeptHabitIsNeverSuggestedOrOfferedAsAWhatIf() {
        val lunch = signature("lunch")
        val a = cut(slice(prefers(lunch, PreferenceValue.Protect)))
        assertTrue(a.findings.none { it.pattern == lunch && it.type == FindingType.CUT_OPTION })
        val forecast = checkNotNull(a.forecast)
        val kept = forecast.habits.first { it.routine.signature == lunch }
        assertFalse(kept.flexible)
        assertTrue(forecast.scenarios.none { it.habitId == kept.id })
        assertEquals(checkNotNull(cut(slice()).forecast).scope.total, forecast.scope.total, "a choice changes no total")
    }

    @Test fun aChoiceForOnePeriodEndsWithItAndAUsualOneCarriesOn() {
        val lunch = signature("lunch")
        fun flexible(period: String?) = checkNotNull(cut(slice(prefers(lunch, PreferenceValue.Protect, period))).forecast)
            .habits.first { it.routine.signature == lunch }.flexible
        assertFalse(flexible("nov"))
        assertTrue(flexible("oct"), "last period's choice no longer applies")
        assertFalse(flexible(null))
    }

    @Test fun aHiddenHabitIsNotSaidAndStillCounts() {
        val lunch = signature("lunch")
        val hidden = SpendChoiceData(dismissals = listOf(Dismissal(lunch)))
        val a = cut(slice(hidden))
        assertTrue(a.findings.none { it.pattern == lunch }, a.findings.toString())
        assertTrue(checkNotNull(a.forecast).materialHabits(a.forecastRules).none { it.routine.signature == lunch }, "no habit card either")
        assertFalse(a.en().any { "lunch" in it }, a.en().toString())
        assertEquals(checkNotNull(cut(slice()).forecast).scope.total, checkNotNull(a.forecast).scope.total)
        assertTrue(a.findings.any { it.type == FindingType.FORECAST }, "totals and verdicts are never hidden")
    }

    @Test fun aConfirmedNameIsUsedAndNeverRewritesTheNote() {
        val lunch = signature("lunch")
        val a = cut(slice(SpendChoiceData(labels = listOf(BehaviourLabel(lunch, LabelKind.PATTERN, "office lunch")))))
        assertTrue(a.en().any { "your \"office lunch\" payments" in it }, a.en().toString())
        assertTrue(a.entries.none { it.note == "office lunch" })
        assertEquals(lunch, checkNotNull(a.forecast).habits.first().routine.signature, "the name doesn't change the signature")
    }

    @Test fun aSignatureStillMatchesAfterOneStepOfDriftAndNoFurther() {
        val stored = PatternSignature("food", "d:lunch", 26, DayType.WEEKDAYS, 4)
        fun match(other: PatternSignature) = PatternSignature.match(other.value, listOf(stored.value))
        assertEquals(stored.value, match(stored))
        assertEquals(stored.value, match(stored.copy(timeBucket = 27)))
        assertEquals(stored.value, match(stored.copy(band = 3)))
        assertNull(match(stored.copy(timeBucket = 28)))
        assertNull(match(stored.copy(timeBucket = 27, band = 6)))
        assertNull(match(stored.copy(categoryId = "transport")))
        assertNull(match(stored.copy(dayType = DayType.ANY)))
        assertEquals(stored, PatternSignature.parse(stored.value))
    }

    @Test fun everyCutSentenceRendersInThreeLanguages() {
        val a = cut(slice())
        Language.entries.forEach { language -> a.facts(language, FindingSlots.Plain, 2026).forEach { assertFalse("{" in it, it) } }
        ChoiceTemplates.KEYS.forEach { key -> Language.entries.forEach { assertNotNull(ChoiceTemplates.text(key, it), "$key $it") } }
    }
}
