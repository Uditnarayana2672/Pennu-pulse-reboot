package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme

/** The comp's line-art CFO "him" (`cfoSvg`), in its 64 × 72 view box: body, ledger, head, hair, brows, glasses, nose and mouth. */
private val CFO_PATHS = listOf(
    "M10 72c1.5-12 9-18.5 22-19.5 13 1 20.5 7.5 22 19.5",
    "M27 53l5 6 5-6",
    "M28.5 46.5v6.5M35.5 46.5v6.5",
    "M41 58.5l10-2.2 2 9.6-10 2.2z",
    "M46 57.4l2 9.6",
    "M37.5 63.5c2.2-.6 4-.5 5.5.3",
    "M21 31c0-9.5 4.8-15 11-15s11 5.5 11 15-4.6 15.5-11 15.5S21 40.5 21 31z",
    "M21.4 27.5c1.2-7.5 6-11.8 11.6-11.4 5.4.4 9.5 4.6 10 11.2-3.6-3.4-8-4.6-12.6-4-3.6.5-6.6 1.9-9 4.2z",
    "M24.3 26.6q2.8-1.3 5.6 0M34.1 26.6q2.8-1.3 5.6 0",
    "M30.6 31h2.8",
    "M32 33.5v3.4l-1.4.6",
    "M29 40q3 2 6 0",
)
private const val VIEW_W = 64f
private const val VIEW_H = 72f
private const val STROKE = 1.5f
private const val LENS_R = 3.4f
private const val EYE_R = 0.95f

/**
 * The AI CFO character, still (PP-D70, THEME.md §7): single-weight `ink` strokes, no fills except the eyes. Step 5 ships this
 * static figure in the chat composer's slot; the Rive packs and their reactions arrive later. Decorative for TalkBack.
 */
@Composable
fun CfoFigure(
    modifier: Modifier = Modifier,
    width: Dp = 44.dp,
) {
    val ink = PennyTheme.colors.ink
    val paths = remember { CFO_PATHS.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.size(width, width * (VIEW_H / VIEW_W))) {
        val k = size.width / VIEW_W
        scale(k, k, pivot = Offset.Zero) {
            val stroke = Stroke(width = STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)
            paths.forEach { drawPath(it, ink, style = stroke) }
            drawCircle(ink, LENS_R, Offset(27.2f, 31f), style = stroke)
            drawCircle(ink, LENS_R, Offset(36.8f, 31f), style = stroke)
            drawCircle(ink, EYE_R, Offset(27.2f, 31.2f))
            drawCircle(ink, EYE_R, Offset(36.8f, 31.2f))
        }
    }
}
