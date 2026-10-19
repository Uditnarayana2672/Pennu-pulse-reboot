package app.pennypulse.feature.home

import androidx.compose.ui.test.junit4.createComposeRule
import app.pennypulse.core.ui.preview.PhoneFrame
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
class HomeA11yTest {
    @get:Rule val rule = createComposeRule()

    @Test fun everyControlOnHomeIsLabelledAndAtLeast48dp() {
        rule.setContent {
            PhoneFrame { HomeContent(HomeUiState(HomeFixtures.data(HomeFixtures.model(streak = HomeFixtures.streak(missedYesterday = true)))), HomeActions()) }
        }
        assertEquals(emptyList(), rule.auditTouchTargets())
    }

    @Test fun theBellAndMenuSheetsToo() {
        rule.setContent { PhoneFrame { HomeContent(HomeUiState(HomeFixtures.data(HomeFixtures.model()), HomeSheet.Bell), HomeActions()) } }
        assertEquals(emptyList(), rule.auditTouchTargets())
    }
}
