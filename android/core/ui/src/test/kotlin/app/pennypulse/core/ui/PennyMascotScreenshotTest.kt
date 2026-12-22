package app.pennypulse.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.MASCOT_BODY
import app.pennypulse.core.ui.components.MascotReaction
import app.pennypulse.core.ui.components.MascotState
import app.pennypulse.core.ui.components.PennyMascot
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Penny's buddy (Charan's mascot): idle, low, and the key frame of each reaction, large and at its corner size. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w640dp-h900dp-xhdpi")
class PennyMascotScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(theme: ThemeId) {
        val poses: List<Pair<MascotReaction?, Boolean>> =
            listOf(null to false, null to true) + MascotReaction.entries.map { it to false }
        rule.setContent {
            PennyTheme(theme) {
                Column(Modifier.background(PennyTheme.colors.bg).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    poses.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (reaction, low) ->
                                val state = remember {
                                    MascotState().also { s ->
                                        s.low = low
                                        reaction?.let(s::react)
                                    }
                                }
                                PennyMascot(state, still = true, body = 100.dp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null, MascotReaction.HAPPY, MascotReaction.SAD).forEach { reaction ->
                            val state = remember { MascotState().also { s -> reaction?.let(s::react) } }
                            PennyMascot(state, still = true, body = MASCOT_BODY)
                        }
                    }
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/mascot-${theme.name.lowercase()}.png")
    }

    @Test fun midnight() = shoot(ThemeId.MIDNIGHT)

    @Test fun daylight() = shoot(ThemeId.DAYLIGHT)
}
