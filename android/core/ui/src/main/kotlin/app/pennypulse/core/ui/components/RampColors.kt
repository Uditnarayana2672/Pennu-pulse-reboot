package app.pennypulse.core.ui.components

import androidx.compose.ui.graphics.Color
import app.pennypulse.core.ui.theme.PennyColors
import app.pennypulse.domain.ramp.Ramp
import app.pennypulse.domain.ramp.Rgb

private fun Rgb.toColor() = Color(r, g, b)

/** The green-to-red budget ramp as Compose colours (maths lives in :core:domain, tested there). */
object RampColors {
    /** Colour at [tenths] of a percent used (452 = 45.2%). */
    fun at(tenths: Int): Color = Ramp.at(tenths).toColor()

    /** Ink that contrasts with [background]: dark `inkOnFill` on light ramp colours, light `ink` on deep ones. */
    fun inkOn(
        background: Color,
        colors: PennyColors,
    ): Color =
        if (Ramp.prefersDarkInk(
                Rgb(
                    (background.red * 255f + 0.5f).toInt(),
                    (background.green * 255f + 0.5f).toInt(),
                    (
                        background.blue *
                            255f +
                            0.5f
                        ).toInt(),
                ),
            )
        ) {
            colors.inkOnFill
        } else {
            colors.ink
        }

    /** Gradient stops as fractions of the full track (0f..1f). */
    val gradient: List<Pair<Float, Color>> = Ramp.gradientStops.map { (t, c) -> (t / 1000f) to c.toColor() }
}
