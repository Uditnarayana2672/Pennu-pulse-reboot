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
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualMark
import app.pennypulse.formats.VisualSpec
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The affordability report card (LLD 24 N30, part G) in all five themes: the written verdict, the month-by-month balance line with the cushion as
 * its limit and a marker at each payment (the LLD 23 forecast chart), and the follow-up chips with "Tell me more" and "I took the EMI". Invented values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatAffordReportScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val text = "**Yes, on the 6-month EMI. Not in one payment before Christmas.**\n\n" +
        "**Why:** you have ₹38,000, and about ₹14,000 of December spending is still ahead. That leaves ₹4,800 free until salary.\n\n" +
        "**Options**\n- **EMI, 6 × ₹7,825:** fits safely; ₹1,950 extra, about three days of your usual spending.\n" +
        "- **Wait until 1 Jan:** no extra cost, but it misses Christmas.\n\n" +
        "**One risk:** if salary comes three days late, the first EMI takes you under your cushion.\n\n" +
        "*Confidence B: rent has no fixed date, so I assumed it is paid on salary day.*"

    private val chart = VisualSpec(
        v = VisualSpec.FORECAST_VERSION,
        kind = VisualKind.LINE,
        title = "Your balance, month by month",
        unit = "INR",
        series = listOf(
            Series("Balance", points = listOf(Point("3 Dec", 3_800_000))),
            Series(
                "Balance",
                Series.ROLE_FORECAST,
                points = listOf(
                    Point("3 Dec", 3_800_000),
                    Point("31 Dec", 1_980_000),
                    Point("31 Jan", 5_577_500),
                    Point("28 Feb", 9_175_000),
                    Point("31 Mar", 12_772_500),
                ),
            ),
            Series("Cushion", Series.ROLE_LIMIT, points = listOf(Point("31 Mar", 1_500_000))),
        ),
        xAxis = "TIME",
        alt = "Your balance, month by month",
        variant = VisualSpec.VARIANT_FORECAST,
        todayIndex = 0,
        todayLabel = "Today",
        marks = listOf(VisualMark("Payment 3 Jan", 2), VisualMark("Payment 3 Feb", 3), VisualMark("Payment 3 Mar", 4)),
    )

    private val state = ChatUiState(
        items = listOf(
            ChatItem.User("u1", "Can I afford a laptop before Christmas?", Instant.EPOCH),
            ChatItem.Answer(
                "a1",
                text,
                null,
                listOf(chart),
                chips = listOf(
                    Chip("What if I wait till 1 Jan?", ChipAction.Say("What if I wait till 1 Jan?")),
                    Chip("I took the EMI", ChipAction.Say("I took the EMI")),
                    Chip("Tell me more", ChipAction.Say("Tell me more")),
                ),
            ),
        ),
    )

    private fun shoot(name: String) {
        assertTrue(chart.validate().isEmpty(), chart.validate().toString())
        rule.setContent { PhoneFrame { Box(Modifier.fillMaxSize()) { ChatOverlay(state, ChatActions()) } } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("chat-afford-report")

    @Test fun daylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("chat-afford-report-daylight") }

    @Test fun parchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("chat-afford-report-parchment") }

    @Test fun royal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("chat-afford-report-royal") }

    @Test fun lilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("chat-afford-report-lilac") }
}
