package app.pennypulse.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The "Can I afford?" sheet (LLD 24 AF17, sketch 5) in all five themes, as it opens: Check is off until there is an amount. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatAffordSheetScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String) {
        rule.setContent {
            PhoneFrame {
                Box(Modifier.fillMaxSize().background(PennyTheme.colors.bg), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.padding(PennyTheme.spacing.s12)) { AffordSheetView(LocalDate.of(2026, 12, 3), { _, _ -> }, {}) }
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("chat-afford-sheet")

    @Test fun daylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("chat-afford-sheet-daylight") }

    @Test fun parchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("chat-afford-sheet-parchment") }

    @Test fun royal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("chat-afford-sheet-royal") }

    @Test fun lilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("chat-afford-sheet-lilac") }
}
