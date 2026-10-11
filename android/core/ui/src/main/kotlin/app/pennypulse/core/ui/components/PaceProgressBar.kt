package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import kotlin.math.cos
import kotlin.math.sin

enum class BarFill {
    /** Solid ink: the Home "moving too fast" bars and the period progress bar. */
    Plain,

    /** The green-to-red ramp, stretched over the whole track: the Budget rows. */
    Ramp,
}

/**
 * A 3px bar with an optional pace marker (S-BU-5). [fillTenths] is the share of the track filled, in tenths of
 * a percent (452 = 45.2%). A breach draws the ink/dim hatch instead of a solid fill, so meaning never rests on colour alone.
 * Colour never carries meaning alone (S-NF-3): [description] feeds TalkBack.
 */
@Composable
fun PaceProgressBar(
    fillTenths: Int,
    modifier: Modifier = Modifier,
    paceTenths: Int? = null,
    fill: BarFill = BarFill.Plain,
    breach: Boolean = false,
    height: Dp = 3.dp,
    description: String? = null,
) {
    val colors = PennyTheme.colors
    val markerOverhang = 3.dp
    val a11y = description?.let { Modifier.semantics { contentDescription = it } } ?: Modifier
    Box(modifier.fillMaxWidth().height(height + markerOverhang * 2).then(a11y)) {
        Canvas(Modifier.fillMaxWidth().height(height + markerOverhang * 2)) {
            val h = height.toPx()
            val top = markerOverhang.toPx()
            val trackW = size.width
            val radius = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(colors.hairline, Offset(0f, top), Size(trackW, h), radius)
            val w = trackW * fillTenths.coerceIn(0, 1000) / 1000f
            if (w > 0f) {
                val clip = Path().apply { addRoundRect(RoundRect(0f, top, w, top + h, radius)) }
                clipPath(clip) {
                    val brush =
                        when {
                            breach -> {
                                val period = 6.dp.toPx()
                                val a = Math.toRadians(115.0)
                                val dx = (sin(a) * period).toFloat()
                                val dy = (-cos(a) * period).toFloat()
                                Brush.linearGradient(
                                    0f to colors.ink,
                                    0.5f to colors.ink,
                                    0.5f to colors.mutedDim,
                                    1f to colors.mutedDim,
                                    start = Offset(0f, top),
                                    end = Offset(dx, top + dy),
                                    tileMode = TileMode.Repeated,
                                )
                            }
                            fill == BarFill.Ramp ->
                                Brush.horizontalGradient(
                                    colorStops = RampColors.gradient.toTypedArray(),
                                    startX = 0f,
                                    endX = trackW,
                                )
                            else -> Brush.linearGradient(listOf(colors.ink, colors.ink))
                        }
                    drawRect(brush, Offset(0f, top), Size(w, h))
                }
            }
            if (paceTenths != null) {
                val x = trackW * paceTenths.coerceIn(0, 1000) / 1000f
                drawRect(colors.paceMarker, Offset(x, 0f), Size(1.5.dp.toPx(), h + markerOverhang.toPx() * 2))
            }
        }
    }
}
