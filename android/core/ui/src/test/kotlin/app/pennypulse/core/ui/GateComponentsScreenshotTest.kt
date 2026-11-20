package app.pennypulse.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.components.AllowanceLine
import app.pennypulse.core.ui.components.LockBadge
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The gate's two visible outcomes (LLD 05 §7): a small lock at a locked entry point, and the allowance line, in all five themes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h300dp-xhdpi")
class GateComponentsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String) {
        rule.setContent {
            PhoneFrame {
                Column(Modifier.padding(PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                        BasicText("Ask a question", style = PennyTheme.type.s125)
                        LockBadge("Part of a paid plan")
                    }
                    AllowanceLine("7 questions left this month")
                    AllowanceLine("Used 10 of 10 this month · resets 1 Dec", plansLabel = "See plans", onSeePlans = {})
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LockBadge("Part of a paid plan", Modifier.padding(end = PennyTheme.spacing.s6))
                        AllowanceLine("Cloud questions are part of a paid plan", plansLabel = "See plans", onSeePlans = {})
                    }
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("gate-components")

    @Test fun daylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("gate-components-daylight") }

    @Test fun parchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("gate-components-parchment") }

    @Test fun royal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("gate-components-royal") }

    @Test fun lilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("gate-components-lilac") }
}
