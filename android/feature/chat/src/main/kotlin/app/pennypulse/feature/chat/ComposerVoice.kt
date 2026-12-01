package app.pennypulse.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R as UiR
import app.pennypulse.core.ui.components.MicIcon
import app.pennypulse.core.ui.components.Waveform
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.voice.SpeechUi
import kotlinx.coroutines.delay

/** How far the finger travels to lock (up) or cancel (left), and how short a press is a plain tap (which starts hands-free). */
private val LOCK_DISTANCE = 72.dp
private val CANCEL_DISTANCE = 96.dp
private const val TAP_MS = 300L

/**
 * The Ask Penny mic (P14 E3, approved: hold to record, release sends, slide up locks, slide left cancels). No comp target: this is a
 * new element. A quick tap, a TalkBack double tap, or a mic that starts after the permission dialog record hands-free instead; the
 * same button then sends. While locked the button is the Send button.
 */
@Composable
internal fun MicButton(state: ChatUiState, actions: ChatActions) {
    val c = PennyTheme.colors
    val haptic = LocalHapticFeedback.current
    val lockPx = with(LocalDensity.current) { LOCK_DISTANCE.toPx() }
    val cancelPx = with(LocalDensity.current) { CANCEL_DISTANCE.toPx() }
    val listening = state.voice is SpeechUi.Listening || state.voice is SpeechUi.NeedsPermission
    val locked = rememberUpdatedState(state.voiceLocked)
    val speak = stringResource(UiR.string.ui_mic_speak)
    val send = stringResource(R.string.chat_send)
    val cancel = stringResource(R.string.chat_voice_cancel)
    val on = rememberUpdatedState(actions)
    Box(
        Modifier.size(44.dp).background(if (listening) c.accent else c.surface, CircleShape)
            .pennyBorder(if (listening) c.accent else c.hairline, CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (locked.value) {
                        // Hands-free: this press is the Send button.
                        do {
                            val e = awaitPointerEvent()
                            e.changes.forEach { it.consume() }
                        } while (e.changes.any { it.pressed })
                        on.value.onMicFinish()
                        return@awaitEachGesture
                    }
                    on.value.onMicStart(false)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    var lockedNow = false
                    var cancelled = false
                    var last = down
                    do {
                        val e = awaitPointerEvent()
                        val p = e.changes.first()
                        last = p
                        val dx = p.position.x - down.position.x
                        val dy = p.position.y - down.position.y
                        if (!lockedNow && !cancelled) {
                            if (dy < -lockPx) {
                                lockedNow = true
                                on.value.onMicLock()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else if (dx < -cancelPx) {
                                cancelled = true
                                on.value.onMicCancel()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    when {
                        lockedNow || cancelled -> Unit
                        last.uptimeMillis - down.uptimeMillis < TAP_MS -> on.value.onMicLock()
                        else -> on.value.onMicFinish()
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = if (state.voiceLocked) send else speak
                onClick {
                    if (listening) on.value.onMicFinish() else on.value.onMicStart(true)
                    true
                }
                if (listening) {
                    customActions = listOf(
                        CustomAccessibilityAction(cancel) {
                            on.value.onMicCancel()
                            true
                        },
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (state.voiceLocked && state.voice is SpeechUi.Listening) {
            TablerIcon("send", size = 18.dp, tint = c.onAccent)
        } else {
            MicIcon(if (listening) c.onAccent else c.ink)
        }
    }
}

/**
 * Where the input was while recording: the rolling wave of what the microphone hears, the time, and "Slide to cancel" / "Slide up to
 * lock" (hands-free: a Cancel chip).
 */
@Composable
internal fun RecordingBar(state: ChatUiState, actions: ChatActions, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            seconds++
        }
    }
    val level = (state.voice as? SpeechUi.Listening)?.level ?: 0f
    val listening = stringResource(UiR.string.ui_listening)
    Row(
        modifier.heightIn(min = 44.dp).background(c.surface, shape).pennyBorder(c.hairline, shape)
            .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s8)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = listening
            },
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Waveform(level, Modifier.weight(1f))
        BasicText("%d:%02d".format(seconds / 60, seconds % 60), style = PennyTheme.type.s13.colored(c.ink))
        Box(contentAlignment = Alignment.CenterEnd) {
            if (state.voiceLocked) {
                BasicText(
                    stringResource(R.string.chat_voice_cancel),
                    style = PennyTheme.type.chip.colored(c.ink),
                    modifier = Modifier.pennyBorder(c.hairlineMedium, RoundedCornerShape(PennyTheme.radii.r8))
                        .clickable(role = Role.Button, onClick = actions.onMicCancel)
                        .padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s5),
                )
            } else {
                BasicText(stringResource(R.string.chat_voice_slide_cancel), style = PennyTheme.type.s11.colored(c.muted), softWrap = false)
            }
        }
    }
}

/** The caption under a spoken message (UI-only marker). */
@Composable
internal fun ByVoiceCaption(modifier: Modifier = Modifier) {
    BasicText(stringResource(R.string.chat_by_voice), style = PennyTheme.type.s95.colored(PennyTheme.colors.mutedDim), modifier = modifier.fillMaxWidth())
}

/** While holding: where to slide to lock, above the mic. */
@Composable
internal fun LockHint(modifier: Modifier = Modifier) {
    BasicText(
        stringResource(R.string.chat_voice_slide_lock),
        style = PennyTheme.type.s11.colored(PennyTheme.colors.muted),
        softWrap = false,
        modifier = modifier,
    )
}
