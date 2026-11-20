package app.pennypulse.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pennypulse.core.config.AllowanceInfo
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.ReviewRowUi
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualSpec
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Ask Penny in all five themes, see-through and solid, and the empty thread (THEME.md §5 "Chat"). Invented test values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val trace = Trace(
        listOf(
            TraceStep("Fetched this week's spending", StepPlace.PHONE, "get_spending(period: week)", "4 categories"),
            TraceStep("Asked Penny cloud to explain it", StepPlace.CLOUD, "explain_result", "1 request"),
        ),
        1_800,
        sent = "Explain: {top_category} is {top_pct} of the week",
        kept = listOf("Your name", "Balances"),
    )
    private val chart = VisualSpec(
        kind = VisualKind.HBAR,
        title = "This week by category",
        unit = "INR",
        series = listOf(Series("Spent", points = listOf(Point("Alpha", 420_000), Point("Bravo", 260_000), Point("Charlie", 90_000)))),
        alt = "a",
    )
    private val thread = ChatUiState(
        items = listOf(
            ChatItem.User("u1", "Where did my money go this week?", Instant.EPOCH),
            ChatItem.Answer("a1", "Most of it went on Alpha, about half of the week.", trace, listOf(chart)),
            ChatItem.Form("f1", "b1", listOf(ReviewRowUi("r1", "99", categoryLabel = "Alpha", categoryIcon = "tabler:cafe", note = "tea")), Money(9_900), 1),
            ChatItem.Note("n1", ChatViewModel.NOT_YET),
        ),
        openTraces = setOf("a1"),
    )

    private fun shoot(name: String, state: ChatUiState = thread) {
        rule.setContent {
            PhoneFrame {
                Box(Modifier.fillMaxSize()) {
                    Page()
                    ChatOverlay(state, ChatActions())
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("chat")

    @Test fun daylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("chat-daylight") }

    @Test fun parchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("chat-parchment") }

    @Test fun royal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("chat-royal") }

    @Test fun lilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("chat-lilac") }

    @Test fun solid() = PreviewTheme.with(ThemeId.LILAC) { shoot("chat-solid-lilac", thread.copy(background = ChatBackground.SOLID)) }

    @Test fun empty() = shoot("chat-empty", ChatUiState())

    @Test fun typing() = shoot("chat-typing", ChatUiState(input = "how much on food"))

    // The allowance line under the thread (LLD 05 §7): used up with the plans link, and "not in your plan" with a lock.
    @Test fun allowanceUsedUp() = shoot("chat-allowance", thread.copy(allowance = AllowanceInfo.Reached(10, 10, java.time.LocalDate.of(2026, 12, 1))))

    @Test fun allowanceNotInPlan() = PreviewTheme.with(ThemeId.LILAC) { shoot("chat-locked-lilac", thread.copy(allowance = AllowanceInfo.NotIncluded)) }

    @Test fun allowanceLeft() = PreviewTheme.with(ThemeId.DAYLIGHT) {
        shoot("chat-allowance-left-daylight", thread.copy(allowance = AllowanceInfo.Left(7, 10, java.time.LocalDate.of(2026, 12, 1))))
    }
}

/** A stand-in for the page Ask Penny was opened from. */
@Composable
private fun Page() {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxSize().background(c.bg).padding(14.dp)) {
        BasicText("Home", style = PennyTheme.type.s17)
        repeat(4) { PennyCard(Modifier.fillMaxWidth().padding(top = 12.dp)) { Box(Modifier.fillMaxWidth().height(90.dp)) } }
    }
}
