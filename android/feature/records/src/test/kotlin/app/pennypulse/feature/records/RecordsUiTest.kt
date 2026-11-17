package app.pennypulse.feature.records

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.SHEET_HANDLE_TAG
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.RecordFilter
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.MoneyFormatter
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class RecordsUiTest {
    @get:Rule val rule = createComposeRule()

    private val base = RecordsUiState(data = RecordsFixtures.data(), today = RecordsFixtures.today)
    private val food get() = base.data!!.model.days.flatMap { it.rows }.first { it.txn.categoryName == "Food" }

    private fun show(state: RecordsUiState, actions: RecordsActions = RecordsActions()) = rule.setContent { PhoneFrame { RecordsContent(state, actions) } }

    @Test fun summaryAndSubLineMatchTheCompsSeed() {
        show(base)
        rule.onNodeWithText("₹17,823").assertExists()
        rule.onNodeWithText("₹26,250").assertExists()
        rule.onNodeWithText("₹8,427").assertExists()
        rule.onNodeWithText("27 transactions · logged on 14 of 15 days so far").assertExists()
        rule.onNodeWithText("28 Jul – 27 Aug").assertExists()
    }

    /** P7 §0.1.1: the subtitle is the note, else the account; never merchant or "why". */
    @Test fun daysAreNewestFirstWithTotalsAndRowsShowTheNoteElseTheAccount() {
        show(base)
        rule.onNodeWithText("Mon 10 Aug").assertExists()
        rule.onAllNodesWithText("−₹450.00")[0].assertExists()
        rule.onAllNodesWithText("Rasoi Kitchen")[0].assertExists()
        rule.onAllNodesWithText("HDFC")[0].assertExists()
        rule.onAllNodesWithText("impulse", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("No details").assertCountEquals(0)
    }

    @Test fun aTransferShowsOnceAsOneRowAndNeverInTheDayTotal() {
        show(base.copy(data = RecordsFixtures.data(RecordsFixtures.txns + RecordsFixtures.transfer)))
        rule.onAllNodesWithText("Transfer").assertCountEquals(1)
        rule.onNodeWithText("HDFC → Cash · not spending").assertExists()
        rule.onNodeWithText("Today · Tue 11 Aug").assertExists()
    }

    @Test fun anEmptyPeriodOffersToLogAnExpense() {
        var logged = false
        show(base.copy(data = RecordsFixtures.data(emptyList())), RecordsActions(onLogExpense = { logged = true }))
        rule.onNodeWithText("Nothing logged this period").assertExists()
        rule.onNodeWithText("This screen fills itself in as you log. Five seconds a time.").assertExists()
        rule.onNodeWithText("0 transactions · logged on 0 of 15 days so far").assertExists()
        rule.onNodeWithText("Log an expense").performClick()
        assertEquals(true, logged)
    }

    @Test fun aRowOpensItsSheetWithTheFieldsOfSRE7() {
        var opened: String? = null
        show(base, RecordsActions(onOpen = { opened = it }))
        rule.onAllNodesWithText("Food")[0].performClick()
        assertEquals(food.txn.id, opened)
    }

    /** P7 §0.1.2: amount, date, category row, then exactly Note, Paid from and Date. */
    @Test fun theSheetShowsNotePaidFromAndDateOnly() {
        show(base.copy(selected = food))
        rule.onNodeWithText("Expense · WANTS").assertExists()
        listOf("Note", "Paid from", "Date").forEach { rule.onNodeWithText(it).assertExists() }
        listOf("Merchant", "Logged on", "Source", "Version", "Account").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        rule.onNodeWithText("Deleting is a soft delete — your streak stays as it is.").assertExists()
    }

    @Test fun aTransferSheetNamesFromAndTo() {
        val transferRow = RecordsFixtures.data(RecordsFixtures.transfer).model.days.single().rows.single()
        show(base.copy(selected = transferRow))
        rule.onNodeWithText("HDFC → Cash").assertExists()
        rule.onNodeWithText("Transfer · not counted as spending").assertExists()
        listOf("From", "To", "Date").forEach { rule.onNodeWithText(it).assertExists() }
    }

    /** P7 §0.1.3: Edit + Delete only; Duplicate is gone. */
    @Test fun theSheetOffersEditAndDeleteOnly() {
        var edit = false
        var ask = false
        show(base.copy(selected = food), RecordsActions(onEdit = { edit = true }, onAskDelete = { ask = true }))
        rule.onNodeWithText("Edit").performClick()
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onAllNodesWithContentDescription("Duplicate").assertCountEquals(0)
        rule.onAllNodesWithText("Duplicate").assertCountEquals(0)
        assertEquals(listOf(true, true), listOf(edit, ask))
    }

    /** P7 §0.1.4: the question, `Category · −₹amount · Day dd Mon`, a quiet No and a red Yes. */
    @Test fun deleteConfirmNamesTheTransactionAndNoKeepsYesDeletes() {
        var kept = false
        var deleted = false
        show(base.copy(selected = food, confirmDelete = true), RecordsActions(onKeep = { kept = true }, onDelete = { deleted = true }))
        rule.onNodeWithText("Delete this transaction?").assertExists()
        rule.onNodeWithText("Food · −${MoneyFormatter.formatExact(food.txn.amount)} · ${DateLabels.weekdayDayMonth(food.txn.occurredOn)}").assertExists()
        rule.onNodeWithText("No").performClick()
        assertEquals(true, kept)
        rule.onNodeWithText("Yes").performClick()
        assertEquals(true, deleted)
    }

    /** P7 §0.1.5: dragging the handle past ~100dp dismisses; a shorter drag snaps back. */
    @Test fun dragPastTheThresholdDismissesAndAShortDragSnapsBack() {
        var closed = 0
        show(base.copy(selected = food), RecordsActions(onClose = { closed++ }))
        val handle = rule.onNodeWithTag(SHEET_HANDLE_TAG, useUnmergedTree = true)
        handle.performTouchInput { swipe(center, center.copy(y = center.y + 60.dp.toPx()), durationMillis = 600) }
        rule.waitForIdle()
        assertEquals(0, closed)
        handle.assertExists()
        handle.performTouchInput { swipe(center, center.copy(y = center.y + 160.dp.toPx()), durationMillis = 600) }
        rule.waitForIdle()
        assertEquals(1, closed)
    }

    /** P8 part A: the chips filter the days but never the summary card or the count line. */
    @Test fun chipsFilterTheDaysButNotTheSummary() {
        var picked: RecordFilter? = null
        show(base.copy(filter = RecordFilter.EXPENSE), RecordsActions(onFilter = { picked = it }))
        rule.onNodeWithText("₹26,250").assertExists() // income in the summary card stays
        rule.onNodeWithText("27 transactions · logged on 14 of 15 days so far").assertExists()
        rule.onAllNodesWithText("Salary").assertCountEquals(0)
        rule.onNode(hasText("Income") and hasClickAction()).performClick()
        assertEquals(RecordFilter.INCOME, picked)
    }

    @Test fun anEmptyChipSaysSo() {
        val expensesOnly = RecordsFixtures.data(RecordsFixtures.txns.filter { it.direction == "out" })
        show(base.copy(data = expensesOnly, filter = RecordFilter.INCOME))
        rule.onNodeWithText("No income logged this period.").assertExists()
        rule.onAllNodesWithText("Nothing logged this period").assertCountEquals(0)
    }
}
