package app.pennypulse.feature.records

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pennypulse.core.ui.preview.PhoneFrame
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * S-RE-1..10 as seen on screen. Each list row merges its texts into one clickable node, so a row is found by any of its texts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class RecordsUiTest {
    @get:Rule val rule = createComposeRule()

    private fun show(state: RecordsUiState, actions: RecordsActions = RecordsActions()) {
        rule.setContent { PhoneFrame { RecordsContent(state, actions, RecordsFixtures.zone) } }
    }

    @Test fun summaryShowsExpenseIncomeAndNetExcludingTransfers() {
        show(RecordsFixtures.state())
        rule.onNodeWithText("₹17,943").assertExists() // seed ₹17,823 + today's ₹120; the ₹2,000 transfer never counts
        rule.onNodeWithText("₹26,250").assertExists()
        rule.onNodeWithText("₹8,307").assertExists()
        rule.onNodeWithText("28 Jul – 27 Aug").assertExists()
    }

    @Test fun loggedLineCountsATransferOnceAndLoggedDaysOfDaysSoFar() {
        show(RecordsFixtures.state())
        rule.onNodeWithText("29 transactions · logged on 15 of 15 days so far").assertExists()
    }

    @Test fun oneTransactionUsesTheSingularLoggedLine() {
        show(RecordsFixtures.state(RecordsFixtures.todayTxns.take(1)))
        rule.onNodeWithText("1 transaction · logged on 1 of 15 days so far").assertExists()
    }

    @Test fun todaysGroupIsHeadedTodayWithItsExpenseTotalOnly() {
        show(RecordsFixtures.state())
        rule.onNodeWithText("Today · Tue 11 Aug").assertExists()
        // Day total and the row's amount: the transfer is not part of the day total.
        rule.onAllNodesWithText("−₹120").assertCountEquals(2)
        rule.onNodeWithText("Mon 10 Aug").assertExists() // an earlier day has no "Today" prefix
    }

    @Test fun aDayWithIncomeShowsBothSignedTotals() {
        show(RecordsFixtures.state())
        rule.onNodeWithText("Tue 28 Jul").performScrollTo().assertExists()
        rule.onNodeWithText("−₹7,140   +₹26,250").assertExists()
    }

    @Test fun aTransferShowsOnceAsItsOutgoingLegAndIsNotSpending() {
        show(RecordsFixtures.state())
        rule.onNodeWithText("HDFC → Cash · not spending").assertExists()
        rule.onAllNodesWithText("Cash → HDFC · not spending").assertCountEquals(0)
        rule.onAllNodesWithText("Transfer").assertCountEquals(1)
    }

    @Test fun anEntryRowShowsCategorySignedAmountAndMerchantWhySubLine() {
        show(RecordsFixtures.state())
        rule.onNodeWithText("Chai Point · impulse").assertExists()
        rule.onAllNodesWithText("−₹120").assertCountEquals(2) // the row, and today's total
    }

    @Test fun aRowWhoseCategoryWasHardDeletedRendersDeletedCategoryAndNoDetails() {
        show(RecordsFixtures.state(RecordsFixtures.todayTxns + RecordsFixtures.orphan))
        rule.onNodeWithText("Deleted category").assertExists()
        rule.onNodeWithText("No details").assertExists()
    }

    @Test fun anEmptyPeriodShowsTheEmptyCopyAndLogAnExpenseCallsTheAction() {
        var logged = false
        show(RecordsFixtures.emptyState(), RecordsActions(onLogExpense = { logged = true }))
        rule.onNodeWithText("Nothing logged this period").assertExists()
        rule.onNodeWithText("This screen fills itself in as you log. Five seconds a time.").assertExists()
        rule.onNodeWithText("0 transactions · logged on 0 of 15 days so far").assertExists()
        rule.onNodeWithText("Log an expense").performClick()
        assertTrue(logged)
    }

    @Test fun tappingARowOpensItById() {
        val opened = mutableListOf<String>()
        show(RecordsFixtures.state(), RecordsActions(onOpen = { opened += it }))
        rule.onNodeWithText("Chai Point · impulse").performClick()
        rule.onNodeWithText("HDFC → Cash · not spending").performClick()
        assertEquals(listOf("t-food", "t-tr-out"), opened)
    }

    @Test fun theSheetInViewModeShowsAmountWhenMetaFieldsAndFootnote() {
        show(RecordsFixtures.state().copy(detail = RecordsFixtures.expenseDetail))
        rule.onNodeWithText("₹120").assertExists()
        rule.onNodeWithText("today, 6:10 pm").assertExists()
        rule.onNodeWithText("Expense · WANTS · impulse").assertExists()
        rule.onNodeWithText("Account").assertExists()
        rule.onNodeWithText("Chai Point").assertExists()
        rule.onNodeWithText("Logged on").assertExists()
        rule.onNodeWithText("Source").assertExists()
        rule.onNodeWithText("v2").assertExists()
        rule.onNodeWithText("Deleting is a soft delete — it leaves your streak alone. Duplicating files a fresh copy dated today.").assertExists()
        rule.onNodeWithContentDescription("Duplicate").assertExists()
        rule.onNodeWithContentDescription("Delete").assertExists()
    }

    @Test fun aTransferCannotBeDuplicatedButCanBeDeleted_C24() {
        var deleted = false
        var duplicated = false
        show(
            RecordsFixtures.state().copy(detail = RecordsFixtures.transferDetail),
            RecordsActions(onDelete = { deleted = true }, onDuplicate = { duplicated = true }),
        )
        rule.onNodeWithText("HDFC → Cash").assertExists()
        rule.onNodeWithText("Transfer · excluded from every budget figure").assertExists()
        rule.onNodeWithText("both sides is_excluded").assertExists()
        rule.onNodeWithText("Deleting removes both sides of the transfer. A transfer can't be duplicated — log a new one instead.").assertExists()
        rule.onAllNodes(hasContentDescription("Duplicate")).assertCountEquals(0)
        rule.onNodeWithContentDescription("Delete").performClick()
        assertTrue(deleted && !duplicated)
    }

    @Test fun editModeShowsSaveChangesAndTheDateFootnote() {
        var saved = false
        show(
            RecordsFixtures.state().copy(detail = RecordsFixtures.expenseDetail, edit = RecordsFixtures.editForm()),
            RecordsActions(onSave = { saved = true }),
        )
        rule.onNodeWithText("Tue 11 Aug 2026").assertExists()
        rule.onNodeWithText(
            "Changing the date can move this into another budget period — the affected months are recalculated for you.",
        ).assertExists()
        rule.onNodeWithText("Save changes").performScrollTo().performClick()
        assertTrue(saved)
        rule.onAllNodesWithText("Enter an amount between ₹0.01 and ₹99,99,99,999").assertCountEquals(0)
    }

    @Test fun anAmountErrorShowsItsText() {
        show(RecordsFixtures.state().copy(detail = RecordsFixtures.expenseDetail, edit = RecordsFixtures.editForm(amount = "0", amountError = true)))
        rule.onNodeWithText("Enter an amount between ₹0.01 and ₹99,99,99,999").assertExists()
    }
}
