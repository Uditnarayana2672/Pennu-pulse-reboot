package app.pennypulse.domain.affordability

import app.pennypulse.domain.model.Bucket
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** LLD 24 part B: options, guardrails G1-G7, the stress test, the ranker and the decision (§11.3, §11.5, §12). */
class AffordDecisionTest {
    private val engine = AffordEngine()
    private val christmas = LocalDate.of(2026, 12, 25)
    private val jan1 = LocalDate.of(2027, 1, 1)

    private fun state(balance: Long = r(38_000)) = stateOf(laptopFacts(balance = balance))

    private val laptopOffer = EmiOffer("o1", 6, monthlyMinor = r(7_825), firstEmiOn = LocalDate.of(2027, 1, 3))

    private fun laptop(
        offers: List<EmiOffer> = listOf(laptopOffer),
        methods: Set<Method>? = null,
        deadline: LocalDate? = christmas,
        amount: Long = r(45_000),
    ) = AffordRequest(amount = amount, itemKind = ItemKind.LAPTOP, deadline = deadline, offers = offers, methodsAccepted = methods)

    private fun Decision.option(
        method: Method,
        offerId: String? = null,
    ) = options.first { it.method == method && (offerId == null || it.offerId == offerId) }

    // ----- LLD 24 §12 -----

    @Test fun `s12 example 1 the laptop is affordable on the 6 month EMI, not in one payment before Christmas`() {
        val d = engine.evaluate(laptop(), state())
        assertEquals(Status.AFFORDABLE_WITH_PLAN, d.status)
        assertEquals(Method.EMI_OFFER, d.chosen?.method)
        assertEquals(r(4_800), d.amountSafeToPay)
        assertEquals(jan1, d.earliestFullDate)
        assertEquals(Grade.B, d.confidence) // rent has no fixed date
        assertTrue(d.assumptions.any { it.code == AssumptionCode.UNDATED_COMMITMENT })

        val full = d.option(Method.FULL_NOW)
        assertFalse(full.safe)
        assertIs<FailReason.DropsBelowCushion>(full.failReasons.first())
        val wait = d.option(Method.WAIT_FULL)
        assertEquals(jan1, wait.firstPaymentDate)
        assertFalse(wait.meetsDeadline)
        assertTrue(FailReason.MissesDeadline in wait.failReasons)
        assertTrue(FailReason.PartialNotAllowed in d.option(Method.PARTIAL).failReasons)
        assertEquals(2, d.option(Method.PARTIAL).payments.size)

        val emi = d.chosen!!
        assertTrue(emi.safe && emi.eligible)
        assertEquals(r(46_950), emi.totalPaid) // 6 x 7,825
        assertEquals(1_574, emi.effectiveRateBps)
        assertEquals(LocalDate.of(2026, 12, 31), emi.lowestPoint.date) // the lowest point is before the first EMI
        assertEquals(r(4_800), emi.lowestPoint.headroom)
        assertEquals(6, emi.payments.size)
    }

    @Test fun `s12 example 1 the plan is tight - a salary 3 days late takes the first EMI about 5,155 under the cushion`() {
        val emi = engine.evaluate(laptop(), state()).chosen!!
        val stress = assertNotNull(emi.stress)
        assertFalse(stress.passed)
        assertTrue(emi.tight)
        assertEquals(StressScenario.SALARY_LATE, stress.scenario)
        assertEquals(LocalDate.of(2027, 1, 3), stress.worstDate)
        assertTrue(stress.shortfall in 515_000L..516_000L, "was ${stress.shortfall}") // 5,154.04
    }

