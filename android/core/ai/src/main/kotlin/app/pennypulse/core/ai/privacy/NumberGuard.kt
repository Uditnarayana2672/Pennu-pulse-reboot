package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.money.Money
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Every number the model was given (LLD 21 §11.2, FC-52): the numbers in the shaped request it saw, plus any amounts the caller adds
 * (step results). An amount counts in rupees, exact and rounded to the rupee, so "₹1,234" grounds "₹1,234.40".
 */
class GroundedNumbers private constructor(val values: Set<BigDecimal>) {
    fun contains(value: BigDecimal): Boolean = value.stripTrailingZeros() in values

    operator fun plus(other: GroundedNumbers) = GroundedNumbers(values + other.values)

    companion object {
        fun of(
            texts: List<String> = emptyList(),
            amounts: List<Money> = emptyList(),
            counts: List<Long> = emptyList(),
        ): GroundedNumbers {
            val set = mutableSetOf<BigDecimal>()
            texts.forEach { t -> Numbers.find(t).forEach { set += it.value } }
            amounts.forEach { m ->
                val exact = BigDecimal.valueOf(m.abs().minor, 2)
                set += exact.stripTrailingZeros()
                set += exact.setScale(0, RoundingMode.HALF_UP).stripTrailingZeros()
            }
            counts.forEach { set += BigDecimal.valueOf(it).stripTrailingZeros() }
            return GroundedNumbers(set)
        }
    }
}

/** What the guard checked, for the trace ("9 numbers, 9 match, 0 invented"). */
data class GuardReport(val checked: List<String>, val invented: List<String>) {
    val passed: Boolean get() = invented.isEmpty()
}

/**
 * The number guard (S7-C5, LLD 09 §4, FC-52): every number in a cloud answer must be one the model was given, a small count (31 or
 * less, so days and dates pass) or a year. Run it on the answer BEFORE placeholders are filled: a placeholder is not a number, and
 * the values it stands for were never given to the model. An answer that fails is replaced by the template (part E/F).
 */
object NumberGuard {
    private val SMALL = BigDecimal(31)
    private const val FIRST_YEAR = 1900
    private const val LAST_YEAR = 2100

    fun check(
        maskedAnswer: String,
        grounded: GroundedNumbers,
    ): GuardReport {
        val found = Numbers.find(maskedAnswer)
        val invented = found.filterNot { allowed(it.value, grounded) }.map { it.text }
        return GuardReport(found.map { it.text }, invented)
    }

    private fun allowed(
        value: BigDecimal,
        grounded: GroundedNumbers,
    ): Boolean {
        if (grounded.contains(value)) return true
        val whole = value.stripTrailingZeros().scale() <= 0
        if (whole && value <= SMALL) return true
        return whole && value.toInt() in FIRST_YEAR..LAST_YEAR
    }
}
