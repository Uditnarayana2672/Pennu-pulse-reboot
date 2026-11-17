package app.pennypulse.feature.add

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.ui.components.SHEET_HANDLE_TAG
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.accounts.Account
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionProblem
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyError
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class AddUiTest {
    @get:Rule val rule = createComposeRule()

    private fun account(id: String, name: String, balance: Long) = AccountWithBalance(
        Account(id = id, name = name, type = "bank", icon = "tabler:cash", isArchived = false),
        balance,
        0,
    )

    private val hdfc = account("hdfc", "HDFC", 1_240_000)
    private val cash = account("cash", "Cash", 50_000)
    private val today = LocalDate.parse("2026-08-11")
    private val food = DevData.expenseCategories.first { it.category.templateKey == "food" }.category

    private fun state(mode: AddMode = AddMode.EXPENSE, expression: String = "", withCategory: Boolean = false, amount: Long? = null) = AddUiState(
        mode = mode, expression = expression, amount = amount?.let { Money(it) },
        grid = AddRules.entryGrid(if (mode == AddMode.INCOME) DevData.incomeCategories else DevData.expenseCategories),
        picker = AddRules.picker(if (mode == AddMode.INCOME) DevData.incomeCategories else DevData.expenseCategories),
        category = food.takeIf { withCategory }, accounts = listOf(hdfc, cash), account = hdfc, from = hdfc, to = cash, date = today, today = today,
        open = true,
    )

    private fun show(state: AddUiState, actions: AddActions = AddActions()) = rule.setContent { PhoneFrame { AddContent(state, actions) } }

    @Test fun emptyExpenseShowsTheCompsCopy() {
        show(state())
        rule.onNodeWithText("₹0").assertExists()
        rule.onNodeWithText("today").assertExists()
        rule.onNodeWithText("Enter an amount").assertIsEnabled() // P7: never disabled
        rule.onNodeWithText("Add a note").assertExists()
        rule.onNodeWithText("Today").assertExists()
        rule.onNodeWithText("Others").assertExists()
    }

    @Test fun theKeypadSendsEveryKey() {
        val keys = mutableListOf<String>()
        show(state(), AddActions(onKey = { keys += it }))
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "00", ".").forEach { rule.onNodeWithContentDescription(it).performClick() }
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onNodeWithContentDescription("Plus").performClick()
        rule.onNodeWithContentDescription("Minus").performClick()
        rule.onNodeWithContentDescription("Equals").performClick()
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "00", ".", "del", "+", "-", "="), keys)
    }

    @Test fun theLiveExpressionHasSpacedOperatorsAndTheSaveLabelStatesTheAmount() {
        show(state(expression = "120+80-5", withCategory = true, amount = 19_500))
        rule.onNodeWithText("₹120 + 80 − 5").assertExists()
        rule.onNodeWithText("today · Food").assertExists()
        rule.onNodeWithText("Save ₹195").assertIsEnabled()
    }

    @Test fun tappingATileSelectsItAndOthersOpensThePicker() {
        var picked: String? = null
        var sheet: AddSheet? = null
        show(state(), AddActions(onCategory = { picked = it }, onOpenSheet = { sheet = it }))
        rule.onNodeWithText("Grocery").performClick()
        assertEquals(DevData.expenseCategories.first { it.category.templateKey == "groceries" }.category.id, picked)
        rule.onNodeWithText("Others").performClick()
        assertEquals(AddSheet.Categories, sheet)
    }

    @Test fun theGridHasAtMostElevenTilesPlusOthers() {
        show(state())
        val labels = AddRules.entryGrid(DevData.expenseCategories).mapNotNull { it.shortLabel ?: it.name }
        assert(labels.size <= 11)
    }

    @Test fun incomeModeUsesReceivedIntoAndAddIncomeCopy() {
        show(state(AddMode.INCOME, "26250", withCategory = true, amount = 2_625_000))
        rule.onNodeWithText("RECEIVED INTO").assertExists()
        rule.onNodeWithText("Add income ₹26,250").assertExists()
    }

    @Test fun transferShowsFromAndToWithTheirBalancesAndASwapButton() {
        var swapped = false
        show(state(AddMode.TRANSFER, "5000", amount = 500_000), AddActions(onSwap = { swapped = true }))
        rule.onNodeWithText("Transfer ₹5,000").assertIsEnabled()
        listOf("FROM", "TO", "HDFC", "Cash", "₹12,400", "₹500").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithContentDescription("Swap accounts").performClick()
        assert(swapped)
        rule.onAllNodesWithText("Others").assertCountEquals(0) // no category grid for a transfer
    }

    /** P7 §0.2.6: the red states — required account, outlined grid with its line, the amount asking for itself. */
    @Test fun missingFieldsShowTheirRedStates() {
        show(
            state().copy(account = null, errors = setOf(AddRules.Missing.AMOUNT, AddRules.Missing.CATEGORY, AddRules.Missing.ACCOUNT), shake = 1),
        )
        rule.onNodeWithText("PAID FROM · REQUIRED").assertExists()
        rule.onNodeWithText("Pick a category").assertExists()
        rule.onAllNodesWithText("Enter an amount").assertCountEquals(2) // the sub-line and the button
    }

    @Test fun aTransferWithTwoEqualAccountsSaysSo() {
        show(state(AddMode.TRANSFER, "5000", amount = 500_000).copy(to = hdfc, errors = setOf(AddRules.Missing.TWO_ACCOUNTS)))
        rule.onNodeWithText("Pick two different accounts").assertExists()
        rule.onAllNodesWithText("FROM · REQUIRED").assertCountEquals(1)
        rule.onAllNodesWithText("TO · REQUIRED").assertCountEquals(1)
    }

    @Test fun savingIsAlwaysOfferedEvenWithNothingFilled() {
        var saves = 0
        show(state(), AddActions(onSave = { saves++ }))
        rule.onNodeWithText("Enter an amount").performClick()
        assertEquals(1, saves)
    }

    @Test fun theLoggerHasNoMerchantBucketWhyPaidWithOrDetails() {
        show(state(expression = "260", withCategory = true, amount = 26_000))
        listOf("Add details", "MERCHANT", "BUCKET", "WHY THIS WANT", "PAID WITH", "NEEDS", "IMPULSE", "UPI", "Debit card").forEach {
            rule.onAllNodesWithText(it, substring = true, ignoreCase = true).assertCountEquals(0)
        }
        rule.onNodeWithContentDescription("Note").assertExists()
        rule.onNodeWithContentDescription("Change date, Today").assertExists()
    }

    @Test fun theDateChipShowsTheDayWhenItIsNotToday() {
        show(state().copy(date = today.minusDays(1)))
        // The amount's sub-line and the chip both say it.
        rule.onAllNodesWithText("Mon 10 Aug", useUnmergedTree = true).assertCountEquals(2)
        rule.onNodeWithContentDescription("Change date, Mon 10 Aug").assertExists()
    }

    /** P7 §0.2.1: edit mode shows "Edit expense" instead of the tabs, and "Save changes". */
    @Test fun editModeShowsATitleInsteadOfTheTabsAndSaveChanges() {
        show(state(expression = "260", withCategory = true, amount = 26_000).copy(editing = true))
        rule.onNodeWithText("Edit expense").assertExists()
        rule.onAllNodesWithText("Income").assertCountEquals(0)
        rule.onNodeWithText("Save changes").assertIsEnabled()
    }

    /** P7 §0.1.5: the logger drags down to dismiss like the transaction sheet. */
    @Test fun dragPastTheThresholdClosesTheLoggerAndAShortDragDoesNot() {
        var closed = 0
        show(state(), AddActions(onClose = { closed++ }))
        val handle = rule.onNodeWithTag(SHEET_HANDLE_TAG, useUnmergedTree = true)
        handle.performTouchInput { swipe(center, center.copy(y = center.y + 50.dp.toPx()), durationMillis = 600) }
        rule.waitForIdle()
        assertEquals(0, closed)
        handle.performTouchInput { swipe(center, center.copy(y = center.y + 180.dp.toPx()), durationMillis = 600) }
        rule.waitForIdle()
        assertEquals(1, closed)
    }

    @Test fun theCloseButtonSlidesTheLoggerAwayLikeADrag() {
        var closed = 0
        show(state(), AddActions(onClose = { closed++ }))
        // "Close" also names the scrim and the handle's spoken action; the X is the 48dp one.
        val nodes = rule.onAllNodes(hasContentDescription("Close") and hasClickAction())
        val x = (0 until nodes.fetchSemanticsNodes().size).map { nodes[it] }.single { it.fetchSemanticsNode().size.width < 60 * rule.density.density }
        x.performClick()
        rule.waitForIdle()
        assertEquals(1, closed)
    }

    /** P7 §0.2.5: the picker lists accounts with balances and "Add an account"; an account is required, so no "No account". */
    @Test fun accountPickerListsAccountsAndAddAnAccountButNoNoAccount() {
        var picked: Pair<AddSheet, String?>? = null
        var added = false
        show(state().copy(sheet = AddSheet.AccountPaid), AddActions(onAccount = { s, id -> picked = s to id }, onNewAccount = { added = true }))
        rule.onNodeWithText("Only this account’s balance moves. Budget limits don’t care which account you used.").assertExists()
        rule.onAllNodesWithText("No account").assertCountEquals(0)
        rule.onNodeWithText("Cash").performClick()
        assertEquals(AddSheet.AccountPaid to "cash", picked)
        rule.onNodeWithText("Add an account").performClick()
        assert(added)
    }

    @Test fun transferAccountSheetUsesTheMoveMoneyWording() {
        show(state(AddMode.TRANSFER, "5000", amount = 500_000).copy(sheet = AddSheet.AccountFrom))
        rule.onNodeWithText("Move money out of").assertExists()
        rule.onAllNodesWithText("No account").assertCountEquals(0)
    }

    @Test fun categoryPickerListsEverythingWithMetaAndAddsANewOne() {
        var added: AddMode? = null
        show(state().copy(sheet = AddSheet.Categories), AddActions(onNewCategory = { added = it }))
        rule.onNodeWithText("All categories").assertExists()
        rule.onAllNodesWithText("WANTS")[0].assertExists()
        rule.onNodeWithText("New category").performScrollTo().performClick()
        assertEquals(AddMode.EXPENSE, added)
    }

    @Test fun savingCallsBackOnlyWhenReady() {
        var saves = 0
        show(state(expression = "260", withCategory = true, amount = 26_000), AddActions(onSave = { saves++ }))
        rule.onNodeWithText("Save ₹260").performClick()
        assertEquals(1, saves)
    }

    @Test fun toastTextCarriesCategoryAmountAccountLeftAndStreak() {
        val res = { id: Int, args: Array<Any> ->
            androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().getString(id, *args)
        }
        val expense = SaveSummary(AddMode.EXPENSE, Money(26_000), "Food", "HDFC", null, Money(36_000), 4, false)
        assertEquals("Saved · Food ₹260" to "HDFC · ₹360 left this month · streak 4", toastText(expense, res))
        assertEquals("Saved · Food ₹260" to "No limit on this category · streak 4", toastText(expense.copy(accountName = null, remaining = null), res))
        assertEquals("Saved · Food ₹260" to "HDFC · ₹40 over this month · streak 4", toastText(expense.copy(remaining = Money(-4_000)), res))
        val income = expense.copy(mode = AddMode.INCOME, categoryName = "Salary", amount = Money(2_625_000))
        assertEquals("Income saved · Salary ₹26,250" to "HDFC · streak 4", toastText(income, res))
        val transfer = expense.copy(mode = AddMode.TRANSFER, amount = Money(500_000), categoryName = null, toAccountName = "Cash")
        assertEquals("Transferred ₹5,000" to "HDFC → Cash · not counted as spending", toastText(transfer, res))
    }

    /** P8 part B, S1-C5: a refused save shows the same words the data layer used to throw; anything else says try again. */
    @Test fun aRefusedSaveShowsTodaysWords() {
        val res = ApplicationProvider.getApplicationContext<Context>()
        fun text(problem: TransactionProblem) = res.getString(errorText(PennyError.Validation(mapOf(TransactionProblem.FIELD to problem.key))))
        assertEquals("Future dates can't be logged yet", text(TransactionProblem.FUTURE_DATE))
        assertEquals("Enter an amount between ₹0.01 and ₹99,99,99,999", text(TransactionProblem.AMOUNT_RANGE))
        assertEquals("That account is not available", text(TransactionProblem.ACCOUNT_UNAVAILABLE))
        assertEquals(TransactionProblem.entries.size, TransactionProblem.entries.map(::text).toSet().size, "every problem has its own words")
        assertEquals("That didn't save. Try again.", res.getString(errorText(PennyError.Unexpected("SQLiteException"))))
    }
}
