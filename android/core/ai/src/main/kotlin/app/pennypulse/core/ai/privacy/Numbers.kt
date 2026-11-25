package app.pennypulse.core.ai.privacy

import java.math.BigDecimal

/**
 * The numbers written in a text, as the privacy floor and the number guard read them: digits with Indian or Western grouping
 * ("1,23,456", "123,456"), decimals, a k / lakh / crore suffix, Devanagari digits. Placeholders are not numbers. Number WORDS
 * ("paanch sau") are not read here: the preparer (part D) turns them into candidates, and a model never writes them as amounts.
 * BigDecimal, never floating point.
 */
object Numbers {
    /** One number in a text: what was written, where, and its value. */
    data class Found(val text: String, val range: IntRange, val value: BigDecimal)

    private val NUMBER = Regex(
        """(?<![\d.,])(\d{1,3}(?:,\d{2,3})+|\d+)(\.\d+)?(?:\s?(k|K|lakhs?|lacs?|L|cr|crores?)(?![\p{L}\d]))?""",
    )
    private val PLACEHOLDER = Regex("""\{(?:[A-Z]+_\d+|USER_NAME|P[1-9]\d*|(?:S|r[1-9]\d*)\.[a-zA-Z0-9_.]+)\}|\b[A-Z]+_\d+\b""")
    private val THOUSAND = BigDecimal(1_000)
    private val LAKH = BigDecimal(100_000)
    private val CRORE = BigDecimal(10_000_000)

    /** Devanagari digits ० to ९ as ASCII, so "१,५००" reads as 1500. Same length, so positions still match the input. */
    fun asciiDigits(text: String): String =
        buildString(text.length) {
            for (c in text) append(if (c in '०'..'९') '0' + (c - '०') else c)
        }

    fun find(text: String): List<Found> {
        val clean = PLACEHOLDER.replace(asciiDigits(text)) { " ".repeat(it.value.length) }
        return NUMBER.findAll(clean).map { m ->
            val whole = m.groupValues[1].replace(",", "")
            val base = BigDecimal(whole + m.groupValues[2])
            val value = when (m.groupValues[3].lowercase()) {
                "k" -> base * THOUSAND
                "lakh", "lakhs", "lac", "lacs", "l" -> base * LAKH
                "cr", "crore", "crores" -> base * CRORE
                else -> base
            }
            Found(text.substring(m.range), m.range, value.stripTrailingZeros())
        }.toList()
    }
}
