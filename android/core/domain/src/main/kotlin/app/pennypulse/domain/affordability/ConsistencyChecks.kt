package app.pennypulse.domain.affordability

import java.time.LocalDate
import java.time.YearMonth

/** Something in an answer that does not fit the rest (LLD 24 §7.5). The ask turns it into a question with the likely fix as an option. */
sealed interface Inconsistency {
    /** Monthly × months (+ down payment) is less than the price: "That adds up to less than the price. Is the monthly amount right?" */
    data class TotalBelowPrice(val total: Long, val price: Long) : Inconsistency

    /** The rate the monthly amount implies is outside what exists; null when no rate fits at all. */
    data class ImpliedRateOutOfRange(val rateBps: Int?) : Inconsistency

    /** The monthly amount and the stated rate give different instalments (AF-E86); the higher total is used until the user says which is right. */
    data object RateMonthlyMismatch : Inconsistency

    /** "No-cost", but the instalments add up to [extra] more than the price and the stated fee (G6). */
    data class NotTrulyNoCost(val extra: Long) : Inconsistency

    /** The salary day does not exist in that month: the last day is used, and the answer says so. */
    data class SalaryDayClamped(val requested: Int, val used: Int) : Inconsistency

    /** A number outside the fact's valid range; [likelyFix] is what the user probably meant (₹78,250 a month for a ₹45,000 laptop: ₹7,825). */
    data class OutOfRange(val fact: FactId, val value: Long, val likelyFix: Long?) : Inconsistency
}

class ConsistencyChecks(private val rules: AffordRules) {
    private val costing = EmiCosting(rules)

    /** The cross-field checks of an EMI offer (§7.5, N25 step 3), in the order the user should be asked about them. */
    fun offer(
        offer: EmiOffer,
        price: Long,
        today: LocalDate,
    ): List<Inconsistency> {
        val found = mutableListOf<Inconsistency>()
        val monthly = offer.monthlyMinor
        if (monthly != null) {
            monthlyRange(monthly, price)?.let { found += it }
            val total = monthly * offer.months + offer.downPaymentMinor
            if (total < price) found += Inconsistency.TotalBelowPrice(total, price)
            val financed = (price - offer.downPaymentMinor).coerceAtLeast(1L)
            val rate = EmiMath.impliedAnnualRateBps(financed, monthly, offer.months)
            if (rate == null || rate > rules.offerRateMaxBps || rate < rules.offerRateMinBps) found += Inconsistency.ImpliedRateOutOfRange(rate)
            if (offer.type == OfferType.NO_COST) {
                val extra = total - price
                if (extra > (offer.feeMinor ?: 0L)) found += Inconsistency.NotTrulyNoCost(extra)
            }
        }
        if (costing.cost(offer, price, today).rateMonthlyMismatch) found += Inconsistency.RateMonthlyMismatch
        return found
    }

    /** A monthly amount above the price cannot be right; one digit too many is the usual cause (₹78,250 for ₹7,825). */
    fun monthlyRange(
        monthly: Long,
        price: Long,
    ): Inconsistency.OutOfRange? {
        if (monthly <= price) return null
        val fix = (monthly / TEN).takeIf { it in 1..price }
        return Inconsistency.OutOfRange(FactId.EMI_MONTHLY_OR_RATE, monthly, fix)
    }

    /** A numeric answer against the fact's valid range (§7.2). */
    fun range(
        schema: FactSchema,
        value: Long,
    ): Inconsistency.OutOfRange? {
        val low = schema.min
        val high = schema.max
        val bad = low != null && value < low || high != null && value > high
        return if (bad) Inconsistency.OutOfRange(schema.id, value, null) else null
    }

    /** A salary day of 29, 30 or 31 in a shorter month falls on that month's last day (§7.5). Null when the day exists. */
    fun salaryDay(
        day: Int,
        month: YearMonth,
    ): Inconsistency.SalaryDayClamped? = if (day > month.lengthOfMonth()) Inconsistency.SalaryDayClamped(day, month.lengthOfMonth()) else null

    private companion object {
        const val TEN = 10L
    }
}
