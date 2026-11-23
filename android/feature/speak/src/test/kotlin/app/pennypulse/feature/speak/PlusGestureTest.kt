package app.pennypulse.feature.speak

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Step 9: the + button. A tap logs, a 300 ms hold records, lift sends, slide up locks, slide left cancels. Invented gestures only. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class PlusGestureTest {
    @get:Rule val rule = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show() {
        val actions = PlusActions(
            onTap = { calls += "tap" },
            onHoldStart = { calls += "hold" },
            onLock = { calls += "lock" },
            onRelease = { calls += "release" },
            onCancel = { calls += "cancel" },
            onExpense = { calls += "expense" },
            onIncome = { calls += "income" },
            onTransfer = { calls += "transfer" },
            onSpeak = { calls += "speak" },
        )
        rule.setContent { Box(Modifier.size(200.dp).testTag("plus").plusGesture(actions)) }
    }

    @Test fun aQuickTouchIsATapThatOpensTheLogger() {
        show()
        rule.onNodeWithTag("plus").performTouchInput {
            down(center)
            advanceEventTime(100)
            up()
        }
        assertEquals(listOf("tap"), calls)
    }

    @Test fun holdingStartsRecordingAndLiftingSends() {
        show()
        rule.onNodeWithTag("plus").performTouchInput {
            down(center)
            advanceEventTime(HOLD_MS + 100)
        }
        rule.mainClock.advanceTimeBy(HOLD_MS + 100)
        rule.onNodeWithTag("plus").performTouchInput { up() }
        assertEquals(listOf("hold", "release"), calls)
    }

    @Test fun slidingUpLocksAndLiftingThenDoesNotSend() {
        show()
        rule.onNodeWithTag("plus").performTouchInput {
            down(center)
            advanceEventTime(HOLD_MS + 100)
        }
        rule.mainClock.advanceTimeBy(HOLD_MS + 100)
        rule.onNodeWithTag("plus").performTouchInput {
            moveBy(androidx.compose.ui.geometry.Offset(0f, -400f))
            up()
        }
        assertEquals(listOf("hold", "lock"), calls)
    }

    @Test fun slidingLeftCancels() {
        show()
        rule.onNodeWithTag("plus").performTouchInput {
            down(center)
            advanceEventTime(HOLD_MS + 100)
        }
        rule.mainClock.advanceTimeBy(HOLD_MS + 100)
        rule.onNodeWithTag("plus").performTouchInput {
            moveBy(androidx.compose.ui.geometry.Offset(-500f, 0f))
            up()
        }
        assertEquals(listOf("hold", "cancel"), calls)
    }

    @Test fun talkBackGetsExpenseIncomeTransferAndSpeakAsActions() {
        show()
        val node = rule.onNodeWithTag("plus")
        val actions = node.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Add expense", "Add income", "Add transfer", "Speak an entry"), actions.map { it.label })
        actions.forEach { it.action() }
        assertEquals(listOf("expense", "income", "transfer", "speak"), calls)
    }
}