    @Test fun `s12 example 2 AF25 has the money but wants the EMI`() {
        val d = engine.evaluate(laptop(methods = setOf(Method.EMI_OFFER)), state(balance = r(120_000)))
        assertEquals(Status.AFFORDABLE_WITH_PLAN, d.status)
        assertEquals(Method.EMI_OFFER, d.chosen?.method)
        assertEquals(r(45_000), d.amountSafeToPay)
        assertEquals(LocalDate.of(2026, 12, 3), d.earliestFullDate)
        assertEquals(Grade.B, d.confidence)
        assertEquals(DecisionNote.FullPaymentAlsoSafe(195_000L), d.notes.filterIsInstance<DecisionNote.FullPaymentAlsoSafe>().single())
        // Full payment is safe and cheaper, but not accepted: it stays in the report as the comparison.
        val full = d.option(Method.FULL_NOW)
        assertTrue(full.safe)
        assertTrue(FailReason.MethodNotAccepted in full.failReasons)
        // G7 is only a note, because the user does not accept paying in full.
        assertTrue(d.chosen!!.warnings.any { it is Warning.WaitingWouldSave })
        assertTrue(d.chosen!!.failReasons.none { it is FailReason.WaitingIsCheaper })
    }

    // ----- G1 .. G7 boundaries -----

    private fun emiReasons(
        request: AffordRequest,
        state: FinancialState,
    ): List<FailReason> = engine.evaluate(request, state).option(Method.EMI_OFFER).failReasons

    private fun rich() = state(balance = r(5_000_000)).copy(monthlyTakeHome = r(100_000), monthlyDebt = 0L)

    @Test fun `G1 a payment of exactly the safe amount is safe and one minor unit more is not`() {
        val s = state()
        val m0 = HeadroomSolver(projectionOf(s)).m()[0]
        assertTrue(engine.evaluate(AffordRequest(amount = m0), s).option(Method.FULL_NOW).safe)
        assertFalse(engine.evaluate(AffordRequest(amount = m0 + 1), s).option(Method.FULL_NOW).safe)
    }

    @Test fun `G2 debt load for wants is at most 30 percent of take-home`() {
        val price = r(180_000)

        fun reasons(emi: Long) = emiReasons(AffordRequest(amount = price, offers = listOf(EmiOffer("o", 6, monthlyMinor = emi))), rich())
        // take-home 1,00,000: an instalment of 30,000 is exactly 30%.
        assertTrue(reasons(r(30_000)).none { it is FailReason.DebtLoadHigh })
        assertTrue(reasons(r(30_000) + 1).any { it is FailReason.DebtLoadHigh })
        assertTrue(reasons(r(29_999)).none { it is FailReason.DebtLoadHigh })
    }

    @Test fun `G2 existing EMIs count and needs and emergencies get 40 and 50 percent`() {
        val price = r(180_000)

        fun reasons(
            emi: Long,
            bucket: Bucket = Bucket.WANTS,
            type: RequestType = RequestType.PURCHASE,
            existing: Long = 0,
        ) = emiReasons(
            AffordRequest(amount = price, bucket = bucket, type = type, offers = listOf(EmiOffer("o", 6, monthlyMinor = emi))),
            rich().copy(monthlyDebt = existing),
        )
        assertTrue(reasons(r(20_000), existing = r(10_001)).any { it is FailReason.DebtLoadHigh })
        assertTrue(reasons(r(20_000), existing = r(10_000)).none { it is FailReason.DebtLoadHigh })
        assertTrue(reasons(r(40_000), Bucket.NEEDS).none { it is FailReason.DebtLoadHigh })
        assertTrue(reasons(r(40_000) + 1, Bucket.NEEDS).any { it is FailReason.DebtLoadHigh })
        assertTrue(reasons(r(50_000), type = RequestType.EMERGENCY).none { it is FailReason.DebtLoadHigh })
        assertTrue(reasons(r(50_000) + 1, type = RequestType.EMERGENCY).any { it is FailReason.DebtLoadHigh })
    }

