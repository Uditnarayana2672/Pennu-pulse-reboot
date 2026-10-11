package app.pennypulse.domain.ramp

/** An sRGB colour as 0..255 channels. Plain data so :core:domain stays free of UI types. */
data class Rgb(val r: Int, val g: Int, val b: Int)

/**
 * The green-to-red budget ramp (comp's `rampAt` / `rampInk`). Integer maths only:
 * percentages are passed as tenths of a percent (45.2% -> 452).
 */
object Ramp {
    private data class Stop(val tenths: Int, val rgb: Rgb)

    private val stops =
        listOf(
            Stop(0, Rgb(40, 150, 90)),
            Stop(330, Rgb(67, 193, 122)),
            Stop(520, Rgb(190, 210, 96)),
            Stop(660, Rgb(232, 210, 74)),
            Stop(800, Rgb(232, 160, 60)),
            Stop(920, Rgb(224, 83, 58)),
            Stop(1000, Rgb(190, 40, 42)),
        )

    /** Colour at [tenths] of a percent, clamped to 0..1000. */
    fun at(tenths: Int): Rgb {
        val t = tenths.coerceIn(0, 1000)
        for (i in 1 until stops.size) {
            val a = stops[i - 1]
            val b = stops[i]
            if (t <= b.tenths) {
                val span = b.tenths - a.tenths

                fun mix(
                    x: Int,
                    y: Int,
                ): Int = if (span == 0) x else x + roundDiv((y - x).toLong() * (t - a.tenths), span.toLong()).toInt()
                return Rgb(mix(a.rgb.r, b.rgb.r), mix(a.rgb.g, b.rgb.g), mix(a.rgb.b, b.rgb.b))
            }
        }
        return stops.last().rgb
    }

    /** Stops as (tenths, rgb) for drawing the gradient. */
    val gradientStops: List<Pair<Int, Rgb>> get() = stops.map { it.tenths to it.rgb }

    /** True when dark ink (#0E0E10) has the better contrast on [bg]; false means light ink (#F2F2F3). */
    fun prefersDarkInk(bg: Rgb): Boolean {
        val l = relativeLuminance(bg)
        return (l + 0.05) / 0.05 >= 1.05 / (l + 0.05)
    }

    // WCAG relative luminance. Floating point is fine here: it is colour maths, not money.
    private fun relativeLuminance(c: Rgb): Double {
        fun lin(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * lin(c.r) + 0.7152 * lin(c.g) + 0.0722 * lin(c.b)
    }

    private fun roundDiv(
        n: Long,
        d: Long,
    ): Long = Math.floorDiv(2 * n + d, 2 * d)
}
