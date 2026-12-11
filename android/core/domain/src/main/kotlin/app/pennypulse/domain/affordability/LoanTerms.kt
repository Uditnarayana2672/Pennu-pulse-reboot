package app.pennypulse.domain.affordability

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A long loan the user would take for the purchase (education, car, two-wheeler, home, personal; LLD 24 §7.2). The lender's own schedule
 * becomes one [EmiOffer], so the same schedule test and costing apply. Money is minor units; the rate is basis points a year.
 *
 *  - [startsOn]: when repayment starts; null means next month. A later date is a study break (AF-E88): the interest of the break is simple
 *    interest on the principal, added to what is repaid.
 *  - [floating]: a floating rate is stressed with `loanFloatingStressBps` more (AF-E89).
 *  - [feeMinor]: the processing fee when stated. An unstated fee is never charged to the guards (decision Q0 b).
 */
data class LoanTerms(
    val rateBps: Int,
    val months: Int,
    val downPaymentMinor: Long = 0L,
    val startsOn: LocalDate? = null,
    val floating: Boolean = false,
    val feeMinor: Long? = null,
) {
    init {
        require(rateBps >= 0 && months in 1..EmiOffer.MAX_MONTHS) { "afford_loan_terms" }
    }

    /** Interest that builds up before the first instalment: simple interest on the financed amount for each full month of the break. */
    fun breakInterest(
        amount: Long,
        today: LocalDate,
    ): Long {
        val first = startsOn ?: return 0L
        val breakMonths = ChronoUnit.MONTHS.between(today.plusMonths(1), first).coerceAtLeast(0L)
        val financed = (amount - downPaymentMinor).coerceAtLeast(0L)
        return EmiMath.share(financed, rateBps) * breakMonths / MONTHS_PER_YEAR
    }

    /** The loan as an EMI offer. [extraRateBps] is the floating-rate stress. */
    fun toOffer(
        amount: Long,
        today: LocalDate,
        extraRateBps: Int = 0,
    ): EmiOffer {
        val financed = (amount - downPaymentMinor).coerceAtLeast(0L) + breakInterest(amount, today)
        return EmiOffer(
            id = ID,
            months = months,
            monthlyMinor = EmiMath.instalment(financed, rateBps + extraRateBps, months),
            downPaymentMinor = downPaymentMinor,
            firstEmiOn = startsOn ?: today.plusMonths(1),
            type = OfferType.WITH_INTEREST,
            paidBy = PaidBy.FINANCE_COMPANY,
            feeMinor = feeMinor,
        )
    }

    companion object {
        const val ID = "loan"
        private const val MONTHS_PER_YEAR = 12L
    }
}
