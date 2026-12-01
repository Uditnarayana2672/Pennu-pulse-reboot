package app.pennypulse.core.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme

private val BAR = 3.dp
private val GAP = 2.dp
private val QUIET = 3.dp

/** A new bar every 60 ms: the wave visibly rolls while the microphone is open, even in silence. */
private const val SAMPLE_NANOS = 60_000_000L
private const val HISTORY = 160

/**
 * The microphone's loudness rolling past, newest on the right (Udit, 30 Nov 2026: show that it is capturing, as Claude Code does).
 * [level] is the loudness now, 0 to 1. It draws only what the microphone reports; silence rolls as a row of dots.
 */
@Composable
fun Waveform(
    level: Float,
    modifier: Modifier = Modifier,
    height: Dp = 24.dp,
    color: Color = PennyTheme.colors.hi,
) {
    val now by rememberUpdatedState(level)
    val samples = remember { ArrayDeque<Float>() }
    var taken by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { time ->
                if (time - last >= SAMPLE_NANOS) {
                    last = time
                    samples.addLast(now.coerceIn(0f, 1f))
                    if (samples.size > HISTORY) samples.removeFirst()
                    taken++
                }
            }
        }
    }
    Canvas(modifier.height(height)) {
        taken // Read here, so each new sample redraws without recomposing.
        val bar = BAR.toPx()
        val step = bar + GAP.toPx()
        val quiet = QUIET.toPx()
        val count = (size.width / step).toInt()
        for (back in 0 until count) {
            val sample = samples.getOrNull(samples.lastIndex - back) ?: 0f
            val tall = quiet + (size.height - quiet) * sample
            val x = size.width - bar - back * step
            val alpha = if (back < samples.size) 1f else 0.35f
            drawRoundRect(color.copy(alpha = alpha), Offset(x, (size.height - tall) / 2), Size(bar, tall), CornerRadius(bar / 2))
        }
    }
}
