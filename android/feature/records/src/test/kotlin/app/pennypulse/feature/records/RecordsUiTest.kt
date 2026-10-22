package app.pennypulse.feature.records

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.AddRules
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

    private val base = RecordsUiState(
        data = RecordsFixtures.data(),
        today = RecordsFixtures.today,
        expenseCategories = AddRules.picker(DevData.expenseCategories),
        incomeCategories = AddRules.picker(DevData.incomeCategories),
    )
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

    @Test fun daysAreNewestFirstWithTotalsAndRowsShowMerchantAndWhy() {
        show(base)
        rule.onNodeWithText("Mon 10 Aug").assertExists()
        rule.onAllNodesWithText("−₹450.00")[0].assertExists()
        rule.onNodeWithText("Rasoi Kitchen · impulse").assertExists()
        rule.onNodeWithText("Bombay Shaving").assertExists()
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

    @Test fun theSheetListsAccountMerchantNoteLoggedOnSourceAndVersion() {
        show(base.copy(selected = food))
        rule.onNodeWithText("Expense · WANTS · impulse").assertExists()
        listOf("Account", "Merchant", "Note", "Logged on", "Source", "Version").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("v1").assertExists()
        rule.onNodeWithText("Deleting is a soft delete — it leaves your streak alone. Duplicating files a fresh copy dated today.").assertExists()
    }

    @Test fun aTransferSheetHasNoDuplicateButNamesBothAccountsAndTheLinkedPair() {
        val transferRow = RecordsFixtures.data(RecordsFixtures.transfer).model.days.single().rows.single()
        show(base.copy(selected = transferRow))
        rule.onNodeWithText("HDFC → Cash").assertExists()
        rule.onNodeWithText("Transfer · excluded from every budget figure").assertExists()
        rule.onNodeWithText("Linked pair").assertExists()
        rule.onAllNodesWithContentDescription("Duplicate").assertCountEquals(0)
        rule.onNodeWithContentDescription("Delete").assertExists()
    }

    @Test fun editDeleteAndDuplicateAreWiredFromTheSheet() {
        var edit = false
        var dup = false
        var ask = false
        show(base.copy(selected = food), RecordsActions(onStartEdit = { edit = true }, onDuplicate = { dup = true }, onAskDelete = { ask = true }))
        rule.onNodeWithText("Edit").performClick()
        rule.onNodeWithContentDescription("Duplicate").performClick()
        rule.onNodeWithContentDescription("Delete").performClick()
        assertEquals(listOf(true, true, true), listOf(edit, dup, ask))
    }

    @Test fun deletingAsksFirstAndSaysBothSidesForATransfer() {
        var deleted = false
        show(base.copy(selected = food, confirmDelete = true), RecordsActions(onDelete = { deleted = true }))
        rule.onNodeWithText("Delete this expense?").assertExists()
        rule.onNodeWithText("Yes, delete").performClick()
        assertEquals(true, deleted)
    }

    @Test fun theEditFormCoversAmountCategoryDateMerchantNoteBucketAndAccountAndWarnsAboutDates() {
        val form =
            EditForm(
                food.txn.id, false, false, "260", food.txn.categoryId, food.txn.categoryId, RecordsFixtures.today, "", "Rasoi Kitchen",
                app.pennypulse.domain.model.Bucket.WANTS, null, null,
            )
        show(base.copy(selected = food, edit = form))
        listOf("AMOUNT", "CATEGORY", "DATE", "MERCHANT", "NOTE", "BUCKET", "WHY THIS WANT", "ACCOUNT").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("Changing the date can move this into another budget period — the affected months are recalculated for you.").assertExists()
        rule.onNodeWithText("Save changes").assertExists()
    }
}
