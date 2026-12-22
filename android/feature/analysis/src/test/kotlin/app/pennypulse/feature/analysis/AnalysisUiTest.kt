package app.pennypulse.feature.analysis

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.pennypulse.core.ui.preview.PhoneFrame
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class AnalysisUiTest {
    @get:Rule val rule = createComposeRule()

    private fun show(state: AnalysisUiState, actions: AnalysisActions = AnalysisActions()) =
        rule.setContent { PhoneFrame { AnalysisContent(state, AnalysisFixtures.today, actions) } }

    @Test fun headerShowsThePeriodAndTheThreeTotals() {
        show(AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW))
        rule.onNodeWithText("28 Jul – 27 Aug").assertExists()
        rule.onNodeWithText("₹1,650.00").assertExists()
        rule.onNodeWithText("₹5,000.00").assertExists()
        rule.onNodeWithText("₹3,350.00").assertExists()
    }

    @Test fun overviewListsEveryCategoryWithAnExactShareThatAddsUpToOneHundred() {
        show(AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW))
        rule.onAllNodesWithText("Alpha")[0].assertExists()
        rule.onAllNodesWithText("No category")[0].assertExists()
        val shares = listOf("49.70%", "24.85%", "15.15%", "6.06%", "3.03%", "1.21%")
        shares.forEach { rule.onNodeWithText(it).assertExists() }
    }

    @Test fun theDropdownSwitchesPanes() {
        var picked: AnalysisPane? = null
        show(AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW), AnalysisActions(onPane = { picked = it }))
        rule.onNodeWithText("EXPENSE OVERVIEW").performClick()
        rule.onNodeWithText("Income Flow").performClick()
        assertEquals(AnalysisPane.INCOME_FLOW, picked)
    }

    @Test fun accountPaneNamesTheRowForTransactionsWithNoAccount() {
        show(AnalysisFixtures.ready(AnalysisPane.ACCOUNT))
        rule.onNodeWithText("No account").assertExists()
        rule.onNodeWithText("Alpha").assertExists()
    }

    @Test fun flowPaneShowsTheCalendarWithAbbreviatedAmounts() {
        show(AnalysisFixtures.ready(AnalysisPane.EXPENSE_FLOW))
        rule.onNodeWithText("Sun").assertExists()
        rule.onNodeWithText("−1.2k").assertExists()
        rule.onNodeWithText("−450").assertExists()
    }

    @Test fun twentyCategoriesGroupTheTailIntoOtherTwelve() {
        show(AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW, AnalysisFixtures.data(AnalysisFixtures.twentyCategories)))
        rule.onAllNodesWithText("Other (12)")[0].assertExists()
    }

    @Test fun anIncomePaneWithNoIncomeSaysSo() {
        show(AnalysisFixtures.ready(AnalysisPane.INCOME_OVERVIEW, AnalysisFixtures.data(incomes = emptyList())))
        rule.onNodeWithText("Nothing recorded in this period").assertExists()
    }

    @Test fun anEmptyPeriodOffersToAddATransaction() {
        var added = false
        show(AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW, AnalysisFixtures.data(emptyList(), emptyList())), AnalysisActions(onAdd = { added = true }))
        rule.onNodeWithText("Nothing recorded in this period").assertExists()
        rule.onNodeWithText("Add a transaction").performClick()
        assertEquals(true, added)
    }

    @Test fun aFailedLoadOffersARetry() {
        var retried = false
        show(AnalysisUiState(AnalysisLoad.Failed), AnalysisActions(onRetry = { retried = true }))
        rule.onNodeWithText("Try again").performClick()
        assertEquals(true, retried)
    }

    /** Udit, 22 Dec 2026: the forecast lives here, for the whole month or one category at a time. */
    @Test fun theForecastFollowsTheCategoryPicked() {
        show(AnalysisFixtures.running())
        rule.onNodeWithText("Month-end forecast").assertExists()
        rule.onNodeWithText("₹34,100").assertExists()
        rule.onNodeWithText("₹5,100 over", ignoreCase = true).assertExists()
        rule.onNode(hasText("Bravo") and isSelectable()).performClick()
        rule.onNodeWithText("₹7,000").assertExists()
        rule.onNodeWithText("₹2,000 to spare", ignoreCase = true).assertExists()
        rule.onNode(hasText("Charlie") and isSelectable()).performClick()
        rule.onNodeWithText("No limit set").assertExists()
        rule.onAllNodesWithText("Zulu").assertCountEquals(0) // nothing spent and no limit: no line to draw
    }

    @Test fun tooFewDaysShowsWhatIsSpentAndSaysWhy() {
        show(AnalysisFixtures.running(projected = false))
        rule.onNodeWithText("₹16,500").assertExists()
        rule.onNodeWithText("spent so far").assertExists()
        rule.onNodeWithText("A few more days of entries and the rest of the line appears", substring = true).assertExists()
    }

    @Test fun movingTooFastPlacesEachLimitOnTheDayItShouldHaveLastedTo() {
        show(AnalysisFixtures.running())
        rule.onNodeWithText("Moving too fast").assertExists()
        rule.onNodeWithText("8 days ahead").assertExists()
        rule.onNodeWithText("₹100 over").assertExists()
        rule.onNodeWithText("Nothing left until 27 Aug").assertExists()
    }

    @Test fun entriesWaitingForReviewAreSaidToBeLeftOut() {
        show(AnalysisFixtures.running().copy(waiting = 1))
        rule.onNodeWithText("1 entry under Records, To review isn't counted yet").assertExists()
    }

    @Test fun aPastPeriodHasNeither() {
        show(AnalysisFixtures.ready(AnalysisPane.EXPENSE_OVERVIEW))
        rule.onAllNodesWithText("Month-end forecast").assertCountEquals(0)
        rule.onAllNodesWithText("Moving too fast").assertCountEquals(0)
    }
}
