package app.pennypulse.core.ui.components

import android.content.ContentResolver
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.semibold
import kotlinx.coroutines.delay

/**
 * [why] is the one-sentence reason a post-log line was chosen; tapping the toast swaps it in (S4-C2, P10 Part 0 answer 2). [pulse] gives
 * the save its heartbeat line and haptic (THEME.md §6); only new, same-day, non-transfer saves ask for it (S4-C9).
 */
data class ToastMessage(
    val title: String,
    val subtitle: String? = null,
    val id: Long = 0,
    val why: String? = null,
    val pulse: Boolean = false,
    /** A trailing action such as "Undo" (LLD 07 §4); the toast then stays [ACTION_TOAST_MS] so there is time to tap it. */
    val action: ToastAction? = null,
)

data class ToastAction(val label: String, val onClick: () -> Unit)

/** How long a toast with an action stays: the review list's Undo window (LLD 07 §4: 5 seconds). */
const val ACTION_TOAST_MS = 5_000L
private const val TOAST_MS = 2_800L

/** One toast at a time, shown for 2.8s like the comp (`flash`). A new one replaces the old at once, so a running pulse is cancelled, never queued. */
@Stable
class ToastController {
    var current: ToastMessage? by mutableStateOf(null)
        private set
    private var counter = 0L

    fun show(title: String, subtitle: String? = null, why: String? = null, pulse: Boolean = false, action: ToastAction? = null) {
        current = ToastMessage(title, subtitle, ++counter, why, pulse, action)
    }

    /** Shows the reason in place of the second line and keeps the toast up for another full stretch. No second pulse. */
    fun explain() {
        val message = current ?: return
        val why = message.why ?: return
        current = message.copy(subtitle = why, why = null, pulse = false, id = ++counter)
    }

    fun dismiss() {
        current = null
    }
}

val LocalToast = compositionLocalOf { ToastController() }

/** Wraps the app: content plus the toast, bottom 96px, 16px side margins, ink fill (comp `hasToast`). */
@Composable
fun ToastHost(controller: ToastController = remember { ToastController() }, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalToast provides controller) {
        Box(Modifier.fillMaxSize()) {
            content()
            val msg = controller.current
            val haptic = LocalHapticFeedback.current
            val resolver = LocalContext.current.contentResolver
            val sweep = remember { Animatable(PULSE_END) }
            LaunchedEffect(msg?.id) {
                if (msg != null) {
                    delay(if (msg.action != null) ACTION_TOAST_MS else TOAST_MS)
                    controller.dismiss()
                }
            }
            // A new save restarts this effect, which cancels a sweep still running (THEME.md §6). Reduce motion keeps the haptic and the
            // static check mark, and drops the line.
            LaunchedEffect(msg?.id) {
                if (msg?.pulse == true) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (animationsOn(resolver)) {
                        sweep.snapTo(0f)
                        sweep.animateTo(PULSE_END, tween(PULSE_MS, easing = LinearEasing))
                    }
                }
            }
            AnimatedVisibility(
                visible = msg != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                msg?.let {
                    PennyToast(
                        it.title,
                        it.subtitle,
                        pulse = sweep.value.takeIf { _ -> it.pulse },
                        onClick = it.why?.let { _ -> controller::explain },
                        action = it.action?.let { a ->
                            a.copy(onClick = {
                                controller.dismiss()
                                a.onClick()
                            })
                        },
                    )
                }
            }
        }
    }
}

/** The pulse length and the sweep, in path lengths: the line enters at 0, and at [PULSE_END] its tail has left the toast. */
private const val PULSE_MS = 500
private const val PULSE_TAIL = 0.35f
private const val PULSE_END = 1f + PULSE_TAIL

/** Android's "Remove animations" (animator duration 0) is the system's Reduce motion switch. */
private fun animationsOn(resolver: ContentResolver): Boolean = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/** One heartbeat across [width]: flat, a small bump, the spike, a dip, flat, a last small bump (relative x, relative height). */
private val HEARTBEAT = listOf(
    0f to 0f, 0.30f to 0f, 0.36f to -0.25f, 0.42f to 0.2f, 0.50f to -1f, 0.58f to 0.6f, 0.64f to 0f, 0.78f to 0f, 0.84f to -0.3f, 0.90f to 0f, 1f to 0f,
)

/** The save toast. [pulse] is the sweep position (null: no line); [onClick] (when there is a reason to show) swaps it in. */
@Composable
fun PennyToast(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    pulse: Float? = null,
    onClick: (() -> Unit)? = null,
    action: ToastAction? = null,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    val whyLabel = stringResource(R.string.ui_toast_why)
    val line = c.inkOnFill.copy(alpha = PULSE_ALPHA)
    Row(
        modifier.padding(start = PennyTheme.spacing.screen, end = PennyTheme.spacing.screen, bottom = 96.dp).fillMaxWidth()
            .shadow(14.dp, shape, ambientColor = c.bgDeep, spotColor = c.bgDeep)
            .background(c.ink, shape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = whyLabel, role = Role.Button, onClick = onClick) else Modifier)
            .drawWithContent {
                drawContent()
                if (pulse != null) drawHeartbeat(pulse, line)
            }
            .padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s12)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        TablerIcon("check", size = 17.dp, tint = c.inkOnFill)
        Column(Modifier.weight(1f)) {
            BasicText(title, style = PennyTheme.type.s13.semibold().colored(c.inkOnFill))
            if (subtitle != null) {
                BasicText(
                    subtitle,
                    style = PennyTheme.type.s115.colored(c.inkOnFill.copy(alpha = 0.66f)),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                )
            }
        }
        if (action != null) {
            BasicText(
                action.label,
                style = PennyTheme.type.s13.semibold().colored(c.inkOnFill),
                modifier = Modifier.clickable(role = Role.Button, onClick = action.onClick).padding(PennyTheme.spacing.s8),
            )
        }
    }
}

private const val PULSE_ALPHA = 0.55f
private val PULSE_HEIGHT = 9.dp
private val PULSE_STROKE = 1.5.dp
private val PULSE_BASELINE = 6.dp

/** A thin heartbeat along the toast's bottom edge: the part of the path between [position] - the tail and [position]. */
private fun DrawScope.drawHeartbeat(position: Float, color: Color) {
    val from = (position - PULSE_TAIL).coerceIn(0f, 1f)
    val to = position.coerceIn(0f, 1f)
    if (to <= from) return
    val baseline = size.height - PULSE_BASELINE.toPx()
    val height = PULSE_HEIGHT.toPx()
    val full = Path().apply {
        HEARTBEAT.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * size.width, baseline + y * height) else lineTo(x * size.width, baseline + y * height) }
    }
    val measure = PathMeasure().apply { setPath(full, false) }
    val part = Path()
    measure.getSegment(from * measure.length, to * measure.length, part, true)
    drawPath(part, color, style = Stroke(width = PULSE_STROKE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
