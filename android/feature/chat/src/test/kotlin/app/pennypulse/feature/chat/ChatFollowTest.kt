package app.pennypulse.feature.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.chat.ChatBackground
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The thread stays at its newest line, as Claude Code does, until the reader scrolls up (Udit, 30 Nov 2026). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatFollowTest {
    @get:Rule val rule = createComposeRule()

    private fun user(n: Int) = ChatItem.User("u$n", "message number $n", Instant.EPOCH)

    private fun answer(id: String, lines: Int, last: String) =
        ChatItem.Answer(id, (1..lines).joinToString("\n") { "step $it of a long answer" }, null, emptyList()) to ChatItem.Note("end-$id", last)

    private var state by mutableStateOf(ChatUiState(background = ChatBackground.SOLID))

    private fun show(items: List<ChatItem>) {
        state = state.copy(items = items)
        rule.setContent { PhoneFrame { ChatOverlay(state, ChatActions()) } }
        rule.waitForIdle()
    }

    private fun grow(vararg more: ChatItem) {
        rule.runOnIdle { state = state.copy(items = state.items + more) }
        rule.waitForIdle()
    }

    @Test fun anAnswerTallerThanTheScreenIsShownAtItsEnd() {
        show(listOf(user(1)))
        val (long, end) = answer("a1", 80, "the very end")
        grow(long, end)
        rule.onNodeWithText("the very end").assertIsDisplayed()
    }

    /** The complaint itself: one running item gets taller than the screen. Its newest line and Penny's mark stay in view. */
    @Test fun aRunningTraceThatGrowsInPlaceStaysAtItsBottom() {
        fun running(steps: Int) = ChatItem.Draft((1..steps).joinToString("\n") { "trace step $it" }, emptyList(), polishing = true)
        state = state.copy(working = true)
        show(listOf(user(1), running(3)))
        for (steps in listOf(20, 60, 90)) {
            rule.runOnIdle { state = state.copy(items = listOf(user(1), running(steps))) }
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Penny is working").assertIsDisplayed()
        }
        rule.onNodeWithText("message number 1").assertIsNotDisplayed()
    }

    @Test fun scrollingUpStopsFollowingUntilTheNextQuestion() {
        val (long, end) = answer("a1", 80, "the very end")
        show(listOf(user(1), long, end))
        rule.onNodeWithText("the very end").assertIsDisplayed()
        // A finger dragging down the middle of the thread: reading back up.
        rule.onRoot().performTouchInput { swipe(Offset(center.x, height * 0.25f), Offset(center.x, height * 0.7f), durationMillis = 300) }
        rule.waitForIdle()
        rule.onNodeWithText("the very end").assertIsNotDisplayed()
        grow(ChatItem.Note("late", "something arrived while reading"))
        rule.onNodeWithText("something arrived while reading").assertDoesNotExist()
        grow(user(2))
        rule.onNodeWithText("message number 2").assertIsDisplayed()
    }
}
