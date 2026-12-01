package app.pennypulse.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.PennyOrb
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Penny's mark at rest in every theme, at its three working sizes: the corner button, the thread's tiny one and the voice screen's. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h300dp-xhdpi")
class PennyOrbScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(theme: ThemeId, name: String = "orb-${theme.name.lowercase()}") {
        rule.setContent {
            PennyTheme(theme) {
                Row(
                    Modifier.background(PennyTheme.colors.bg).padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PennyOrb(180.dp, still = true)
                    PennyOrb(46.dp, still = true)
                    PennyOrb(26.dp, still = true)
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot(ThemeId.MIDNIGHT)

    @Test fun lilac() = shoot(ThemeId.LILAC)

    @Test fun daylight() = shoot(ThemeId.DAYLIGHT)

    @Test fun parchment() = shoot(ThemeId.PARCHMENT)

    @Test fun royal() = shoot(ThemeId.ROYAL)

    /** Before Android 13 there is no shader: the design's picture itself moves. */
    @Test
    @Config(sdk = [31], qualifiers = "w390dp-h300dp-xhdpi")
    fun beforeAndroid13() = shoot(ThemeId.MIDNIGHT, "orb-android-12")
}
