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
import androidx.compose.ui.graphics.Color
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
    /** Solid `accent`: the Home period progress bar and "moving too fast" rows still under their limit. */
    Plain,

    /** `neg` stripes on the track at 115 degrees: a Home row that has passed its limit. */
    Hatch,

    /** `ok` to `warn` (62%) to `bad`, stretched over the whole track so a short fill shows only the green end: the Budget rows. */
    Ramp,
}

private const val WARN_STOP = 0.62f
private const val HATCH_DP = 3
private const val HATCH_ANGLE = 115.0

/**
 * The budget bar of the comp: a 4dp track in the theme's `track` colour with an optional 1.5dp pace tick that overhangs it by 3dp.
 * [fillTenths] is the share of the track filled, in tenths of a percent (452 = 45.2%). The ramp is anchored to the full track
 * and clipped to the fill. Colour never carries meaning alone (S-NF-3): the row's status word and its "over" figure say the same,
 * and [description] feeds TalkBack. [reserveMarkerSpace] keeps the tick's overhang without drawing it, so a row with no pace (a fixed
 * commitment) stays the same height as its neighbours.
 */
@Composable
fun PaceProgressBar(
    fillTenths: Int,
    modifier: Modifier = Modifier,
    paceTenths: Int? = null,
    fill: BarFill = BarFill.Plain,
    height: Dp = 4.dp,
    markerColor: Color? = null,
    description: String? = null,
    reserveMarkerSpace: Boolean = false,
) {
    val colors = PennyTheme.colors
    val markerOverhang = if (paceTenths != null || reserveMarkerSpace) 3.dp else 0.dp
    val a11y = description?.let { Modifier.semantics { contentDescription = it } } ?: Modifier
    Box(modifier.fillMaxWidth().height(height + markerOverhang * 2).then(a11y)) {
        Canvas(Modifier.fillMaxWidth().height(height + markerOverhang * 2)) {
            val h = height.toPx()
            val top = markerOverhang.toPx()
            val trackW = size.width
            val radius = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(colors.track, Offset(0f, top), Size(trackW, h), radius)
            val w = trackW * fillTenths.coerceIn(0, 1000) / 1000f
            if (w > 0f) {
                val clip = Path().apply { addRoundRect(RoundRect(0f, top, w, top + h, radius)) }
                clipPath(clip) {
                    val brush =
                        when (fill) {
                            BarFill.Ramp ->
                                Brush.horizontalGradient(
                                    colorStops = arrayOf(0f to colors.ok, WARN_STOP to colors.warn, 1f to colors.bad),
                                    startX = 0f,
                                    endX = trackW,
                                )
                            BarFill.Hatch -> {
                                val period = HATCH_DP.dp.toPx() * 2
                                val a = Math.toRadians(HATCH_ANGLE)
                                Brush.linearGradient(
                                    0f to colors.neg,
                                    0.5f to colors.neg,
                                    0.5f to colors.track,
                                    1f to colors.track,
                                    start = Offset(0f, top),
                                    end = Offset((sin(a) * period).toFloat(), top + (-cos(a) * period).toFloat()),
                                    tileMode = TileMode.Repeated,
                                )
                            }
                            BarFill.Plain -> Brush.linearGradient(listOf(colors.accent, colors.accent))
                        }
                    drawRect(brush, Offset(0f, top), Size(w, h))
                }
            }
            if (paceTenths != null) {
                val x = trackW * paceTenths.coerceIn(0, 1000) / 1000f
                drawRect(markerColor ?: colors.paceMarker, Offset(x, 0f), Size(1.5.dp.toPx(), h + markerOverhang.toPx() * 2))
            }
        }
    }
}
