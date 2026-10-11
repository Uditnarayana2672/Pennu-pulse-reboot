package app.pennypulse.domain.money

/** Money in minor units (paise). INR only (S-G-1). Never use floating point for amounts (CLAUDE.md rule 2). */
@JvmInline
value class Money(val minor: Long) : Comparable<Money> {
    operator fun plus(other: Money) = Money(Math.addExact(minor, other.minor))

    operator fun minus(other: Money) = Money(Math.subtractExact(minor, other.minor))

    operator fun unaryMinus() = Money(-minor)

    override fun compareTo(other: Money) = minor.compareTo(other.minor)

    val isNegative: Boolean get() = minor < 0
    val isZero: Boolean get() = minor == 0L

    fun abs() = Money(if (minor < 0) -minor else minor)

    fun coerceAtLeast(floor: Money) = if (this < floor) floor else this

    override fun toString() = "Money($minor)"

    companion object {
        val ZERO = Money(0)

        /** Hard cap for a single entered amount: ₹99,99,99,999 (C-02). */
        val MAX_ENTRY = Money(999_999_999_900L)

        fun rupees(rupees: Long) = Money(Math.multiplyExact(rupees, 100L))
    }
}

/** Sum of a collection of money values. */
fun Iterable<Money>.sum(): Money = fold(Money.ZERO) { acc, m -> acc + m }
