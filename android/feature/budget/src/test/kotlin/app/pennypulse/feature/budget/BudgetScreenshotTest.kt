package app.pennypulse.feature.budget

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.model.BucketPercentages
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
class BudgetScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, state: BudgetUiState) {
        rule.setContent { PhoneFrame { BudgetContent(state, BudgetActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val state = BudgetUiState(board = BudgetFixtures.board())

    @Test fun budget() = shoot("budget", state)

    @Test fun budgetNoLimits() = shoot("budget-empty", BudgetUiState(board = BudgetFixtures.board(withLimits = false, carried = false)))

    @Test fun budgetClosedPeriod() = shoot("budget-closed", BudgetUiState(board = BudgetFixtures.board(closed = true)))

    @Test fun sheetLimit() = shoot("sheet-limit", state.copy(limit = BudgetFixtures.limitForm()))

    @Test fun sheetLimitNew() = shoot("sheet-limit-new", state.copy(limit = BudgetFixtures.limitForm(exists = false, flexibility = 4)))

    @Test fun sheetIncome() = shoot("sheet-income", state.copy(income = IncomeForm("26250", BucketPercentages(50, 30, 20, 0))))

    @Test fun sheetIncomeInvalid() = shoot("sheet-income-invalid", state.copy(income = IncomeForm("26250", BucketPercentages(50, 30, 15, 0))))

    @Test fun budgetDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("budget-daylight", state) }

    @Test fun budgetParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("budget-parchment", state) }

    @Test fun budgetRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("budget-royal", state) }
}
