package app.pennypulse.feature.plans

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import app.pennypulse.core.billing.Prices
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The plans screen in all five themes (layouts never change between themes, THEME.md rule 1), plus the states that change what it says. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h1100dp-xhdpi")
class PlansScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, ui: PlansUi = PlansUi(PlansSamples.free, PlansSamples.prices), focus: String? = null, fontScale: Float? = null) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides if (fontScale == null) density else Density(density.density, fontScale)) {
                PhoneFrame { PlansScreen(ui, focus, PlansActions()) }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("plans")

    @Test fun daylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("plans-daylight") }

    @Test fun parchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("plans-parchment") }

    @Test fun royal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("plans-royal") }

    @Test fun lilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("plans-lilac") }

    @Test fun aProPayerWhoseFeaturesChangeLater() = shoot("plans-pro", PlansUi(PlansSamples.pro, PlansSamples.prices))

    @Test fun arrivingFromALockScrollsToAndMarksThePlan() = shoot("plans-focus-pro", focus = "pro")

    @Test fun withAMessageFromPlay() = shoot("plans-message", PlansUi(PlansSamples.free, PlansSamples.prices, message = R.string.plans_msg_pending))

    @Test fun nothingPublishedYet() = shoot("plans-unavailable", PlansUi(app.pennypulse.core.config.PlansModel.unavailable(), Prices()))

    @Test fun pricesNotLoaded() = shoot("plans-no-prices", PlansUi(PlansSamples.free, Prices()))

    @Test fun atTwiceTheFontSize() = shoot("plans-font2", fontScale = 2.0f)
}