    @Test fun `G3 real extra cost for wants is at most 5 percent of the price and the ceiling is reported`() {
        fun reasons(monthly: Long) = emiReasons(AffordRequest(amount = r(45_000), offers = listOf(EmiOffer("o", 6, monthlyMinor = monthly))), rich())
        // 5% of 45,000 = 2,250 extra: 6 x 7,875 = 47,250 is exactly it.
        assertTrue(reasons(r(7_875)).none { it is FailReason.EmiTooCostly })
        val over = reasons(r(7_875) + 1).filterIsInstance<FailReason.EmiTooCostly>().single()
        assertEquals(r(2_250), over.ceilingMinor)
        assertEquals(r(2_250) + 6, over.extra)
        // Needs: 12% = 5,400 extra.
        fun needs(
            monthly: Long,
        ) = emiReasons(AffordRequest(amount = r(45_000), bucket = Bucket.NEEDS, offers = listOf(EmiOffer("o", 6, monthlyMinor = monthly))), rich())
        assertTrue(needs(r(8_400)).none { it is FailReason.EmiTooCostly })
        assertTrue(needs(r(8_400) + 1).any { it is FailReason.EmiTooCostly })
        // Emergency: shown, no cap.
        val emergency =
            emiReasons(AffordRequest(amount = r(45_000), type = RequestType.EMERGENCY, offers = listOf(EmiOffer("o", 6, monthlyMinor = r(9_500)))), rich())
        assertTrue(emergency.none { it is FailReason.EmiTooCostly })
    }

    @Test fun `G3 uses stated facts only so an unstated fee never fails an offer, but a stated fee and card GST do`() {
        val base = EmiOffer("o", 6, monthlyMinor = 750_000, type = OfferType.NO_COST)

        fun reasons(offer: EmiOffer) = emiReasons(AffordRequest(amount = r(45_000), offers = listOf(offer)), rich())
        assertTrue(reasons(base).none { it is FailReason.EmiTooCostly }) // Q0 b: no stated fee, payer unknown
        assertTrue(reasons(base.copy(paidBy = PaidBy.CREDIT_CARD)).none { it is FailReason.EmiTooCostly }) // GST 382 = 0.8%
        // 2,000 + GST + GST on interest is over 5%
        assertTrue(reasons(base.copy(paidBy = PaidBy.CREDIT_CARD, feeMinor = r(2_000))).any { it is FailReason.EmiTooCostly })
    }

    @Test fun `G4 the effective yearly rate is rejected above 24 percent and warned above 18 percent`() {
        fun option(nominalBps: Int) =
            engine.evaluate(
                AffordRequest(
                    amount = r(45_000),
                    bucket = Bucket.NEEDS,
                    offers = listOf(EmiOffer("o", 6, monthlyMinor = EmiMath.instalment(r(45_000), nominalBps, 6))),
                ),
                rich(),
            )
                .option(Method.EMI_OFFER)
        // 21.5% nominal is 23.8% effective; 22% is 24.3%.
        assertTrue(option(2_150).failReasons.none { it is FailReason.RateTooHigh })
        assertTrue(option(2_200).failReasons.any { it is FailReason.RateTooHigh })
        // 16.5% nominal is 17.8% effective (no warning); 17% is 18.4%.
        assertTrue(option(1_650).warnings.none { it is Warning.RateHigh })
        assertTrue(option(1_700).warnings.any { it is Warning.RateHigh })
        // Emergency: warn only.
        val emergency = engine.evaluate(
            AffordRequest(
                amount = r(45_000),
                type = RequestType.EMERGENCY,
                offers = listOf(EmiOffer("o", 6, monthlyMinor = EmiMath.instalment(r(45_000), 3_000, 6))),
            ),
            rich(),
        ).option(Method.EMI_OFFER)
        assertTrue(emergency.failReasons.none { it is FailReason.RateTooHigh })
        assertTrue(emergency.warnings.any { it is Warning.RateHigh })
    }

