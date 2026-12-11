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

/** LLD 24 §7: the value-of-information test, the three question paths (§7.8), the dialogue planner (N12, N22) and loans (AF-E88, E89). */
class AffordDialogueTest {
    private val rules = AffordRules()
    private val planner = DialoguePlanner(rules)
    private val voi = VoiTester(rules)
    private val christmas = LocalDate.of(2026, 12, 25)
    private val jan3 = LocalDate.of(2027, 1, 3)

    private fun offer(
        monthly: Long? = r(7_825),
        type: OfferType = OfferType.UNKNOWN,
        paidBy: PaidBy = PaidBy.UNKNOWN,
        fee: Long? = null,
        first: LocalDate? = jan3,
    ) = EmiOffer("o1", 6, monthlyMinor = monthly, type = type, paidBy = paidBy, feeMinor = fee, firstEmiOn = first)

    private fun laptop(
        vararg offers: EmiOffer,
        methods: Set<Method>? = null,
    ) = AffordRequest(amount = r(45_000), itemKind = ItemKind.LAPTOP, deadline = christmas, offers = offers.toList(), methodsAccepted = methods)

    private fun step(
        request: AffordRequest,
        facts: AffordFacts = laptopFacts(),
        session: DialogueSession = DialogueSession(),
    ): DialogueStep {
        val state = stateOf(facts, request)
        return planner.next(request, state, session)
    }

    private fun DialogueStep.ask(): AskSpec = assertIs<DialogueStep.Ask>(this).spec

    // ----- §7.3 value of information -----

    @Test fun `7_3 a fee that cannot change the verdict is not asked, the safe value is an assumption`() {
        val request = laptop(offer(type = OfferType.WITH_INTEREST, paidBy = PaidBy.CREDIT_CARD))
        val rich = stateOf(laptopFacts(balance = r(500_000)), request)
        val result = voi.test(request, rich, listOf(VoiCandidate(FactId.EMI_FEE, Voi.EMI_FEE))).single()
        val skipped = assertIs<VoiResult.Skipped>(result)
        assertEquals(AssumptionCode.VOI_SKIPPED, skipped.assumption.code)
        assertEquals("EMI_FEE", skipped.assumption.detail)
    }

    @Test fun `7_3 the same fee is asked for a user on the edge`() {
        // 7,720 x 6 on a card: 1,558 extra without a fee, 2,383 with the default fee and GST, against a 2,250 cap (5 percent of 45,000).
        val request = laptop(offer(monthly = r(7_720), type = OfferType.WITH_INTEREST, paidBy = PaidBy.CREDIT_CARD))
        val edge = stateOf(laptopFacts(), request)
        val result = voi.test(request, edge, listOf(VoiCandidate(FactId.EMI_FEE, Voi.EMI_FEE))).single()
        val ask = assertIs<VoiResult.Ask>(result)
        assertTrue(ask.impact > 0)
        assertFalse(ask.required)
    }

    @Test fun `7_3 required facts and facts that cannot be varied skip the test`() {
        val request = laptop(offer())
        val state = stateOf(laptopFacts(balance = r(500_000)), request)
        val out = voi.test(request, state, listOf(VoiCandidate(FactId.INCOME, null, required = true), VoiCandidate(FactId.CARD_DUE, null)))
        assertTrue((out[0] as VoiResult.Ask).required)
        assertFalse((out[1] as VoiResult.Ask).required)
    }

    @Test fun `7_3 the pessimistic end of every range is never kinder than the optimistic one`() {
        val request = laptop(offer(monthly = null, first = null))
        val state = stateOf(laptopFacts(), request)
        val e = AffordEngine()
        for (v in Voi.entries) {
            val (rb, sb) = voi.vary(request, state, v, optimistic = true)
            val (rw, sw) = voi.vary(request, state, v, optimistic = false)
            val best = e.evaluate(rb, sb).chosen?.lowestPoint?.headroom
            val worst = e.evaluate(rw, sw).chosen?.lowestPoint?.headroom
            if (best != null && worst != null) assertTrue(worst <= best, "$v: worst $worst best $best")
        }
    }

