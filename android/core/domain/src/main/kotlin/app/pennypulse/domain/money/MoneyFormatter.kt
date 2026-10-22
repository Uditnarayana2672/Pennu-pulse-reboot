package app.pennypulse.domain.money

/**
 * en-IN formatting (lakh/crore grouping) without java.util.Locale or floating point, so it is
 * identical on every JVM and device (S-G-1). Mirrors the comp's `fmt` and `fmtR`.
 */
object MoneyFormatter {
    private const val RUPEE = "₹"

    /** "₹1,23,456" or "₹1,23,456.50" (paise shown only when non-zero), negative as "-₹…". */
    fun format(money: Money): String {
        val abs = absMinor(money)
        val paise = (abs % 100).toInt()
        val rupees = abs / 100
        val body = group(rupees) + if (paise != 0) "." + paise.toString().padStart(2, '0') else ""
        return sign(money) + RUPEE + body
    }

    /** Always two decimals, "₹3,852.00": for lists that must line up (Analysis). */
    fun formatExact(money: Money): String {
        val abs = absMinor(money)
        return sign(money) + RUPEE + group(abs / 100) + "." + (abs % 100).toString().padStart(2, '0')
    }

    /** Rounded to whole rupees (half up), like the comp's `fmtR`. */
    fun formatRounded(money: Money): String {
        val abs = absMinor(money)
        val rupees = (abs + 50) / 100
        return (if (money.minor < 0) "-" else "") + RUPEE + group(rupees)
    }

    /** Lakh/crore digit grouping of a non-negative whole number: 1234567 -> "12,34,567". */
    fun group(value: Long): String {
        require(value >= 0) { "group() takes a non-negative value" }
        val s = value.toString()
        if (s.length <= 3) return s
        val head = s.substring(0, s.length - 3)
        val tail = s.substring(s.length - 3)
        val parts = ArrayList<String>()
        var i = head.length
        while (i > 0) {
            parts.add(0, head.substring(maxOf(0, i - 2), i))
            i -= 2
        }
        return parts.joinToString(",") + "," + tail
    }

    private fun sign(m: Money) = if (m.minor < 0) "-" else ""

    // abs of Long.MIN_VALUE overflows; money is capped far below that, but stay safe.
    private fun absMinor(m: Money): Long = if (m.minor == Long.MIN_VALUE) Long.MAX_VALUE else Math.abs(m.minor)
}
