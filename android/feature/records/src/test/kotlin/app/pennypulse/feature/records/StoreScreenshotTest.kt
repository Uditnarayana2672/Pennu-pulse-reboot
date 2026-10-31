package app.pennypulse.feature.records

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.AddRules
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Play Store capture: the golden fixtures at 3x (1170x2532). Written to build/store, never to the goldens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class StoreScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun records() {
        val state = RecordsUiState(
            data = RecordsFixtures.data(),
            today = RecordsFixtures.today,
            expenseCategories = AddRules.picker(DevData.expenseCategories),
            incomeCategories = AddRules.picker(DevData.incomeCategories),
        )
        rule.setContent { PhoneFrame { RecordsContent(state, RecordsActions()) } }
        rule.onRoot().captureRoboImage("build/store/records.png")
    }
}
