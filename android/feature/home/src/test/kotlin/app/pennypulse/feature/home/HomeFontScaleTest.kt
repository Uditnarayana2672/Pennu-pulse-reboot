package app.pennypulse.feature.home

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** S-NF-3: the largest system font scale. The page must still lay out; the golden is reviewed by eye and guards against regressions. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HomeFontScaleTest {
    @get:Rule val rule = createComposeRule()

    @Before fun scale() = RuntimeEnvironment.setFontScale(2f)

    @After fun reset() = RuntimeEnvironment.setFontScale(1f)

    @Test fun home() {
        rule.setContent { PhoneFrame { HomeContent(HomeUiState(HomeFixtures.data(HomeFixtures.model())), HomeActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/home-font2.png")
    }
}
