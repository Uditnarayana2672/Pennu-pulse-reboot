package app.pennypulse.feature.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ai.harness.Chip
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The VERDICT shape of LLD 24 §21.7 in all five themes: bold lead, bold labels, bullets, italic basis line, chips. Invented values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatAnswerShapeScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val verdict = "**Not in full today: your balance would reach zero around 27 Dec, about five days before salary.**\n\n" +
        "**Why:** you have ₹65,000, but ₹19,210 of December spending is still ahead. That leaves ₹35,790 you can safely spend today.\n\n" +
        "**Options**\n- **6-month no-cost EMI:** about ₹1,225 in fees and GST; your balance stays above ₹45,000 throughout.\n" +
        "- **Pay in full after 1 Feb:** no extra cost.\n\n" +
        "*Based on your December budget, carried into January.*"

    private val state = ChatUiState(
        items = listOf(
            ChatItem.User("u1", "Can I buy a phone for 50000?", Instant.EPOCH),
            ChatItem.Answer(
                "a1",
                verdict,
                null,
                emptyList(),
                chips = listOf(Chip("Compare options", ChipAction.Say("Compare options")), Chip("Remind me on 1 Feb", ChipAction.Say("Remind me on 1 Feb"))),
            ),
        ),
    )

    private fun shoot(name: String) {
        rule.setContent { PhoneFrame { Box(Modifier.fillMaxSize()) { ChatOverlay(state, ChatActions()) } } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("chat-verdict")

    @Test fun daylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("chat-verdict-daylight") }

    @Test fun parchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("chat-verdict-parchment") }

    @Test fun royal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("chat-verdict-royal") }

    @Test fun lilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("chat-verdict-lilac") }
}
