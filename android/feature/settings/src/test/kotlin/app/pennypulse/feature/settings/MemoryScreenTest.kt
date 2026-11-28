package app.pennypulse.feature.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.Dismissal
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.LinkKind
import app.pennypulse.domain.behaviour.LinkRejection
import app.pennypulse.domain.behaviour.LinkSide
import app.pennypulse.domain.behaviour.LinkedMoney
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.behaviour.SpendChoiceData
import app.pennypulse.domain.behaviour.SpendPreference
import app.pennypulse.domain.money.Money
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

    /** P17 part G answer 5: the three spending sections, in the same list design. */
    private val spending = SpendChoiceLines.of(
        SpendChoiceData(
            listOf(SpendPreference(PreferenceTarget.CATEGORY, "c", PreferenceValue.Protect, null)),
            listOf(BehaviourLabel("p|c|a|-|any|1", LabelKind.PATTERN, "office tea")),
            listOf(Dismissal("o|2026-11-21|c"), Dismissal(SpendChoiceData.LABEL_ASKED + "p|c|a|-|any|1")),
        ),
        mapOf("c" to "Alpha"),
    )

    @Test fun spendingSectionsLilac() = PreviewTheme.with(ThemeId.LILAC) {
        show(MemoryUiState(loaded = true, spending = spending))
        rule.onRoot().captureRoboImage("src/test/screenshots/memory-spending-lilac.png")
    }

    @Test fun theNameQuestionsRecordIsNotListedAsHidden() {
        assertEquals(1, spending.hidden.size)
        assertEquals(3, spending.count)
    }

    private val cameBack = LinkedMoney(
        LinkKind.REPAYMENT,
        Money.rupees(900),
        LinkSide("in", Money.rupees(900), LocalDate.parse("2026-11-23"), null, null, null, null),
        LinkSide("out", Money.rupees(1_800), LocalDate.parse("2026-11-21"), "c", "Alpha", null, null),
    )

    /** P17 part H answer 4: "Money that came back", with no "Forget all" when it is all there is. */
    @Test fun moneyThatCameBackLilac() = PreviewTheme.with(ThemeId.LILAC) {
        show(MemoryUiState(loaded = true, cameBack = listOf(cameBack)))
        rule.onRoot().captureRoboImage("src/test/screenshots/memory-came-back-lilac.png")
        rule.onNodeWithText("Forget all").assertDoesNotExist()
    }

    @Test fun aRefusedRepaymentIsNotListedAsHidden() {
        val data = SpendChoiceData(dismissals = listOf(Dismissal(LinkRejection.signature("in", "out"))))
        assertEquals(0, SpendChoiceLines.of(data, emptyMap()).count)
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
