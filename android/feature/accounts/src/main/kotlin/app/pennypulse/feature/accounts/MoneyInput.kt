package app.pennypulse.feature.accounts

import java.math.BigDecimal

/** Exact rupee input; excess fractional paise and overflow are rejected. */
object MoneyInput {
    fun parse(text: String): Long {
        val input = text.trim().ifEmpty { "0" }
        require(Regex("[+-]?[0-9]+(\\.[0-9]{1,2})?").matches(input))
        return BigDecimal(input).movePointRight(2).longValueExact()
    }

    fun rupees(minor: Long): String = BigDecimal.valueOf(minor, 2).toPlainString()

    fun correction(text: String, original: Long?): Long? = parse(text).takeUnless { original == it }
}
