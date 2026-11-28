package app.pennypulse.domain.behaviour

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** P17 part G, LLD 23 §7.1 and §7.4: which choice wins, what carries forward, and what is never suggested. */
class SpendChoicesTest {
    private val food = Candidate("food", "nov", pattern = "food|snack", seededFlexibility = 4)

    private fun pref(target: PreferenceTarget, value: PreferenceValue, periodId: String? = null) =
        SpendPreference(target, if (target == PreferenceTarget.PATTERN) "food|snack" else "food", value, periodId)

    private fun level(n: Int) = PreferenceValue.Flexibility(n)

    @Test fun theMostSpecificThingTheUserSaidWins() {
        val said = mutableListOf(pref(PreferenceTarget.CATEGORY, level(2)))
        fun flexibility(candidate: Candidate = food) = SpendChoices.resolve(candidate, said).flexibility
        assertEquals(2, flexibility(), "category usually beats the seeded default")
        assertEquals(3, flexibility(food.copy(periodOverride = 3)), "this period's limit override beats the usual")
        said += pref(PreferenceTarget.CATEGORY, level(5), "nov")
        assertEquals(5, flexibility(food.copy(periodOverride = 3)), "a category choice for this period beats the override")
        said += pref(PreferenceTarget.PATTERN, level(4))
        assertEquals(4, flexibility(), "pattern usually beats any category choice")
        said += pref(PreferenceTarget.PATTERN, level(1), "nov")
        assertEquals(1, flexibility(), "pattern this period beats everything the user said")
        assertEquals(ChoiceSource.USER, SpendChoices.resolve(food, said).source)
    }

    @Test fun protectThisMonthExpiresWithTheMonth() {
        val said = listOf(pref(PreferenceTarget.CATEGORY, PreferenceValue.Protect, "nov"))
        assertTrue(SpendChoices.resolve(food, said).protected)
        assertFalse(SpendChoices.resolve(food, said).canCut)
        val december = SpendChoices.resolve(food.copy(periodId = "dec"), said)
        assertFalse(december.protected)
        assertEquals(ChoiceSource.DEFAULT, december.source)
    }

    @Test fun aUsualChoiceCarriesForwardAndALimitOverrideDoesNot() {
        val said = listOf(pref(PreferenceTarget.CATEGORY, level(5)))
        assertEquals(5, SpendChoices.resolve(food.copy(periodId = "mar"), said).flexibility)
        // November's override applies to November only: nothing turns it into a usual choice (existing overrides aren't migrated).
        assertEquals(2, SpendChoices.resolve(food.copy(periodOverride = 2), emptyList()).flexibility)
        assertEquals(4, SpendChoices.resolve(food.copy(periodId = "dec"), emptyList()).flexibility)
    }

    @Test fun committedAndProtectedSpendingIsNeverACutCandidate() {
        val flexible = listOf(pref(PreferenceTarget.PATTERN, level(5)))
        val committed = SpendChoices.resolve(food.copy(committed = true), flexible)
        assertEquals(ChoiceSource.COMMITTED, committed.source)
        assertFalse(committed.canCut)
        val family = SpendChoices.resolve(food.copy(seededProtected = true), emptyList())
        assertFalse(family.canCut)
        assertEquals(ChoiceSource.DEFAULT, family.source, "a default is never shown as something the user said")
        // The user may unprotect it themselves.
        assertTrue(SpendChoices.resolve(food.copy(seededProtected = true), flexible).canCut)
    }

    @Test fun withNothingKnownItMustBeAskedAndIsNotSuggested() {
        val unknown = SpendChoices.resolve(Candidate("own", "nov"), emptyList())
        assertTrue(unknown.mustAsk)
        assertFalse(unknown.canCut)
        assertNull(unknown.flexibility)
    }

    @Test fun storedValuesRoundTripAndAnythingElseIsIgnored() {
        listOf(level(1), level(5), PreferenceValue.Protect).forEach { assertEquals(it, PreferenceValue.parse(it.stored)) }
        listOf("0", "6", "", "yes").forEach { assertNull(PreferenceValue.parse(it), it) }
    }
}
