package app.pennypulse.feature.records

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.budget.AddRules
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

    private val base = RecordsUiState(
        data = RecordsFixtures.data(),
        today = RecordsFixtures.today,
        expenseCategories = AddRules.picker(DevData.expenseCategories),
        incomeCategories = AddRules.picker(DevData.incomeCategories),
    )
    private val groceryRow get() = base.data!!.model.days.flatMap { it.rows }.first { it.txn.categoryName == "Food" }

    @Test fun records() = shoot("records", base)

    @Test fun recordsEmpty() = shoot("records-empty", base.copy(data = RecordsFixtures.data(emptyList())))

    @Test fun recordsWithTransfer() = shoot("records-transfer", base.copy(data = RecordsFixtures.data(RecordsFixtures.txns + RecordsFixtures.transfer)))

    @Test fun sheetTxn() = shoot("sheet-txn", base.copy(selected = groceryRow))

    @Test fun sheetTxnEdit() = shoot(
        "sheet-txn-edit",
        base.copy(
            selected = groceryRow,
            edit = EditForm(
                groceryRow.txn.id, false, false, "260", groceryRow.txn.categoryId, groceryRow.txn.categoryId, RecordsFixtures.today, "", "Rasoi Kitchen",
                app.pennypulse.domain.model.Bucket.WANTS, null, null,
            ),
        ),
    )

    @Test fun sheetTxnTransfer() = shoot(
        "sheet-txn-transfer",
        base.copy(
            data = RecordsFixtures.data(RecordsFixtures.txns + RecordsFixtures.transfer),
            selected = RecordsFixtures.data(RecordsFixtures.transfer).model.days.single().rows.single(),
        ),
    )

    @Test fun sheetTxnConfirmDelete() = shoot("sheet-txn-delete", base.copy(selected = groceryRow, confirmDelete = true))

    @Test fun recordsDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("records-daylight", base) }

    @Test fun recordsParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("records-parchment", base) }

    @Test fun recordsRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("records-royal", base) }
}
