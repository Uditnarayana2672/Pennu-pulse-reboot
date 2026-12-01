package app.pennypulse.feature.speak

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.withTimeoutOrNull

/** How long + is held before it starts recording (THEME.md §6). */
const val HOLD_MS = 300L

/** What the + button can do (step 9): a tap opens the logger; a hold opens the voice screen; TalkBack gets the same as named actions. */
class PlusActions(
    val onTap: () -> Unit,
    val onHoldStart: () -> Unit,
    val onRelease: () -> Unit,
    val onExpense: () -> Unit,
    val onIncome: () -> Unit,
    val onTransfer: () -> Unit,
    val onSpeak: () -> Unit,
)

/**
 * The + button gesture (as changed by Udit on 30 Nov 2026): a tap opens the logger; holding for 300 ms opens the voice screen at once
 * with a haptic, and it listens while the finger drags anywhere. Lifting sends nothing: the screen's cross and tick decide.
 */
@Composable
fun Modifier.plusGesture(actions: PlusActions): Modifier {
    val haptic = LocalHapticFeedback.current
    val on = rememberUpdatedState(actions)
    val expense = stringResource(R.string.plus_expense)
    val income = stringResource(R.string.plus_income)
    val transfer = stringResource(R.string.plus_transfer)
    val speak = stringResource(R.string.plus_speak)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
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
            try {
                do {
                    val e = awaitPointerEvent()
                    e.changes.forEach { it.consume() }
                } while (e.changes.any { it.pressed })
            } finally {
                // Also when the system takes the gesture away: the buttons must appear.
                on.value.onRelease()
            }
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