    @Test fun `G5 tenure may not exceed the item's useful life`() {
        fun reasons(
            months: Int,
            kind: ItemKind = ItemKind.LAPTOP,
            type: RequestType = RequestType.PURCHASE,
        ) = emiReasons(
            AffordRequest(amount = r(45_000), itemKind = kind, type = type, offers = listOf(EmiOffer("o", months, monthlyMinor = r(45_000) / months))),
            rich(),
        )
        assertTrue(reasons(18).none { it is FailReason.TenureTooLong })
        assertEquals(FailReason.TenureTooLong(19, 18), reasons(19).filterIsInstance<FailReason.TenureTooLong>().single())
        assertTrue(reasons(12, ItemKind.PHONE).none { it is FailReason.TenureTooLong })
        assertTrue(reasons(13, ItemKind.PHONE).any { it is FailReason.TenureTooLong })
        assertTrue(reasons(60, ItemKind.CAR).none { it is FailReason.TenureTooLong })
        assertTrue(reasons(13, ItemKind.UNKNOWN).any { it is FailReason.TenureTooLong }) // unknown: 12
        assertTrue(reasons(60, ItemKind.EDUCATION).none { it is FailReason.TenureTooLong }) // the loan's own schedule
        assertTrue(reasons(60, ItemKind.PHONE, RequestType.EMERGENCY).none { it is FailReason.TenureTooLong })
    }

    @Test fun `G6 a no-cost offer with a real extra cost is flagged`() {
        val d = engine.evaluate(AffordRequest(amount = r(45_000), offers = listOf(EmiOffer("o", 6, monthlyMinor = 750_000, type = OfferType.NO_COST))), rich())
        val warning = d.option(Method.EMI_OFFER).warnings.filterIsInstance<Warning.NotTrulyNoCost>().single()
        assertTrue(warning.extra > 0L) // the default fee and GST, shown not charged
        assertEquals(d.option(Method.EMI_OFFER).totalShown - r(45_000), warning.extra)
    }

    @Test fun `G7 waiting is cheaper rejects the EMI only if the user also accepts paying in full`() {
        val s = state(balance = r(120_000))
        val dearEmi = AffordRequest(amount = r(45_000), offers = listOf(EmiOffer("o", 6, monthlyMinor = r(7_600))))
        // Unknown or accepting full: rejected, with how much paying in full saves.
        val rejected = engine.evaluate(dearEmi, s).option(Method.EMI_OFFER).failReasons.filterIsInstance<FailReason.WaitingIsCheaper>().single()
        assertEquals(r(600), rejected.saves) // 45,600 - 45,000
        // EMI only: a note.
        val only = engine.evaluate(dearEmi.copy(methodsAccepted = setOf(Method.EMI_OFFER)), s).option(Method.EMI_OFFER)
        assertTrue(only.failReasons.none { it is FailReason.WaitingIsCheaper })
        assertTrue(only.warnings.any { it is Warning.WaitingWouldSave })
        // Equal totals (a true no-cost offer): not cheaper, nothing rejected.
        val noCost = engine.evaluate(AffordRequest(amount = r(45_000), offers = listOf(EmiOffer("o", 6, monthlyMinor = 750_000))), s).option(Method.EMI_OFFER)
        assertTrue(noCost.failReasons.none { it is FailReason.WaitingIsCheaper })
        // One minor unit dearer: cheaper to pay in full.
        val dearer = engine.evaluate(AffordRequest(amount = r(45_000), offers = listOf(EmiOffer("o", 6, monthlyMinor = 750_001))), s).option(Method.EMI_OFFER)
        assertTrue(dearer.failReasons.any { it is FailReason.WaitingIsCheaper })
        // Emergency: a note only.
        val emergency = engine.evaluate(dearEmi.copy(type = RequestType.EMERGENCY), s).option(Method.EMI_OFFER)
        assertTrue(emergency.failReasons.none { it is FailReason.WaitingIsCheaper })
    }

    // ----- AF-E40 .. AF-E50 -----

