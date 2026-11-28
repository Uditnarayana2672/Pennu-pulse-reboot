package app.pennypulse.feature.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Things Penny knows about you" (layout design/p16b G). Invented test values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class MemoryScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun line(id: String, text: String, day: String) = KnownLine(id, text, LocalDate.parse(day))

    private val state = MemoryUiState(
        loaded = true,
        people = listOf(line("p", "Asha is a friend, splits dinners", "2026-11-24")),
        meanings = listOf(line("m", "“Kirana” means groceries", "2026-11-20")),
        habits = listOf(line("h1", "Prefers short answers", "2026-11-20"), line("h2", "Rent goes out on the 1st", "2026-11-18")),
        goals = listOf(line("g", "A cycle by March, ₹12,000", "2026-11-18")),
        words = listOf(LearnedRow("w", "metro", "Alpha")),
    )
    private val forgotten = mutableListOf<String>()
    private var all = 0

    private fun show(ui: MemoryUiState = state, confirming: Boolean = false) = rule.setContent {
        PhoneFrame { MemoryScreen(ui, {}, { forgotten += it }, { forgotten += "word:$it" }, { all++ }, startConfirming = confirming) }
    }

    @Test fun listLilac() = PreviewTheme.with(ThemeId.LILAC) {
        show()
        rule.onRoot().captureRoboImage("src/test/screenshots/memory-lilac.png")
    }

    @Test fun listMidnight() {
        show()
        rule.onRoot().captureRoboImage("src/test/screenshots/memory-midnight.png")
    }

    @Test fun emptyLilac() = PreviewTheme.with(ThemeId.LILAC) {
        show(MemoryUiState(loaded = true))
        rule.onRoot().captureRoboImage("src/test/screenshots/memory-empty-lilac.png")
    }

    @Test fun eachLineCanBeForgottenOnItsOwn() {
        show()
        rule.onNodeWithContentDescription("Forget Asha is a friend, splits dinners").performClick()
        rule.onNodeWithContentDescription("Forget metro").performClick()
        assertEquals(listOf("p", "word:w"), forgotten)
    }

    @Test fun forgetAllAsksFirst() = PreviewTheme.with(ThemeId.LILAC) {
        show(confirming = true)
        rule.onRoot().captureRoboImage("src/test/screenshots/memory-forget-all-lilac.png")
        assertEquals(0, all)
        rule.onNodeWithText("Keep").performClick()
        assertEquals(0, all)
    }
}
