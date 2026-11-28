package app.pennypulse.feature.chat

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatSession
import app.pennypulse.domain.chat.TitleSource
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** P16b part G layouts (design/p16b A–F) in Lilac, and the history in Midnight. Invented test values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatSessionScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun chat(id: String, title: String?, day: String, preview: String?) = ChatSession(
        id,
        Instant.parse("${day}T10:00:00Z"),
        Instant.parse("${day}T10:05:00Z"),
        title,
        TitleSource.AUTO,
        preview,
    )

    private val chats = listOf(
        chat("c1", "Alpha spending and the next budget · 24 Nov", "2026-11-24", "Alpha is over its limit, mostly on weekends."),
        chat("c2", "Short plan", "2026-11-23", "Saved. Both limits are set for next month."),
        chat("c3", "Logged 3 entries · 20 Nov", "2026-11-20", null),
        chat("c4", null, "2026-11-18", "A chat saved before titles existed, with a preview long enough to be cut off."),
    )
    private val history = HistoryUi(open = true, chats = chats, today = LocalDate.parse("2026-11-24"), zone = ZoneOffset.UTC)
    private val talk = listOf(
        ChatItem.User("u1", "why is Alpha so high?", Instant.EPOCH),
        ChatItem.Answer("a1", "Alpha is over its limit. Weekends are most of it.", null, emptyList()),
    )
    private val resumed = ChatUiState(
        title = "Short plan",
        items = listOf(
            ChatItem.User("u1", "set my budget for next month", Instant.EPOCH),
            ChatItem.Answer("a1", "I can base it on recent spending.", null, emptyList()),
            ChatItem.ExpiredAsk("n1", "Which months should I base it on?"),
            ChatItem.ExpiredForm("form-b1"),
            ChatItem.NumbersUpdated,
        ),
    )

    private fun shoot(name: String, state: ChatUiState, theme: ThemeId = ThemeId.LILAC) = PreviewTheme.with(theme) {
        rule.setContent { PhoneFrame { ChatOverlay(state.copy(background = ChatBackground.SOLID), ChatActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun headerWithALongTitle() = shoot("chat-session-header-lilac", ChatUiState(title = chats[0].title, items = talk))

    @Test fun aNewChat() = shoot("chat-session-new-lilac", ChatUiState())

    @Test fun historyList() = shoot("chat-history-lilac", ChatUiState(history = history))

    @Test fun historyListMidnight() = shoot("chat-history-midnight", ChatUiState(history = history), ThemeId.MIDNIGHT)

    @Test fun historyEmpty() = shoot("chat-history-empty-lilac", ChatUiState(history = history.copy(chats = emptyList())))

    @Test fun historyOptions() = shoot("chat-history-options-lilac", ChatUiState(history = history.copy(options = chats[0])))

    @Test fun historyRename() = shoot("chat-history-rename-lilac", ChatUiState(history = history.copy(renaming = chats[1])))

    @Test fun historyDelete() = shoot("chat-history-delete-lilac", ChatUiState(history = history.copy(removing = chats[1])))

    @Test fun aReopenedChat() = shoot("chat-resumed-lilac", resumed)

    @Test fun whatPennyRemembered() = shoot("chat-remembered-lilac", ChatUiState(items = listOf(ChatItem.Remembered(2))))

    @Test fun aGoalAskedOnce() = shoot("chat-goal-lilac", ChatUiState(items = listOf(ChatItem.Goal(GoalAsk("g", "A cycle by March, ₹12,000")))))

    @Test fun forgetEverythingAsksFirst() = shoot(
        "chat-forget-all-lilac",
        ChatUiState(items = talk, notices = MemoryNotices(forgetAll = "done")),
    )
}
