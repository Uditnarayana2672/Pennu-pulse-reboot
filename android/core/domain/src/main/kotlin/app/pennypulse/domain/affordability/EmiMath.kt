package app.pennypulse.domain.affordability

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * The EMI arithmetic (LLD 24 §6 N19, N25). Money in and out is `Long` minor units and rates are basis points; [BigDecimal] is used
 * inside this object only, so no binary floating point touches money.
 *
 * Rounding, written down: an instalment is rounded HALF_UP to the minor unit; GST and fees are rounded HALF_UP to the minor unit;
 * the yearly rate is solved to 40 digits and rounded HALF_UP to a whole basis point.
 */
object EmiMath {
    private val MC = MathContext(40, RoundingMode.HALF_EVEN)
    private val BPS = BigDecimal(10_000)
    private val TWELVE = BigDecimal(12)
    private const val ITERATIONS = 200

    /** The standard instalment `P·r(1+r)^n / ((1+r)^n − 1)` with `r` the yearly rate over 12; a zero rate splits the principal evenly (rounded up). */
    fun instalment(
        principal: Long,
        annualRateBps: Int,
        months: Int,
    ): Long {
        require(months > 0) { "afford_emi_months" }
        if (principal <= 0L) return 0L
        if (annualRateBps <= 0) return -Math.floorDiv(-principal, months.toLong())
        val r = BigDecimal(annualRateBps).divide(BPS, MC).divide(TWELVE, MC)
        val growth = BigDecimal.ONE.add(r).pow(months, MC)
        val value = BigDecimal(principal).multiply(r).multiply(growth).divide(growth.subtract(BigDecimal.ONE), MC)
        return value.setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /** Interest of a loan paid in [months] standard instalments: instalments in total less the principal (never below zero). */
    fun interest(
        principal: Long,
        annualRateBps: Int,
        months: Int,
    ): Long = (instalment(principal, annualRateBps, months) * months - principal).coerceAtLeast(0L)

    /** [bps] of [base], rounded HALF_UP (GST, shares). */
    fun share(
        base: Long,
        bps: Int,
    ): Long = BigDecimal(base).multiply(BigDecimal(bps)).divide(BPS, MC).setScale(0, RoundingMode.HALF_UP).longValueExact()

    /** The implied yearly rate of a monthly instalment: the rate at which [months] instalments of [monthly] repay [principal]. Null if none fits. */
    fun impliedAnnualRateBps(
        principal: Long,
        monthly: Long,
        months: Int,
    ): Int? = effectiveAnnualRateBps(principal, (1..months).map { it to monthly })

    /**
     * The effective yearly rate (IRR) of real cash flows: [received] arrives now (what the buyer gets, net of what they pay upfront), and
     * each `(month, amount)` in [payments] leaves at that month. Solved for the monthly rate by bisection, then compounded to a year
     * `(1 + monthly)^12 − 1`. Returns basis points, negative when the buyer pays back less than they received, and null when [received]
     * is not positive (fees swallow the whole amount: no rate describes it).
     */
    fun effectiveAnnualRateBps(
        received: Long,
        payments: List<Pair<Int, Long>>,
    ): Int? {
        if (received <= 0L || payments.isEmpty()) return null
        val base = BigDecimal(received)
        fun gap(rate: BigDecimal): BigDecimal {
            val factor = BigDecimal.ONE.add(rate)
            val value = payments.fold(BigDecimal.ZERO) { sum, (month, amount) -> sum.add(BigDecimal(amount).divide(factor.pow(month, MC), MC)) }
            return base.subtract(value)
        }
        var low = BigDecimal("-0.5")
        var high = BigDecimal.ONE
        if (gap(high).signum() < 0) return null
        repeat(ITERATIONS) {
            val mid = low.add(high).divide(BigDecimal(2), MC)
            if (gap(mid).signum() < 0) low = mid else high = mid
        }
        val monthly = low.add(high).divide(BigDecimal(2), MC)
        val yearly = BigDecimal.ONE.add(monthly).pow(12, MC).subtract(BigDecimal.ONE)
        return yearly.multiply(BPS).setScale(0, RoundingMode.HALF_UP).intValueExact()
    }
}