    @Test fun `AF-E40 full payment is safe but the user said on EMI - both are computed and the full date is today`() {
        val d = engine.evaluate(laptop(methods = setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.EMI_OFFER)), state(balance = r(120_000)))
        assertTrue(d.option(Method.FULL_NOW).safe)
        assertTrue(d.option(Method.EMI_OFFER).safe)
        assertEquals(LocalDate.of(2026, 12, 3), d.earliestFullDate)
        assertEquals(r(45_000), d.amountSafeToPay)
    }

    @Test fun `AF-E41 a no-cost EMI with a processing fee and GST has a total above the price and the cost rule uses the real total`() {
        val offer = EmiOffer("o", 6, monthlyMinor = 750_000, type = OfferType.NO_COST, paidBy = PaidBy.CREDIT_CARD, feeMinor = 69_900)
        val o = engine.evaluate(AffordRequest(amount = r(45_000), offers = listOf(offer)), rich()).option(Method.EMI_OFFER)
        assertEquals(r(45_000) + 120_699L, o.totalPaid)
        assertTrue(o.warnings.any { it is Warning.NotTrulyNoCost })
    }

    @Test fun `AF-E42 a first EMI 40 days out is scheduled on its exact date`() {
        val on = LocalDate.of(2027, 1, 12)
        val o = engine.evaluate(laptop(offers = listOf(laptopOffer.copy(firstEmiOn = on))), state()).option(Method.EMI_OFFER)
        assertEquals(on, o.payments.first().date)
        assertEquals(on.plusMonths(5), o.payments.last().date)
    }

    @Test fun `AF-E43 a down payment is paid today and is part of the schedule test`() {
        val down = r(20_000)
        val o = engine.evaluate(laptop(offers = listOf(laptopOffer.copy(monthlyMinor = r(4_200), downPaymentMinor = down))), state()).option(Method.EMI_OFFER)
        assertEquals(down, o.payments.first().amount)
        assertEquals(LocalDate.of(2026, 12, 3), o.payments.first().date)
        assertFalse(o.safe) // 20,000 today is more than the 4,800 free until salary
        assertTrue(o.failReasons.any { it is FailReason.DropsBelowCushion })
    }

    @Test fun `AF-E44 an offer cheaper than waiting through cashback can rank above waiting`() {
        val cashback = laptopOffer.copy(monthlyMinor = 750_000, cashbackMinor = r(2_000), type = OfferType.NO_COST)
        val d = engine.evaluate(laptop(offers = listOf(cashback), deadline = null), state())
        assertEquals(r(43_000), d.option(Method.EMI_OFFER).totalPaid)
        assertEquals(Method.EMI_OFFER, d.chosen?.method)
        assertTrue(d.option(Method.WAIT_FULL).safe)
    }

    @Test fun `AF-E45 partial with a seller who may not allow it is conditional and ranks after a sure plan`() {
        val trip = AffordRequest(amount = r(45_000), type = RequestType.TRAVEL, partialAllowed = Tri.UNKNOWN)
        val d = engine.evaluate(trip, state())
        val partial = d.option(Method.PARTIAL)
        assertTrue(partial.conditional)
        assertEquals(2, partial.payments.size) // AF-E46: never more than two payments
        assertEquals(Method.WAIT_FULL, d.chosen?.method)
        // The only accepted method: recommended despite being conditional.
        assertEquals(Method.PARTIAL, engine.evaluate(trip.copy(methodsAccepted = setOf(Method.PARTIAL)), state()).chosen?.method)
        assertFalse(engine.evaluate(trip.copy(partialAllowed = Tri.YES), state()).option(Method.PARTIAL).conditional)
        assertTrue(engine.evaluate(trip.copy(partialAllowed = Tri.NO), state()).option(Method.PARTIAL).failReasons.any { it is FailReason.PartialNotAllowed })
    }

    @Test fun `AF-E48 using the cushion is offered for needs only and ranks last`() {
        val wants = engine.evaluate(AffordRequest(amount = r(10_000)), state())
        assertTrue(wants.options.none { it.method == Method.USE_CUSHION })
        val needs = engine.evaluate(AffordRequest(amount = r(10_000), bucket = Bucket.NEEDS, deadline = LocalDate.of(2026, 12, 10)), state())
        val cushion = needs.option(Method.USE_CUSHION)
        assertTrue(cushion.safe && cushion.usesCushion)
        assertFalse(needs.option(Method.FULL_NOW).safe) // 4,800 free, 10,000 needed
        assertEquals(Method.USE_CUSHION, needs.chosen?.method) // the only safe plan by the deadline
        // With no deadline, a plan that keeps the cushion comes first and using it comes last.
        val open = engine.evaluate(AffordRequest(amount = r(10_000), bucket = Bucket.NEEDS), state())
        assertTrue(Ranker.rank(open.options).last().usesCushion)
        assertEquals(Method.WAIT_FULL, open.chosen?.method)
    }

    @Test fun `AF-E49 a deadline earlier than the earliest full date with no other way is not affordable and says when it is safe`() {
        val d = engine.evaluate(AffordRequest(amount = r(45_000), deadline = LocalDate.of(2026, 12, 20)), state())
        assertEquals(Status.NOT_AFFORDABLE, d.status)
        assertNull(d.chosen)
        assertEquals(jan1, d.missedDeadline?.firstPaymentDate)
        assertEquals(jan1, d.earliestFullDate)
        assertEquals(Method.NOT_RECOMMENDED, d.options.last().method)
    }

    @Test fun `AF-E50 card float needs a card with a due day and is never offered while the card carries a balance`() {
        val base = state(balance = r(120_000))
        assertTrue(engine.evaluate(laptop(offers = emptyList()), base).options.none { it.method == Method.CARD_FLOAT })
        val clean = engine.evaluate(laptop(offers = emptyList()), base.copy(cards = listOf(CardInfo("c", 20, 0L)))).option(Method.CARD_FLOAT)
        assertEquals(LocalDate.of(2026, 12, 20), clean.payments.single().date)
        assertTrue(clean.failReasons.isEmpty())
        val revolving = engine.evaluate(laptop(offers = emptyList()), base.copy(cards = listOf(CardInfo("c", 20, r(8_000))))).option(Method.CARD_FLOAT)
        assertTrue(FailReason.CardRevolving in revolving.failReasons)
        assertFalse(revolving.recommendable)
    }

    // ----- AF-E80 .. AF-E87 -----

    @Test fun `AF-E80 any EMI options and full payment is safe - full wins unless the EMI is cheaper`() {
        val methods = setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.EMI_OFFER)
        val noCost = EmiOffer("o", 6, monthlyMinor = 750_000, type = OfferType.NO_COST, paidBy = PaidBy.FINANCE_COMPANY)
        val d = engine.evaluate(AffordRequest(amount = r(45_000), methodsAccepted = methods, offers = listOf(noCost)), state(balance = r(120_000)))
        assertTrue(d.option(Method.EMI_OFFER).recommendable)
        assertEquals(Method.FULL_NOW, d.chosen?.method) // same total, but it starts earlier and is one payment
        assertEquals(Status.AFFORDABLE_NOW, d.status)
    }

    @Test fun `AF-E82 only on EMI and the offer is too costly - not recommended, full payment is the alternative, and the ceiling is given`() {
        val costly = EmiOffer("o", 6, monthlyMinor = r(8_500))
        val d = engine.evaluate(
            AffordRequest(amount = r(45_000), methodsAccepted = setOf(Method.EMI_OFFER), offers = listOf(costly)),
            state(balance = r(120_000)),
        )
        assertEquals(Status.NOT_AFFORDABLE, d.status)
        assertNull(d.chosen)
        assertEquals(Method.FULL_NOW, d.alternative?.method)
        assertEquals(r(45_000), d.amountSafeToPay)
        assertEquals(LocalDate.of(2026, 12, 3), d.earliestFullDate)
        val note = d.notes.filterIsInstance<DecisionNote.OfferRejected>().single()
        assertEquals("o", note.offerId)
        assertEquals(r(2_250), note.ceilingMinor)
    }

    @Test fun `AF-E83 only on EMI and no EMI is safe - not affordable for the EMI with the computed alternative`() {
        val tooSoon = EmiOffer("o", 3, monthlyMinor = r(15_000), firstEmiOn = LocalDate.of(2026, 12, 10))
        val d = engine.evaluate(AffordRequest(amount = r(45_000), methodsAccepted = setOf(Method.EMI_OFFER), offers = listOf(tooSoon)), state())
        assertEquals(Status.NOT_AFFORDABLE, d.status)
        assertTrue(d.option(Method.EMI_OFFER).failReasons.any { it is FailReason.DropsBelowCushion })
        assertEquals(Method.WAIT_FULL, d.alternative?.method)
        assertEquals(jan1, d.alternative?.firstPaymentDate)
    }

    @Test fun `AF-E84 no EMI excludes EMI and the envelope is not shown`() {
        val d = engine.evaluate(AffordRequest(amount = r(45_000), methodsAccepted = setOf(Method.FULL_NOW, Method.WAIT_FULL)), state())
        assertNull(d.emiEnvelope)
        assertEquals(Method.WAIT_FULL, d.chosen?.method)
    }

    @Test fun `N17 without an offer the EMI envelope is a guide and is never chosen`() {
        val d = engine.evaluate(AffordRequest(amount = r(45_000)), state())
        val env = assertNotNull(d.emiEnvelope)
        assertEquals(listOf(3, 6, 9, 12, 18, 24), env.rows.map { it.months })
        assertEquals(LocalDate.of(2027, 1, 3), env.firstEmiOn)
        assertTrue(env.rows.all { it.monthlyMax % r(100) == 0L })
        assertEquals(0L, env.rows.first().extraAtRates.getValue(0)) // 0%: no-cost
        assertTrue(env.rows.first().extraAtRates.getValue(1_800) > env.rows.first().extraAtRates.getValue(1_300))
        assertTrue(d.options.none { it.method == Method.EMI_ENVELOPE })
    }

    @Test fun `AF-E86 a mismatch between the monthly amount and the rate is carried as a warning`() {
        val o = engine.evaluate(laptop(offers = listOf(laptopOffer.copy(rateBps = 3_000))), state()).option(Method.EMI_OFFER)
        assertTrue(Warning.RateMonthlyMismatch in o.warnings)
    }

    // ----- other status paths, recurring, bundles, emergency, determinism -----

    @Test fun `N28 full payment that is safe and accepted is affordable now with the full date today`() {
        val d = engine.evaluate(AffordRequest(amount = r(10_000)), state(balance = r(120_000)))
        assertEquals(Status.AFFORDABLE_NOW, d.status)
        assertEquals(Method.FULL_NOW, d.chosen?.method)
        assertEquals(r(10_000), d.amountSafeToPay)
    }

    @Test fun `N28 waiting for the full date with no deadline is affordable later`() {
        val d = engine.evaluate(AffordRequest(amount = r(45_000)), state())
        assertEquals(Status.AFFORDABLE_LATER, d.status)
        assertEquals(jan1, d.chosen?.firstPaymentDate)
    }

    @Test fun `AF-E04 a deadline in the past is today`() {
        val d = engine.evaluate(AffordRequest(amount = r(45_000), deadline = LocalDate.of(2026, 11, 1)), state())
        assertEquals(Status.NOT_AFFORDABLE, d.status)
        assertTrue(d.options.first { it.method == Method.FULL_NOW }.meetsDeadline)
    }

    @Test fun `AF-E05 a price that rises after the sale is used for waiting`() {
        val d = engine.evaluate(AffordRequest(amount = r(45_000), priceLater = r(52_000)), state())
        assertEquals(r(52_000), d.option(Method.WAIT_FULL).totalPaid)
        // 48,600 is free from 1 Jan; the higher price needs 52,000, which is first free on 1 Feb.
        assertEquals(LocalDate.of(2027, 2, 1), d.option(Method.WAIT_FULL).firstPaymentDate)
    }

    @Test fun `AF-E09 a recurring request is started now or on the earliest date every instalment fits`() {
        val gym = AffordRequest(amount = r(1_500), type = RequestType.RECURRING, recurringEvery = Cadence.MONTHLY)
        val easy = engine.evaluate(gym, state())
        assertEquals(Method.FULL_NOW, easy.chosen?.method)
        assertEquals(Status.AFFORDABLE_NOW, easy.status)
        assertTrue(easy.options.all { it.method == Method.FULL_NOW || it.method == Method.WAIT_FULL })
        assertEquals(13, easy.option(Method.FULL_NOW).payments.size)
        val heavy = engine.evaluate(gym.copy(amount = r(40_000)), state())
        assertFalse(heavy.option(Method.FULL_NOW).safe)
    }

    @Test fun `AF-E08 a bundle is evaluated together and each item alone`() {
        val phone = AffordRequest(amount = r(10_000), itemWords = "phone")
        val trip = AffordRequest(amount = r(45_000), itemWords = "trip")
        val b = engine.evaluateBundle(listOf(phone, trip), state())
        assertEquals(2, b.each.size)
        assertEquals(r(55_000), b.combined.options.first { it.method == Method.FULL_NOW }.totalPaid)
        assertEquals(Status.AFFORDABLE_LATER, b.combined.status)
        assertEquals(Status.AFFORDABLE_LATER, b.each[1].status)
    }

    @Test fun `AF-E15 an emergency is evaluated with no cushion, never gets the not-recommended option, and has a plan`() {
        val request = AffordRequest(amount = r(15_000), type = RequestType.EMERGENCY, bucket = Bucket.NEEDS)
        val emergencyState = stateOf(laptopFacts(), request)
        assertEquals(CushionSource.EMERGENCY_ZERO, emergencyState.cushion.source)
        val d = engine.evaluate(request, emergencyState)
        assertEquals(Method.FULL_NOW, d.chosen?.method)
        assertTrue(d.chosen!!.safe) // 38,000 - 4,200 - 14,000 leaves 19,800, above a cushion of zero
        assertEquals(Status.AFFORDABLE_NOW, d.status)
        assertTrue(d.options.none { it.method == Method.NOT_RECOMMENDED })
        // Too big to ever fit in a year: still no not-recommended wording, and a least-harm plan is given.
        val big = engine.evaluate(request.copy(amount = r(100_000_000)), emergencyState)
        assertTrue(big.options.none { it.method == Method.NOT_RECOMMENDED })
        assertNotNull(big.chosen)
        assertEquals(Status.NOT_AFFORDABLE, big.status)
    }

    @Test fun `determinism the same input gives an identical decision`() {
        assertEquals(engine.evaluate(laptop(), state()), engine.evaluate(laptop(), state()))
    }

    @Test fun `properties plan payments add up to the amount, and the partial plan's second date is the earliest full date`() {
        val d = engine.evaluate(AffordRequest(amount = r(45_000), type = RequestType.TRAVEL, partialAllowed = Tri.YES), state())
        for (m in listOf(Method.FULL_NOW, Method.WAIT_FULL, Method.PARTIAL)) assertEquals(r(45_000), d.option(m).payments.sumOf { it.amount }, "$m")
        assertEquals(d.earliestFullDate, d.option(Method.PARTIAL).payments.last().date)
        assertEquals(d.amountSafeToPay, d.option(Method.PARTIAL).payments.first().amount)
        assertTrue(d.amountSafeToPay in 0..r(45_000))
    }

    @Test fun `AF-E22 already below the cushion gives a safe amount of zero and the date it recovers`() {
        val d = engine.evaluate(AffordRequest(amount = r(5_000)), state(balance = r(10_000)))
        assertEquals(0L, d.amountSafeToPay)
        assertNotNull(d.earliestFullDate)
        assertTrue(d.earliestFullDate!! > LocalDate.of(2026, 12, 3))
    }

    @Test fun `N19 a plan that fails safety names the day and the amount it goes under the cushion`() {
        val reason = engine.evaluate(laptop(), state()).option(Method.FULL_NOW).failReasons.filterIsInstance<FailReason.DropsBelowCushion>().first()
        assertEquals(LocalDate.of(2026, 12, 31), reason.date)
        assertEquals(r(45_000) - r(4_800), reason.by)
    }
}
