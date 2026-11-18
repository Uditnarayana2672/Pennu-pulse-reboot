package app.pennypulse.feature.speak

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.AmountAttention
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.ReviewRowUi
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The voice result form over a page, in all five themes (THEME.md §5). Invented test values, never production data. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class VoiceResultScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val state = ReviewUiState(
        batchId = "b",
        transcript = "tea 60, cab 240 from card and something for 1,800",
        rows = listOf(
            ReviewRowUi("1", "60", categoryLabel = "Alpha", categoryIcon = "tabler:cafe", accountLabel = "Wallet", accountGuessed = true, note = "tea"),
            ReviewRowUi(
                "2",
                "2400",
                AmountAttention.SUSPICIOUS,
                categoryLabel = "Bravo",
                categoryIcon = "tabler:car",
                accountLabel = "Card",
                note = "cab",
                preview = "Bravo" to 86,
            ),
            ReviewRowUi("3", "1800", categoryLabel = "Pet care", newCategory = true, note = "something"),
            ReviewRowUi("4", "", AmountAttention.EMPTY, note = "and a gift"),
        ),
        total = Money(426_000),
        saveCount = 3,
    )

    private fun shoot(name: String, s: ReviewUiState = state) {
        rule.setContent {
            PhoneFrame {
                Box(Modifier.fillMaxSize()) {
                    Page()
                    VoiceResultOverlay(s, ReviewActions())
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("voice-form")

    @Test fun daylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("voice-form-daylight") }

    @Test fun parchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("voice-form-parchment") }

    @Test fun royal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("voice-form-royal") }

    @Test fun lilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("voice-form-lilac") }

    @Test fun categoryPicker() = shoot(
        "voice-form-category",
        state.copy(
            picker = ReviewPicker.Category("4", income = false),
            categories = listOf(
                Category("a", "Alpha", null, "tabler:cafe", "#000", CategoryKind.EXPENSE, null, null, false, false, false),
                Category("b", "Bravo", null, "tabler:car", "#000", CategoryKind.EXPENSE, null, null, false, false, false),
            ),
        ),
    )
}

/** A stand-in for the page the user was on, so the see-through layer has something to cover. */
@androidx.compose.runtime.Composable
private fun Page() {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxSize().background(c.bg).padding(14.dp)) {
        BasicText("Records", style = PennyTheme.type.s17)
        repeat(4) {
            PennyCard(Modifier.fillMaxWidth().padding(top = 12.dp)) { Box(Modifier.fillMaxWidth().height(70.dp)) }
        }
    }
}
