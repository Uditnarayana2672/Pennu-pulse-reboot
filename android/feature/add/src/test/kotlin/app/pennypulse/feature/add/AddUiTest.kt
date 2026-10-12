package app.pennypulse.feature.add

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.Instrument
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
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
        AccountEntity(
            id = id,
            userId = "local",
            name = name,
            nameNormalized = name.lowercase(),
            type = "bank",
            icon = "tabler:cash",
            createdAt = "t",
            updatedAt = "t",
        ),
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
        timeLabel = "6:10 pm", effectiveBucket = food.bucket.takeIf { withCategory }, showWhy = withCategory,
    ).let { it.copy(save = AddRules.saveState(mode, it.amount, withCategory, hdfc.account.id, cash.account.id)) }

    private fun show(state: AddUiState, actions: AddActions = AddActions()) = rule.setContent { PhoneFrame { AddContent(state, actions) } }

    @Test fun emptyExpenseShowsTheCompsCopy() {
        show(state())
        rule.onNodeWithText("₹0").assertExists()
        rule.onNodeWithText("today, 6:10 pm").assertExists()
        rule.onNodeWithText("Pick a category").assertIsNotEnabled()
        rule.onNodeWithText("Add details — date, merchant, note").assertExists()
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
        rule.onNodeWithText("today, 6:10 pm · Food").assertExists()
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

    @Test fun incomeModeUsesIntoAndAddIncomeCopy() {
        show(state(AddMode.INCOME, "26250", withCategory = true, amount = 2_625_000))
        rule.onNodeWithText("INTO").assertExists()
        rule.onNodeWithText("Add income ₹26,250").assertExists()
    }

    @Test fun transferShowsBeforeAndAfterBalancesAndTheNote() {
        show(state(AddMode.TRANSFER, "5000", amount = 500_000))
        rule.onNodeWithText("Transfer ₹5,000").assertIsEnabled()
        rule.onNodeWithText("Doesn't count as spending").assertExists()
        rule.onNodeWithText("₹12,400").assertExists() // before, struck through
        rule.onNodeWithText("₹7,400").assertExists()
        rule.onNodeWithText("₹5,500").assertExists()
        rule.onAllNodesWithText("Others").assertCountEquals(0) // no category grid for a transfer
    }

    @Test fun twoEqualAccountsDisableTheTransfer() {
        val s = state(AddMode.TRANSFER, "5000", amount = 500_000).copy(to = hdfc)
        show(s.copy(save = AddRules.saveState(AddMode.TRANSFER, s.amount, false, "hdfc", "hdfc")))
        rule.onNodeWithText("Pick two different accounts").assertIsNotEnabled()
    }

    @Test fun detailsRevealBucketWhyAndInstrumentChipsOnlyWhenTheyApply() {
        val picked = mutableListOf<Any>()
        show(
            state(expression = "260", withCategory = true, amount = 26_000).copy(detailsOpen = true),
            AddActions(onBucket = { picked += it }, onWhy = { picked += it }, onInstrument = { picked += it }),
        )
        rule.onNodeWithText("WHY THIS WANT").performScrollTo()
        rule.onNodeWithText("IMPULSE").performScrollTo().performClick()
        rule.onNodeWithText("NEEDS").performScrollTo().performClick()
        rule.onNodeWithText("UPI").performScrollTo().performClick()
        assertEquals(listOf<Any>(Why.IMPULSE, Bucket.NEEDS, Instrument.UPI), picked)
    }

    @Test fun whyChipsAreAbsentForANeedsExpense() {
        show(state(expression = "260", withCategory = true, amount = 26_000).copy(detailsOpen = true, showWhy = false))
        rule.onAllNodesWithText("WHY THIS WANT").assertCountEquals(0)
    }

    @Test fun accountSheetOffersNoAccountAndAddAnAccount() {
        var picked: Pair<AddSheet, String?>? = null
        var added = false
        show(state().copy(sheet = AddSheet.AccountPaid), AddActions(onAccount = { s, id -> picked = s to id }, onNewAccount = { added = true }))
        rule.onNodeWithText("Which account this actually left. Budget limits are unaffected — only this balance moves.").assertExists()
        rule.onNodeWithText("No account").performClick()
        assertEquals(AddSheet.AccountPaid to null, picked)
        rule.onNodeWithText("Add an account").performScrollTo().performClick()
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
        rule.onAllNodesWithText("WANTS · flex 4")[0].assertExists()
        rule.onNodeWithText("Add a new category").performScrollTo().performClick()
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
        val expense = app.pennypulse.core.data.budget.SaveSummary(AddMode.EXPENSE, Money(26_000), "Food", "HDFC", null, Money(36_000), 4, false)
        assertEquals("Saved · Food ₹260" to "HDFC · ₹360 left this month · streak 4", toastText(expense, res))
        assertEquals("Saved · Food ₹260" to "No limit on this category · streak 4", toastText(expense.copy(accountName = null, remaining = null), res))
        assertEquals("Saved · Food ₹260" to "HDFC · ₹40 over this month · streak 4", toastText(expense.copy(remaining = Money(-4_000)), res))
        val income = expense.copy(mode = AddMode.INCOME, categoryName = "Salary", amount = Money(2_625_000))
        assertEquals("Income saved · Salary ₹26,250" to "HDFC · streak 4", toastText(income, res))
        val transfer = expense.copy(mode = AddMode.TRANSFER, amount = Money(500_000), categoryName = null, toAccountName = "Cash")
        assertEquals("Transferred ₹5,000" to "HDFC → Cash · not counted as spending", toastText(transfer, res))
    }
}
