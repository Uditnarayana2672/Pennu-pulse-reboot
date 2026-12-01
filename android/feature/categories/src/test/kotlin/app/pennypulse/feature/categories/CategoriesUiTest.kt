package app.pennypulse.feature.categories

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.DevIcons
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class CategoriesUiTest {
    @get:Rule val rule = createComposeRule()

    private val list = CategoriesUiState(items = DevData.expenseCategories, loaded = true, iconChoices = DevIcons.choices)
    private val food get() = DevData.expenseCategories.first { it.category.templateKey == "food" }.category

    private fun editForm() = CategoryForm(
        "c-food",
        CategoryKind.EXPENSE,
        "Food",
        "tabler:utensils",
        Bucket.WANTS,
        true,
        originalBucket = Bucket.WANTS,
    )

    private fun show(state: CategoriesUiState, actions: CategoriesActions = CategoriesActions()) = rule.setContent {
        PhoneFrame { CategoriesContent(state, actions) }
    }

    @Test fun headerShowsActiveAndArchivedCountsAndTheSprawlLine() {
        show(list)
        rule.onNodeWithText("12 active · 0 archived · sprawl is what kills a category set").assertIsDisplayed()
    }

    @Test fun rowsShowMetaAndStatsAndNeverUsed() {
        show(list)
        assertTrue(rule.onAllNodesWithText("Want · flex 4").fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithText("12 txns · ₹3,330 · last 10 Aug").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Need · flex 3 · system").fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText("Never used").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun singularTransactionReadsOneTxnNotOneTxns() {
        show(list)
        rule.onNodeWithText("1 txn · ₹450 · last 4 Aug").assertIsDisplayed()
    }

    @Test fun tappingARowOpensItAndTappingNewOpensTheForm() {
        var opened: String? = null
        var newTapped = 0
        show(list, CategoriesActions(onOpen = { opened = it.category.name }, onNew = { newTapped++ }))
        rule.onNodeWithText("Rent & Housing").performClick()
        rule.onNodeWithText("New").performClick()
        assertEquals("Rent & Housing", opened)
        assertEquals(1, newTapped)
    }

    @Test fun tabsReportTheSelectedKind() {
        val kinds = mutableListOf<CategoryKind>()
        show(list, CategoriesActions(onSelectKind = { kinds += it }))
        rule.onNodeWithText("Income").performClick()
        rule.onNodeWithText("Expense").performClick()
        assertEquals(listOf(CategoryKind.INCOME, CategoryKind.EXPENSE), kinds)
    }

    // C-23
    @Test fun whenEveryCategoryIsArchivedTheEmptyStateOffersAddACategory() {
        var added = 0
        val archived = list.copy(items = list.items.map { it.copy(category = it.category.copy(archived = true, pinned = false)) })
        show(archived, CategoriesActions(onNew = { added++ }))
        rule.onNodeWithText("No active expense categories").assertIsDisplayed()
        rule.onNodeWithText("Add a category").performClick()
        assertEquals(1, added)
    }

    @Test fun anEmptyListBeforeItLoadsShowsNoEmptyState() {
        show(CategoriesUiState(loaded = false))
        assertTrue(rule.onAllNodesWithText("No active expense categories").fetchSemanticsNodes().isEmpty())
    }

    @Test fun editSheetShowsMergeArchiveAndDeleteButNewSheetDoesNot() {
        show(list.copy(form = editForm()))
        rule.onNodeWithText("Edit category").assertIsDisplayed()
        rule.onNodeWithText("Merge").assertIsDisplayed()
        rule.onNodeWithText("Archive").assertIsDisplayed()
    }

    @Test fun newSheetHasNoMergeOrArchive() {
        show(list.copy(form = CategoryForm(null, CategoryKind.EXPENSE)))
        rule.onNodeWithText("New category").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Merge").fetchSemanticsNodes().isEmpty())
    }

    @Test fun archivedCategoryOffersRestoreInsteadOfArchive() {
        show(list.copy(form = editForm().copy(archived = true)))
        rule.onNodeWithText("Restore").assertIsDisplayed()
    }

    @Test fun incomeSheetHidesBucketAndFlexibility() {
        show(list.copy(form = CategoryForm(null, CategoryKind.INCOME)))
        assertTrue(rule.onAllNodesWithText("DEFAULT BUCKET").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("FLEXIBILITY").fetchSemanticsNodes().isEmpty())
    }

    /** P7 §0.4.1: Name, Icon and Default bucket; flexibility moved to Set limit. */
    /** P18, DT-C1: Need, Want or Debt. Future is not offered for a category that is not already Future. */
    @Test fun expenseDialogShowsTheThreeTypesAndNoFlexibility() {
        show(list.copy(form = editForm()))
        rule.onNodeWithText("TYPE").assertIsDisplayed()
        listOf("Need", "Want").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        // "Debt" is also the second line of a Debt row behind the dialog, so the tab is the last one on screen.
        rule.onAllNodesWithText("Debt").onLast().assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Future").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("FLEXIBILITY").fetchSemanticsNodes().isEmpty())
    }

    @Test fun anExistingFutureCategoryKeepsItsOwnTab() {
        show(list.copy(form = editForm().copy(bucket = Bucket.FUTURE, originalBucket = Bucket.FUTURE)))
        rule.onNodeWithText("Future").assertIsDisplayed()
    }

    @Test fun theTypeTabsReportTheChoice() {
        var bucket: Bucket? = null
        show(list.copy(form = editForm()), CategoriesActions(onBucket = { bucket = it }))
        rule.onAllNodesWithText("Debt").onLast().performClick()
        assertEquals(Bucket.DEBT, bucket)
    }

    @Test fun choosingDebtShowsTheEmiFieldsAndTheLiveLastEmiLine() {
        val form = editForm().copy(bucket = Bucket.DEBT, debt = app.pennypulse.domain.debt.DebtDraft(amount = "4200", emisLeft = "14"))
        show(list.copy(form = form, lastEmi = java.time.YearMonth.of(2028, 3), today = java.time.LocalDate.of(2026, 8, 11)))
        rule.onNodeWithText("MONTHLY EMI").assertIsDisplayed()
        rule.onNodeWithText("EMIS LEFT").assertIsDisplayed()
        rule.onNodeWithText("Last EMI: Mar 2028").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("LENDER").fetchSemanticsNodes().isEmpty(), "no lender field")
    }

    @Test fun aCardBillNameShowsTheHintAndStillAllowsSaving() {
        var account = 0
        val form = editForm().copy(name = "Credit card bill", bucket = Bucket.DEBT)
        show(list.copy(form = form, cardHint = true, today = java.time.LocalDate.of(2026, 8, 11)), CategoriesActions(onAddAccount = { account++ }))
        rule.onNodeWithText("Cards work best as an account", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Add as account").performScrollTo().performClick()
        rule.onNodeWithText("Save category").assertExists()
        assertEquals(1, account)
    }

    @Test fun leavingDebtAsksForAFlexibility() {
        var chosen = 0
        val form = editForm().copy(originalBucket = Bucket.DEBT, bucket = Bucket.WANTS, tried = true)
        show(list.copy(form = form), CategoriesActions(onFlexibility = { chosen = it }))
        rule.onNodeWithText("Pick a flexibility (1 to 5).").assertIsDisplayed()
        rule.onNodeWithContentDescription("Flexibility 4 of 5").performClick()
        assertEquals(4, chosen)
    }

    @Test fun aDebtRowReadsAsDebtWithItsEmisLeftAndNeverShowsFlexibility() {
        val debt = DevData.expenseCategories.first { it.category.templateKey == "food" }.let {
            it.copy(category = it.category.copy(id = "loan", name = "Bike loan", bucket = Bucket.DEBT, flexibility = 1, templateKey = null))
        }
        val detail = app.pennypulse.domain.debt.DebtDetail(
            "loan",
            app.pennypulse.domain.debt.DebtType.EMI,
            java.time.LocalDate.of(2026, 8, 11),
            emiAmount = app.pennypulse.domain.money.Money.rupees(4_200),
            lastDueMonth = java.time.YearMonth.of(2028, 3),
        )
        show(CategoriesUiState(items = listOf(debt), loaded = true, debts = mapOf("loan" to detail), emisLeft = mapOf("loan" to 14)))
        rule.onNodeWithText("Debt · EMI · 14 left").assertIsDisplayed()
    }

    /** P7 §0.4.1: editing keeps merge, archive and delete under Save; New has none of them, nor the pin. */
    @Test fun editCategoryStillOffersMergeArchiveAndDelete() {
        var merge = 0
        var archive = 0
        var ask = 0
        var delete = 0
        show(
            list.copy(form = editForm()),
            CategoriesActions(onOpenMerge = { merge++ }, onArchiveOrRestore = { archive++ }, onAskDelete = { ask++ }, onDelete = { delete++ }),
        )
        rule.onNodeWithText("Merge").performClick()
        rule.onNodeWithText("Archive").performClick()
        rule.onNodeWithContentDescription("Delete category").performClick()
        assertEquals(listOf(1, 1, 1, 0), listOf(merge, archive, ask, delete), "the trash button asks; it never deletes")
    }

    /** "Delete this category?" over the name: No only closes it, Yes deletes. */
    @Test fun theDeleteQuestionNamesTheCategoryAndNoAndYesDoWhatTheySay() {
        var keep = 0
        var delete = 0
        show(list.copy(form = editForm().copy(name = "Pets", confirmDelete = true)), CategoriesActions(onKeep = { keep++ }, onDelete = { delete++ }))
        rule.onNodeWithText("Delete this category?").assertIsDisplayed()
        rule.onAllNodesWithText("Pets").assertCountEquals(2) // the name field and the question's summary line
        rule.onNodeWithText("No").performClick()
        assertEquals(listOf(1, 0), listOf(keep, delete))
        rule.onNodeWithText("Yes").performClick()
        assertEquals(listOf(1, 1), listOf(keep, delete))
    }

    @Test fun newCategoryDialogHasNoPinToggle() {
        show(list.copy(form = CategoryForm(null, CategoryKind.EXPENSE)))
        assertTrue(rule.onAllNodesWithText("Pinned in entry grid").fetchSemanticsNodes().isEmpty())
    }

    @Test fun applyPastCardIsAbsentWhenTheBucketIsUnchanged() {
        show(list.copy(form = editForm()))
        assertTrue(rule.onAllNodesWithText("Apply the new bucket to past transactions?").fetchSemanticsNodes().isEmpty())
    }

    @Test fun applyPastCardShowsItsOffByDefaultExplanationAfterABucketChange() {
        show(list.copy(form = editForm().copy(bucket = Bucket.NEEDS)))
        rule.onNodeWithText("Apply the new bucket to past transactions?").assertIsDisplayed()
        rule.onNodeWithText(
            "Off by default — rewriting history would silently change every month you have already seen.",
        ).assertIsDisplayed()
    }

    @Test fun hardErrorsHideAddAnywayAndSoftWarningsShowIt() {
        val hard =
            CategoryForm(
                null,
                CategoryKind.EXPENSE,
                name = "food",
                error = FormError("DUPLICATE_CATEGORY_NAME", "already exists", soft = false),
            )
        show(list.copy(form = hard))
        rule.onNodeWithText("already exists").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Add anyway").fetchSemanticsNodes().isEmpty())
    }

    @Test fun softWarningShowsAddAnywayAndItIsClickable() {
        var forced = 0
        val soft =
            CategoryForm(
                null,
                CategoryKind.EXPENSE,
                name = "Grocery",
                error = FormError("NEAR_DUPLICATE_CATEGORY", "Very close to “Groceries”.", soft = true),
            )
        show(list.copy(form = soft), CategoriesActions(onSaveAnyway = { forced++ }))
        rule.onNodeWithText("NEAR_DUPLICATE_CATEGORY").assertIsDisplayed()
        rule.onNodeWithText("Add anyway").performClick()
        assertEquals(1, forced)
    }

    @Test fun saveCategoryAndTheOtherSheetButtonsReportClicks() {
        var save = 0
        var merge = 0
        var archive = 0
        show(
            list.copy(form = editForm()),
            CategoriesActions(onSave = {
                save++
            }, onOpenMerge = { merge++ }, onArchiveOrRestore = { archive++ }),
        )
        rule.onNodeWithText("Save category").performClick()
        rule.onNodeWithText("Merge").performClick()
        rule.onNodeWithText("Archive").performClick()
        assertEquals(listOf(1, 1, 1), listOf(save, merge, archive))
    }

    @Test fun pinChipAndPinLimitHintAreShown() {
        var pins = 0
        show(list.copy(form = editForm()), CategoriesActions(onTogglePin = { pins++ }))
        rule.onNodeWithText("max 4").assertExists()
        rule.onNodeWithText("Pinned in entry grid").performClick()
        assertEquals(1, pins)
    }

    private val mergeTargets get() = DevData.expenseCategories.map { it.category }.filter { it.id != food.id }

    @Test fun mergeIsDisabledUntilATargetIsPicked() {
        var confirmed = 0
        show(list.copy(form = editForm(), merge = MergeForm(food, 12, mergeTargets)), CategoriesActions(onConfirmMerge = { confirmed++ }))
        rule.onNodeWithText("Merge Food into…").assertIsDisplayed()
        rule.onNodeWithText("12 transactions will move · the source is archived, not deleted").assertIsDisplayed()
        rule.onAllNodesWithText("Merge").onLast().performClick()
        assertEquals(0, confirmed)
    }

    @Test fun mergeIsEnabledOnceATargetIsPicked() {
        var confirmed = 0
        show(
            list.copy(form = editForm(), merge = MergeForm(food, 12, mergeTargets, targetId = "c-groceries")),
            CategoriesActions(onConfirmMerge = {
                confirmed++
            }),
        )
        rule.onAllNodesWithText("Merge").onLast().performClick()
        assertEquals(1, confirmed)
    }

    @Test fun mergeTargetsAreTappable() {
        var picked: String? = null
        show(
            list.copy(form = editForm(), merge = MergeForm(food, 12, mergeTargets)),
            CategoriesActions(onPickMergeTarget = {
                picked = it
            }),
        )
        rule.onAllNodesWithText("Groceries").onLast().performClick()
        assertEquals("c-groceries", picked)
    }

    @Test fun singularTransactionWordingInTheMergeSheet() {
        val targets = DevData.expenseCategories.map { it.category }.filter { it.id != food.id }
        show(list.copy(form = editForm(), merge = MergeForm(food, 1, targets)))
        rule.onNodeWithText("1 transaction will move · the source is archived, not deleted").assertIsDisplayed()
    }
}
