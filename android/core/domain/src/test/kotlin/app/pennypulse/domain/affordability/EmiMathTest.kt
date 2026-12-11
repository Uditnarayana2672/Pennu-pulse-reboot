package app.pennypulse.domain.affordability

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** N19 / N25 EMI arithmetic against values worked out independently (40-digit decimals outside the codebase). */
class EmiMathTest {
    @Test fun `standard instalment of 45,000 over 6 months at 16 percent is 7,853_86`() {
        assertEquals(785_386L, EmiMath.instalment(r(45_000), 1_600, 6))
        // 6 instalments: interest is what they add up to above the principal.
        assertEquals(6 * 785_386L - r(45_000), EmiMath.interest(r(45_000), 1_600, 6))
    }

    @Test fun `a zero rate splits the principal evenly and rounds up`() {
        assertEquals(750_000L, EmiMath.instalment(r(45_000), 0, 6))
        assertEquals(333_334L, EmiMath.instalment(1_000_001L, 0, 3))
        assertEquals(0L, EmiMath.interest(r(45_000), 0, 6))
    }

    @Test fun `the effective yearly rate of 6 instalments of 7,825 on 45,000 is 15_74 percent`() {
        assertEquals(1_574, EmiMath.impliedAnnualRateBps(r(45_000), 782_500, 6))
    }

    @Test fun `a loan repaid with the standard instalment has an effective rate above its nominal one`() {
        val monthly = EmiMath.instalment(r(45_000), 1_600, 12)
        val effective = EmiMath.impliedAnnualRateBps(r(45_000), monthly, 12)!!
        assertTrue(effective in 1_720..1_726, "16% nominal compounds to about 17.2% a year, was $effective") // (1 + 0.16/12)^12 - 1
    }

    @Test fun `paying back less than was received gives a negative rate and nothing received gives none`() {
        assertTrue(EmiMath.effectiveAnnualRateBps(r(45_000), (1..6).map { it to 740_000L })!! < 0)
        assertNull(EmiMath.effectiveAnnualRateBps(0L, listOf(1 to 100L)))
    }

    @Test fun `GST is rounded half up to the minor unit`() {
        assertEquals(12_582L, EmiMath.share(69_900L, 1_800))
        assertEquals(1L, EmiMath.share(3L, 1_800)) // 0.54 -> 1
        assertEquals(0L, EmiMath.share(2L, 1_800)) // 0.36 -> 0
    }

    private val costing = EmiCosting(AffordRules())
    private val today = LocalDate.of(2026, 12, 3)

    @Test fun `AF-E87 a no-cost card EMI with a stated fee has a real cost and an effective rate of 9_72 percent`() {
        val offer = EmiOffer("o", 6, monthlyMinor = 750_000, type = OfferType.NO_COST, paidBy = PaidBy.CREDIT_CARD, feeMinor = 69_900)
        val cost = costing.cost(offer, r(45_000), today)
        // Fee 699 + GST 125.82 at once; GST 382.17 on the 2,123.18 of interest hidden inside the no-cost EMI (estimated at 16%).
        assertEquals(82_482L, cost.feeUpfront)
        assertEquals(38_217L, cost.gstGuard - 12_582L)
        assertEquals(120_699L, cost.extraGuard)
        assertEquals(972, cost.effectiveRateBps)
        assertTrue(cost.assumptions.any { it.code == AssumptionCode.ASSUMED_CARD_RATE })
        // Six instalments carry the GST on interest and add up to price + that GST; the fee is paid today.
        assertEquals(r(45_000) + 38_217L, cost.instalments.sumOf { it.amount })
        assertEquals(82_482L, cost.payments(today).first().amount)
    }

    @Test fun `Q0 b the default fee and GST are in the shown total but never in the guard total`() {
        val offer = EmiOffer("o", 6, monthlyMinor = 782_500, firstEmiOn = LocalDate.of(2027, 1, 3))
        val cost = costing.cost(offer, r(45_000), today)
        assertEquals(195_000L, cost.extraGuard)
        assertEquals(r(45_000) + 195_000L, cost.totalGuard)
        // Shown: 1,950 interest + 699 default fee + GST 18% on both (476.82) = 3,125.82.
        assertEquals(195_000L + 69_900L + EmiMath.share(195_000L + 69_900L, 1_800), cost.extraShown)
        assertTrue(cost.assumptions.any { it.code == AssumptionCode.DEFAULT_FEE })
    }

    @Test fun `AF-E86 a monthly amount and a rate that disagree use the higher total and say so`() {
        val offer = EmiOffer("o", 6, monthlyMinor = 782_500, rateBps = 3_000)
        val cost = costing.cost(offer, r(45_000), today)
        assertTrue(cost.rateMonthlyMismatch)
        assertEquals(EmiMath.instalment(r(45_000), 3_000, 6), cost.monthly)
        val agree = costing.cost(EmiOffer("o", 6, monthlyMinor = 785_386, rateBps = 1_600), r(45_000), today)
        assertTrue(!agree.rateMonthlyMismatch)
    }

    @Test fun `a rate alone gives the standard instalment and a missing monthly amount with no rate is split evenly`() {
        assertEquals(785_386L, costing.cost(EmiOffer("o", 6, rateBps = 1_600), r(45_000), today).monthly)
        assertEquals(750_000L, costing.cost(EmiOffer("o", 6), r(45_000), today).monthly)
    }

    @Test fun `a down payment is paid today and the rest is financed`() {
        val cost = costing.cost(EmiOffer("o", 6, monthlyMinor = 500_000, downPaymentMinor = r(15_000)), r(45_000), today)
        assertEquals(r(30_000), cost.financed)
        assertEquals(r(15_000), cost.payments(today).first().amount)
        assertEquals(today, cost.payments(today).first().date)
    }
}
