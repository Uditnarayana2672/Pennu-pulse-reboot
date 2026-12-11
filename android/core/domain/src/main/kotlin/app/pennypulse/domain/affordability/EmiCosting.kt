package app.pennypulse.domain.affordability

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One payment of a plan: [amount] leaves the user's money on [date]. */
data class Payment(val date: LocalDate, val amount: Long)

/**
 * What an EMI offer really costs (LLD 24 §6 N19, N25).
 *
 * Two views, by decision Q0 (b): the **guard view** ([extraGuard], [totalGuard], [effectiveRateBps], [instalments]) counts only what the user
 * or the offer states: the interest, a stated fee, and GST on both when the offer says it is paid by credit card. The **shown view**
 * ([extraShown], [totalShown]) also adds the default fee and GST on the interest when the payer is unknown, so the warning and the total
 * on the answer are never kinder than reality. Only the guard view feeds G3 and G4.
 */
data class EmiCost(
    val offerId: String,
    val months: Int,
    val monthly: Long,
    val down: Long,
    val financed: Long,
    val interest: Long,
    val gstGuard: Long,
    val feeUpfront: Long,
    val extraGuard: Long,
    val totalGuard: Long,
    val extraShown: Long,
    val totalShown: Long,
    /** Null when no rate describes the flows. */
    val effectiveRateBps: Int?,
    /** The monthly amount and the rate the offer gave disagree (AF-E86): the higher total was used until the user says which is right. */
    val rateMonthlyMismatch: Boolean,
    val instalments: List<Payment>,
    /** Paid today: the down payment and any fee with its GST. */
    val upfront: Long,
    val assumptions: List<Assumption>,
) {
    /** Every payment of the schedule, oldest first: the upfront one today, then the instalments. */
    fun payments(today: LocalDate): List<Payment> = (if (upfront > 0L) listOf(Payment(today, upfront)) else emptyList()) + instalments
}

class EmiCosting(private val rules: AffordRules) {
    /** Costs [offer] for a purchase of [price] made on [today]. */
    fun cost(
        offer: EmiOffer,
        price: Long,
        today: LocalDate,
    ): EmiCost {
        val assumptions = mutableListOf<Assumption>()
        val down = offer.downPaymentMinor
        val financed = (price - down).coerceAtLeast(0L)
        val n = offer.months

        // The monthly amount: the offer's own; else from its rate; else a no-cost split. Both given and different: the higher total.
        val fromRate = offer.rateBps?.let { EmiMath.instalment(financed, it, n) }
        val monthly = when {
            offer.monthlyMinor != null && fromRate != null -> maxOf(offer.monthlyMinor, fromRate)
            offer.monthlyMinor != null -> offer.monthlyMinor
            fromRate != null -> fromRate
            else -> -Math.floorDiv(-financed, n.toLong())
        }
        val mismatch = offer.monthlyMinor != null && fromRate != null && Math.abs(offer.monthlyMinor - fromRate) * 100L > fromRate.coerceAtLeast(1L)
        val payments = monthly * n
        val interest = (payments - financed).coerceAtLeast(0L)

        // GST is charged on interest and fees of credit-card EMIs, including the interest inside a "no-cost" EMI (estimated at the assumed rate).
        val interestForGst = if (interest > 0L || offer.type != OfferType.NO_COST) interest else EmiMath.interest(financed, rules.assumedCardRateBps, n)
        val interestEstimated = interest == 0L && offer.type == OfferType.NO_COST && offer.monthlyMinor != null
        if (interestEstimated) assumptions += Assumption(AssumptionCode.ASSUMED_CARD_RATE)
        val statedFee = offer.feeMinor ?: 0L
        val card = offer.paidBy == PaidBy.CREDIT_CARD

        // Guard view: stated facts only.
        val gstGuard = if (card) EmiMath.share(interestForGst + statedFee, rules.gstBps) else 0L
        val gstOnFee = if (card) EmiMath.share(statedFee, rules.gstBps) else 0L
        val gstOnInterest = gstGuard - gstOnFee
        val feeUpfront = statedFee + gstOnFee
        val extraGuard = interest + gstOnInterest + feeUpfront - offer.cashbackMinor
        val totalGuard = price + extraGuard

        // Shown view: default fee when none was stated, and GST for a card or an unknown payer.
        val feeShown = offer.feeMinor ?: rules.emiDefaultFeeMinor.also { assumptions += Assumption(AssumptionCode.DEFAULT_FEE) }
        val gstApplies = offer.paidBy == PaidBy.CREDIT_CARD || offer.paidBy == PaidBy.UNKNOWN
        val gstShown = if (gstApplies) EmiMath.share(interestForGst + feeShown, rules.gstBps) else 0L
        val extraShown = interest + feeShown + gstShown - offer.cashbackMinor
        val totalShown = price + extraShown

        // Instalment amounts carry their share of the GST on interest; the last one takes the rounding.
        val gstEach = gstOnInterest / n
        val firstOn = offer.firstEmiOn ?: today.plusMonths(1)
        val schedule = (0 until n).map { j ->
            val extra = if (j == n - 1) gstOnInterest - gstEach * (n - 1) else gstEach
            Payment(firstOn.plusMonths(j.toLong()), monthly + extra)
        }
        val firstMonth = monthsAhead(today, firstOn)
        val flows = buildList {
            schedule.forEachIndexed { j, p -> add((firstMonth + j) to p.amount) }
        }
        val received = financed - feeUpfront + offer.cashbackMinor
        val rate = EmiMath.effectiveAnnualRateBps(received, flows)

        return EmiCost(
            offerId = offer.id, months = n, monthly = monthly, down = down, financed = financed, interest = interest, gstGuard = gstGuard,
            feeUpfront = feeUpfront, extraGuard = extraGuard, totalGuard = totalGuard, extraShown = extraShown, totalShown = totalShown,
            effectiveRateBps = rate, rateMonthlyMismatch = mismatch, instalments = schedule, upfront = down + feeUpfront,
            assumptions = assumptions.distinct(),
        )
    }

    /** Whole months from [today] to [on], at least one: the first instalment of a typical offer falls a month out. */
    private fun monthsAhead(
        today: LocalDate,
        on: LocalDate,
    ): Int = (((ChronoUnit.DAYS.between(today, on) * 10) + 152) / 304).toInt().coerceAtLeast(1)
}
