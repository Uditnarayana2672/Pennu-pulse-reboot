package app.pennypulse.feature.records

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.budget.RecordFilter
import app.pennypulse.domain.review.ReviewReason
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class RecordsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, state: RecordsUiState) {
        rule.setContent { PhoneFrame { RecordsContent(state, RecordsActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val base = RecordsUiState(data = RecordsFixtures.data(), today = RecordsFixtures.today)
    private val groceryRow get() = base.data!!.model.days.flatMap { it.rows }.first { it.txn.categoryName == "Food" }

    @Test fun records() = shoot("records", base)

    @Test fun recordsEmpty() = shoot("records-empty", base.copy(data = RecordsFixtures.data(emptyList())))

    @Test fun recordsWithTransfer() = shoot("records-transfer", base.copy(data = RecordsFixtures.data(RecordsFixtures.txns + RecordsFixtures.transfer)))

    @Test fun sheetTxn() = shoot("sheet-txn", base.copy(selected = groceryRow))

    @Test fun sheetTxnTransfer() = shoot(
        "sheet-txn-transfer",
        base.copy(
            data = RecordsFixtures.data(RecordsFixtures.txns + RecordsFixtures.transfer),
            selected = RecordsFixtures.data(RecordsFixtures.transfer).model.days.single().rows.single(),
        ),
    )

    @Test fun sheetTxnConfirmDelete() = shoot("sheet-txn-delete", base.copy(selected = groceryRow, confirmDelete = true))

    // P8 part A: the chips. Expense on the seed; Income on a period with expenses only (the empty line).
    @Test fun recordsExpense() = shoot("records-filter-expense", base.copy(filter = RecordFilter.EXPENSE))

    @Test fun recordsIncomeEmpty() =
        shoot(
            "records-filter-income-empty",
            base.copy(
                data = RecordsFixtures.data(
                    RecordsFixtures.txns.filter {
                        it.direction == "out"
                    },
                ),
                filter = RecordFilter.INCOME,
            ),
        )

    @Test fun recordsDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("records-daylight", base) }

    // Step 5: To review with its count badge, the Review tag and the reason line (THEME.md §5).
    private val reviewed get() = base.copy(
        filter = RecordFilter.TO_REVIEW,
        toReview = mapOf(groceryRow.txn.id to ReviewReason.CATEGORY_GUESSED),
    )

    @Test fun recordsToReview() = shoot("records-filter-review", reviewed)

    @Test fun recordsToReviewLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("records-filter-review-lilac", reviewed) }

    @Test fun recordsToReviewEmpty() = shoot("records-filter-review-empty", base.copy(filter = RecordFilter.TO_REVIEW))

    @Test fun recordsParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("records-parchment", base) }

    @Test fun recordsRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("records-royal", base) }

    @Test fun recordsLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("records-lilac", base) }

    // P7: the transaction sheet and the delete confirmation in the other three themes (targets txn-sheet / delete-confirm).
    @Test fun sheetTxnDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-txn-daylight", base.copy(selected = groceryRow)) }

    @Test fun sheetTxnParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-txn-parchment", base.copy(selected = groceryRow)) }

    @Test fun sheetTxnRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-txn-royal", base.copy(selected = groceryRow)) }

    @Test fun sheetTxnLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-txn-lilac", base.copy(selected = groceryRow)) }

    @Test fun deleteConfirmDaylight() =
        PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-txn-delete-daylight", base.copy(selected = groceryRow, confirmDelete = true)) }

    @Test fun deleteConfirmParchment() =
        PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-txn-delete-parchment", base.copy(selected = groceryRow, confirmDelete = true)) }

    @Test fun deleteConfirmRoyal() =
        PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-txn-delete-royal", base.copy(selected = groceryRow, confirmDelete = true)) }

    @Test fun deleteConfirmLilac() =
        PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-txn-delete-lilac", base.copy(selected = groceryRow, confirmDelete = true)) }
}
