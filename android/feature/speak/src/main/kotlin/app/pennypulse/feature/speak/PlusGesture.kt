package app.pennypulse.feature.speak

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull

/** How long + is held before it starts recording (THEME.md §6), how far the finger slides up to lock, and left to cancel. */
const val HOLD_MS = 300L
private val LOCK_DISTANCE = 72.dp
private val CANCEL_DISTANCE = 96.dp

/** What the + button can do (step 9): a tap opens the logger; a hold records; TalkBack gets the same as named actions. */
class PlusActions(
    val onTap: () -> Unit,
    val onHoldStart: () -> Unit,
    val onLock: () -> Unit,
    val onRelease: () -> Unit,
    val onCancel: () -> Unit,
    val onExpense: () -> Unit,
    val onIncome: () -> Unit,
    val onTransfer: () -> Unit,
    val onSpeak: () -> Unit,
)

/**
 * The + button gesture (PP-D65 as changed by Udit on 2026-11-23): a tap opens the logger as before; holding for 300 ms starts recording
 * at once with a haptic. Lift to send, slide up to lock hands-free (Send appears beside Cancel), slide left to cancel. The same
 * hold-slide-release the Ask Penny mic uses. A press that is cancelled by the system (a scroll took it) does nothing.
 */
@Composable
fun Modifier.plusGesture(actions: PlusActions): Modifier {
    val haptic = LocalHapticFeedback.current
    val lockPx = with(LocalDensity.current) { LOCK_DISTANCE.toPx() }
    val cancelPx = with(LocalDensity.current) { CANCEL_DISTANCE.toPx() }
    val on = rememberUpdatedState(actions)
    val expense = stringResource(R.string.plus_expense)
    val income = stringResource(R.string.plus_income)
    val transfer = stringResource(R.string.plus_transfer)
    val speak = stringResource(R.string.plus_speak)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var lifted = false
            val stillDown = withTimeoutOrNull(HOLD_MS) {
                lifted = waitForUpOrCancellation() != null
            } == null
            if (!stillDown) {
                if (lifted) on.value.onTap()
                return@awaitEachGesture
            }
            on.value.onHoldStart()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            var locked = false
            var cancelled = false
            do {
                val e = awaitPointerEvent()
                val p = e.changes.first()
                val dx = p.position.x - down.position.x
                val dy = p.position.y - down.position.y
                if (!locked && !cancelled) {
                    if (dy < -lockPx) {
                        locked = true
                        on.value.onLock()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else if (dx < -cancelPx) {
                        cancelled = true
                        on.value.onCancel()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                e.changes.forEach { it.consume() }
            } while (e.changes.any { it.pressed })
            if (!locked && !cancelled) on.value.onRelease()
        }
    }.semantics {
        role = Role.Button
        onClick {
            on.value.onTap()
            true
        }
        customActions = listOf(
            CustomAccessibilityAction(expense) {
                on.value.onExpense()
                true
            },
            CustomAccessibilityAction(income) {
                on.value.onIncome()
                true
            },
            CustomAccessibilityAction(transfer) {
                on.value.onTransfer()
                true
            },
            CustomAccessibilityAction(speak) {
                on.value.onSpeak()
                true
            },
        )
    }
}
