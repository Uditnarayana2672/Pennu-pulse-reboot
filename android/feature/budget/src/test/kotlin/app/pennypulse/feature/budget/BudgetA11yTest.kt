package app.pennypulse.feature.budget

import androidx.compose.ui.test.junit4.createComposeRule
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.model.BucketPercentages
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class BudgetA11yTest {
    @get:Rule val rule = createComposeRule()

    @Test fun everyControlOnTheBoardIsLabelledAndAtLeast48dp() {
        rule.setContent { PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board()), BudgetActions()) } }
        assertEquals(emptyList(), rule.auditTouchTargets())
    }

    @Test fun theIncomeSheetSteppersToo() {
        rule.setContent {
            PhoneFrame {
                BudgetContent(BudgetUiState(board = BudgetFixtures.board(), income = IncomeForm("26250", BucketPercentages(50, 30, 20, 0))), BudgetActions())
            }
        }
        assertEquals(emptyList(), rule.auditTouchTargets())
    }
}
