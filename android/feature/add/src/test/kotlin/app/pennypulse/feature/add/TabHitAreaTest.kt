package app.pennypulse.feature.add

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.AddMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The tab pills are drawn 27dp tall inside a 27dp header; their touch area must still be 48dp tall (S-NF-3). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class TabHitAreaTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theTouchTargetIsFortyEightDpTallAndStopsBeyondIt() {
        val today = java.time.LocalDate.parse("2026-08-11")
        var mode: AddMode? = null
        rule.setContent { PhoneFrame { AddContent(AddUiState(today = today, date = today, timeLabel = "6:10 pm"), AddActions(onMode = { mode = it })) } }
        val text = rule.onNodeWithText("Income", useUnmergedTree = true).getBoundsInRoot()
        val density = rule.density.density
        val cx = (text.left.value + (text.right.value - text.left.value) / 2) * density
        val cy = (text.top.value + (text.bottom.value - text.top.value) / 2) * density
        fun tapAt(dyDp: Float): AddMode? {
            mode = null
            rule.onRoot().performTouchInput { click(Offset(cx, cy + dyDp * density)) }
            return mode
        }
        assertEquals(AddMode.INCOME, tapAt(-20f)) // well above the 27dp pill, inside the 48dp target
        assertEquals(AddMode.INCOME, tapAt(20f))
        assertEquals(null, tapAt(-30f))
    }
}
