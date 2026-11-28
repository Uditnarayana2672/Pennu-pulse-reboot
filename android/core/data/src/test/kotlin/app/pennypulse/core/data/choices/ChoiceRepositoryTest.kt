package app.pennypulse.core.data.choices

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.review.ProposalJson
import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.behaviour.SpendChoiceData
import app.pennypulse.domain.behaviour.SpendPreference
import app.pennypulse.domain.review.ChoiceProposal
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P17 part G on a real database: the three choice tables and their review rows. Invented test values. */
@RunWith(RobolectricTestRunner::class)
class ChoiceRepositoryTest {
    private val db = newDb()
    private val store = RoomSpendChoiceStore(db, clockOn("2026-08-11"), SeqIds("c"))

    @After fun close() = db.close()

    private val usual = SpendPreference(PreferenceTarget.CATEGORY, "cat", PreferenceValue.Flexibility(4), null)
    private val name = BehaviourLabel("p|cat|a|-|any|1", LabelKind.PATTERN, "office tea")

    @Test fun aSecondAnswerReplacesTheFirstAndTheTwoScopesStayApart() = runBlocking {
        store.savePreference(usual)
        store.savePreference(usual.copy(value = PreferenceValue.Protect))
        store.savePreference(usual.copy(periodId = "period"))
        assertEquals(setOf(usual.copy(value = PreferenceValue.Protect), usual.copy(periodId = "period")), store.load().preferences.toSet())
    }

    @Test fun removingPutsThingsBackAndSavingAgainRevives() = runBlocking {
        store.savePreference(usual)
        store.saveLabel(name)
        store.dismiss(name.signature)
        store.removePreference(usual.target, usual.key, usual.periodId)
        store.removeLabel(name.signature, name.kind)
        store.restore(name.signature)
        assertEquals(SpendChoiceData(), store.load())
        store.savePreference(usual)
        store.dismiss(name.signature)
        assertEquals(listOf(usual), store.load().preferences)
        assertEquals(listOf(name.signature), store.load().dismissals.map { it.signature })
    }

    @Test fun forgetAllClearsTheThreeTables() = runBlocking {
        store.savePreference(usual)
        store.saveLabel(name)
        store.dismiss("o|2026-08-01|cat")
        store.clear()
        assertEquals(SpendChoiceData(), store.load())
    }

    @Test fun everyChoiceRowComesBackFromTheReviewList() {
        val rows = listOf(
            ChoiceProposal.Preference("1", usual.copy(periodId = "period"), "Food: keep", "keep it"),
            ChoiceProposal.Label("2", name, "Call it office tea"),
            ChoiceProposal.Dismiss("3", name.signature, "Don't show it again"),
        )
        assertEquals(rows, rows.map { ProposalJson.decode(it.id, it.actionName, ProposalJson.encode(it)) })
    }
}