    @Test fun `AF-E92 once the user supplies a skipped fact the assumption goes and the real value is used`() {
        val request = laptop(offer(type = OfferType.WITH_INTEREST, paidBy = PaidBy.CREDIT_CARD))
        val rich = stateOf(laptopFacts(balance = r(500_000)), request)
        val before = planner.next(request, rich) as DialogueStep.Report
        assertTrue(before.assumptions.any { it.code == AssumptionCode.VOI_SKIPPED && it.detail == "EMI_FEE" })
        val supplied = request.copy(offers = listOf(offer(type = OfferType.WITH_INTEREST, paidBy = PaidBy.CREDIT_CARD, fee = r(999))))
        val after = planner.next(supplied, stateOf(laptopFacts(balance = r(500_000)), supplied)) as DialogueStep.Report
        assertTrue(after.assumptions.none { it.detail == "EMI_FEE" })
    }

    // ----- §7.8 three question paths -----

    @Test fun `7_8 path 1 - laptop 45k on a 6 month no-cost card EMI, nothing is asked`() {
        val request =
            laptop(
                EmiOffer("o1", 6, type = OfferType.NO_COST, paidBy = PaidBy.CREDIT_CARD),
                methods = setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.EMI_OFFER),
            )
        val s = step(request, laptopFacts(balance = r(120_000)))
        val report = assertIs<DialogueStep.Report>(s)
        // The fee (VOI: no change) and the first EMI date (VOI: no change) are assumed, not asked.
        assertTrue(report.assumptions.any { it.detail == "EMI_FEE" })
        assertTrue(report.assumptions.any { it.detail == "EMI_FIRST_DATE" })
    }

    @Test fun `7_8 path 2 - a bike on EMI asks the offer once, then the envelope is the answer`() {
        val bike =
            AffordRequest(amount = r(80_000), itemKind = ItemKind.TWO_WHEELER, methodsAccepted = setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.EMI_OFFER))
        val facts = laptopFacts()
        val first = step(bike, facts)
        // The state is confirmed first only if it can change the answer; here it cannot.
        val offerAsk = first.ask()
        assertEquals(AskId.A10, offerAsk.id)
        assertEquals(listOf(DialoguePlanner.YES_ENTER, DialoguePlanner.SEEN_NO_NUMBERS, DialoguePlanner.NO), offerAsk.candidates)
        val answered = DialogueSession().after(offerAsk).copy(offerAnswer = OfferAnswer.NO_OFFER)
        val last = step(bike, facts, answered)
        assertIs<DialogueStep.Report>(last)
        assertNotNull(AffordEngine().evaluate(bike, stateOf(facts, bike)).emiEnvelope)
    }

    @Test fun `7_8 path 2 - saying yes to the offer asks the form with months and the monthly amount`() {
        val bike = AffordRequest(amount = r(80_000), itemKind = ItemKind.TWO_WHEELER, methodsAccepted = setOf(Method.EMI_OFFER))
        val session = DialogueSession(asksUsed = 1, asked = setOf(AskId.A10), askedFacts = setOf(FactId.EMI_EXISTS), offerAnswer = OfferAnswer.HAS_OFFER)
        val form = step(bike, laptopFacts(), session).ask()
        assertEquals(AskId.A11, form.id)
        assertEquals(AskKind.FORM, form.kind)
        assertTrue(form.required)
    }

    @Test fun `7_8 path 3 - an education loan asks only when repayment starts`() {
        val loan = AffordRequest(
            amount = r(800_000),
            type = RequestType.EDUCATION,
            itemKind = ItemKind.EDUCATION,
            methodsAccepted = setOf(Method.EMI_OFFER),
            loan = LoanTerms(rateBps = 1_000, months = 120),
        )
        val form = step(loan).ask()
        assertEquals(AskId.A11, form.id)
        assertEquals(AskReason.LOAN_START, form.reason)
        assertEquals(listOf(FactId.LOAN_START), form.facts)
        // Answered: nothing more to ask about the loan.
        val answered = loan.copy(loan = loan.loan!!.copy(startsOn = LocalDate.of(2027, 8, 1)))
        assertIs<DialogueStep.Report>(step(answered))
    }

    // ----- N12 / N22 -----

    @Test fun `N12 required facts go on the facts card first, as one ask`() {
        val noIncome = laptopFacts().let { it.copy(income = IncomeFacts(null, 1, 0L), periods = it.periods.map { p -> p.copy(expectedIncome = null) }) }
        val card = step(AffordRequest(amount = r(500)), noIncome).ask()
        assertEquals(AskId.A2, card.id)
        assertEquals(AskKind.CONFIRM_FACTS, card.kind)
        assertTrue(card.required)
        assertTrue(FactId.INCOME in card.facts)
    }

    @Test fun `N12 a fact is never asked twice in a case`() {
        val noIncome = laptopFacts().let { it.copy(income = IncomeFacts(null, 1, 0L), periods = it.periods.map { p -> p.copy(expectedIncome = null) }) }
        val request = AffordRequest(amount = r(500))
        val first = step(request, noIncome).ask()
        val again = step(request, noIncome, DialogueSession().after(first))
        assertTrue(again !is DialogueStep.Ask || again.spec.id != AskId.A2)
    }

    @Test fun `AF-E69 SILENT mode never asks, it reports with the defaults`() {
        val noIncome = laptopFacts().let { it.copy(income = IncomeFacts(null, 1, 0L), periods = it.periods.map { p -> p.copy(expectedIncome = null) }) }
        val request = AffordRequest(amount = r(500), mode = Mode.SILENT)
        val s = assertIs<DialogueStep.Report>(step(request, noIncome))
        assertEquals(ReportWhy.SILENT, s.why)
        assertTrue(s.assumptions.any { it.code == AssumptionCode.NOT_ASKED })
        assertTrue(Grade.from(s.assumptions) >= Grade.B)
    }

    @Test fun `AF-E62 when the ask cap is reached the answer uses defaults and a lower grade`() {
        val noIncome = laptopFacts().let { it.copy(income = IncomeFacts(null, 1, 0L), periods = it.periods.map { p -> p.copy(expectedIncome = null) }) }
        val request = AffordRequest(amount = r(500))
        val used = DialogueSession(asksUsed = rules.maxAsks)
        val s = assertIs<DialogueStep.Report>(step(request, noIncome, used))
        assertEquals(ReportWhy.ASKS_EXHAUSTED, s.why)
        assertTrue(s.assumptions.any { it.code == AssumptionCode.NOT_ASKED && it.detail == "INCOME" })
        assertTrue(Grade.from(s.assumptions) >= Grade.B)
    }

    @Test fun `AF-E93 a fact that matters but cannot be asked any more is named in the answer`() {
        val request = AffordRequest(amount = r(30_000))
        val stale = laptopFacts().let { f -> f.copy(income = f.income.copy(salaryDayDrifted = true)) }
        val asked = step(request, stale).ask()
        assertEquals(AskId.A2, asked.id)
        val report = assertIs<DialogueStep.Report>(step(request, stale, DialogueSession(asksUsed = rules.maxAsks)))
        assertEquals(ReportWhy.ASKS_EXHAUSTED, report.why)
        assertTrue(report.assumptions.any { it.code == AssumptionCode.NOT_ASKED && it.detail == "SALARY_DAY" })
        assertEquals(Grade.B, Grade.from(report.assumptions))
    }

    @Test fun `N23 method ask - full payment is not safe, two ways work, the preference is unknown`() {
        val request = AffordRequest(amount = r(45_000), deadline = LocalDate.of(2027, 1, 20), itemKind = ItemKind.LAPTOP)
        val card = step(request).ask()
        assertEquals(AskId.A2, card.id) // the state first (the balance can change this answer)
        val ask = step(request, session = DialogueSession().after(card)).ask()
        assertEquals(AskId.A8, ask.id)
        assertEquals(AskKind.MULTI, ask.kind)
        assertEquals(listOf("wait", "emi", DialoguePlanner.ANY), ask.candidates) // waiting works, so does an EMI; no partial for a purchase
    }

    @Test fun `N23 full payment that is safe needs no method ask`() {
        val request = AffordRequest(amount = r(45_000), deadline = LocalDate.of(2027, 1, 20), itemKind = ItemKind.LAPTOP)
        assertIs<DialogueStep.Report>(step(request, laptopFacts(balance = r(120_000))))
    }

    @Test fun `AF22 a stated payment preference skips the method ask`() {
        val request =
            AffordRequest(amount = r(30_000), deadline = christmas, itemKind = ItemKind.LAPTOP, methodsAccepted = setOf(Method.FULL_NOW, Method.WAIT_FULL))
        val s = step(request)
        assertTrue(s !is DialogueStep.Ask || s.spec.id != AskId.A8)
    }

    @Test fun `N24 partial ask - a trip that only works in two parts asks whether the seller allows it, then by when`() {
        val trip =
            AffordRequest(
                amount = r(30_000),
                type = RequestType.TRAVEL,
                itemKind = ItemKind.TRAVEL,
                deadline = LocalDate.of(2027, 1, 20),
                methodsAccepted = setOf(Method.PARTIAL),
            )
        val card = step(trip).ask()
        val first = step(trip, session = DialogueSession().after(card)).ask()
        assertEquals(AskId.A9, first.id)
        assertEquals(AskReason.PARTIAL_ALLOWED, first.reason)
        val yes = trip.copy(partialAllowed = Tri.YES)
        val second = step(yes, session = DialogueSession().after(card).after(first)).ask()
        assertEquals(AskReason.PARTIAL_DATE, second.reason)
        assertEquals(listOf(FactId.PARTIAL_BY), second.facts)
    }

    @Test fun `N24 the partial ask is for request types that can be paid in parts`() {
        val laptop =
            AffordRequest(amount = r(45_000), itemKind = ItemKind.LAPTOP, deadline = LocalDate.of(2027, 1, 20), methodsAccepted = setOf(Method.PARTIAL))
        val s = step(laptop)
        assertTrue(s !is DialogueStep.Ask || s.spec.id != AskId.A9)
    }

    @Test fun `N26 nothing fits - needed now, then cuts, then the picker, then the report`() {
        val facts = factsWithWants()
        val big = AffordRequest(amount = r(18_500), deadline = christmas, methodsAccepted = setOf(Method.FULL_NOW))
        val a13 = step(big, facts).ask()
        assertEquals(AskId.A13, a13.id)
        var session = DialogueSession().after(a13).copy(neededNow = Tri.YES)
        val a14 = step(big, facts, session).ask()
        assertEquals(AskId.A14, a14.id)
        session = session.after(a14).copy(cutsOpen = Tri.YES)
        val picker = assertIs<DialogueStep.CutPicker>(step(big, facts, session))
        assertTrue(picker.suggestion.closes)
        val applied = session.copy(cuts = picker.suggestion.changes)
        val done = assertIs<DialogueStep.Report>(step(big, facts, applied))
        assertEquals(ReportWhy.CUTS_APPLIED, done.why)
    }

    @Test fun `N26 it can wait - the wishlist with the earliest safe date`() {
        val facts = factsWithWants()
        val big = AffordRequest(amount = r(18_500), deadline = christmas, methodsAccepted = setOf(Method.FULL_NOW))
        val session = DialogueSession(asksUsed = 1, asked = setOf(AskId.A13), neededNow = Tri.NO)
        val wish = assertIs<DialogueStep.Wishlist>(step(big, facts, session))
        assertNotNull(wish.on)
    }

    @Test fun `N26 declining cuts ends the dialogue`() {
        val facts = factsWithWants()
        val big = AffordRequest(amount = r(18_500), deadline = christmas, methodsAccepted = setOf(Method.FULL_NOW))
        val session = DialogueSession(asksUsed = 2, asked = setOf(AskId.A13, AskId.A14), neededNow = Tri.YES, cutsOpen = Tri.NO)
        assertEquals(ReportWhy.CUTS_DECLINED, assertIs<DialogueStep.Report>(step(big, facts, session)).why)
    }

    @Test fun `AF-E86 a monthly amount that does not fit the price is asked about before the engine uses it`() {
        val request = laptop(offer(monthly = r(78_250)), methods = setOf(Method.EMI_OFFER))
        val ask = step(request).ask()
        assertEquals(AskReason.OFFER_INCONSISTENT, ask.reason)
        assertTrue(ask.inconsistencies.any { it is Inconsistency.OutOfRange && it.likelyFix == r(7_825) })
    }

    @Test fun `AF-C4 the same input gives the same step`() {
        val request = laptop(offer(), methods = setOf(Method.EMI_OFFER))
        assertEquals(step(request), step(request))
    }

    // ----- loans -----

    @Test fun `AF-E88 a study break adds simple interest and starts the EMIs later`() {
        val today = LocalDate.of(2026, 12, 3)
        val noBreak = LoanTerms(rateBps = 1_000, months = 120)
        val broke = noBreak.copy(startsOn = LocalDate.of(2027, 12, 3)) // 11 months after the default first instalment
        assertEquals(0L, noBreak.breakInterest(r(800_000), today))
        assertEquals(EmiMath.share(r(800_000), 1_000) * 11 / 12, broke.breakInterest(r(800_000), today))
        val a = noBreak.toOffer(r(800_000), today)
        val b = broke.toOffer(r(800_000), today)
        assertTrue(b.monthlyMinor!! > a.monthlyMinor!!)
        assertEquals(LocalDate.of(2027, 12, 3), b.firstEmiOn)
        assertEquals(LocalDate.of(2027, 1, 3), a.firstEmiOn)
        assertEquals(PaidBy.FINANCE_COMPANY, a.paidBy)
    }

    @Test fun `AF-E88 the engine evaluates the loan and the EMIs begin after the break`() {
        val loan = LoanTerms(rateBps = 900, months = 60, startsOn = LocalDate.of(2027, 6, 1))
        val request = AffordRequest(amount = r(100_000), itemKind = ItemKind.CAR, methodsAccepted = setOf(Method.EMI_OFFER), loan = loan)
        val d = AffordEngine().evaluate(request, stateOf(laptopFacts(), request))
        val emi = d.options.first { it.offerId == LoanTerms.ID }
        assertEquals(LocalDate.of(2027, 6, 1), emi.payments.first().date)
        assertEquals(60, emi.payments.size)
    }

    @Test fun `AF-E89 a floating rate is stressed with one percent more`() {
        val today = LocalDate.of(2026, 12, 3)
        val loan = LoanTerms(rateBps = 900, months = 60, floating = true)
        val fixed = loan.toOffer(r(300_000), today).monthlyMinor!!
        val stressed = loan.toOffer(r(300_000), today, rules.loanFloatingStressBps).monthlyMinor!!
        assertTrue(stressed > fixed)
        // Somewhere between a loan that clears the cushion easily and one that does not, the +1% is what tips it.
        val e = AffordEngine()
        fun option(amount: Long): PlanOption? {
            val req = AffordRequest(amount = amount, itemKind = ItemKind.CAR, methodsAccepted = setOf(Method.EMI_OFFER), loan = loan)
            return e.evaluate(req, stateOf(laptopFacts(), req)).options.firstOrNull { it.offerId == LoanTerms.ID }
        }
        // The biggest loan (to the rupee) that is safe at today's rate; just under it the +1% is what takes the plan under the cushion.
        var lo = 1L
        var hi = 5_000_000L
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (option(r(mid))?.safe == true) lo = mid else hi = mid - 1
        }
        // The +1% is judged on its own: take the plan without its other stress result and ask only the rate question.
        fun rateStress(amount: Long): PlanOption? {
            val req = AffordRequest(amount = amount, itemKind = ItemKind.CAR, methodsAccepted = setOf(Method.EMI_OFFER), loan = loan)
            val withLoan = req.copy(offers = listOf(loan.toOffer(amount, DEC3)))
            val state = stateOf(laptopFacts(), withLoan)
            val projection = CashProjector(rules).project(state)
            val ev = Evaluation(withLoan, state, rules, projection, HeadroomSolver(projection, rules))
            val plain = e.evaluate(req, state).options.first { it.offerId == LoanTerms.ID }.copy(stress = null)
            return plain.takeIf { it.safe }?.let { e.floatingStress(ev, it) }
        }
        val tight = (0L..400L).mapNotNull { rateStress(r(lo - it)) }.firstOrNull { it.stress?.scenario == StressScenario.RATE_UP }
        assertNotNull(tight, "no loan size where only the +1% breaks the plan")
        assertFalse(tight.stress!!.passed)
        assertTrue(tight.tight)
        assertNull(
            AffordEngine().evaluate(
                AffordRequest(amount = r(300_000), loan = loan.copy(floating = false), methodsAccepted = setOf(Method.EMI_OFFER)),
                stateOf(laptopFacts()),
            ).options.firstOrNull {
                it.offerId ==
                    LoanTerms.ID
            }?.stress?.takeIf { it.scenario == StressScenario.RATE_UP },
        )
    }

    @Test fun `AF-E88 a loan is not held to the extra-cost cap of a store EMI`() {
        val loan = LoanTerms(rateBps = 900, months = 60)
        val request = AffordRequest(amount = r(100_000), itemKind = ItemKind.CAR, bucket = Bucket.WANTS, methodsAccepted = setOf(Method.EMI_OFFER), loan = loan)
        val emi = AffordEngine().evaluate(request, stateOf(laptopFacts(), request)).options.first { it.offerId == LoanTerms.ID }
        assertTrue(emi.failReasons.none { it is FailReason.EmiTooCostly })
    }
}
