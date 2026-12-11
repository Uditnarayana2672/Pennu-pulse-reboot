package app.pennypulse.domain.affordability

import app.pennypulse.domain.model.Bucket
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** LLD 24 part C: the need list (N6), fact schemas (§7.2), consistency checks (§7.5) and request normalisation (N2, N4). */
class AffordNeedsTest {
    private val rules = AffordRules()
    private val checks = ConsistencyChecks(rules)
    private val laptop = AffordRequest(amount = r(45_000), itemKind = ItemKind.LAPTOP)
    private val small = AffordRequest(amount = r(500))

    private fun kinds(
        facts: AffordFacts,
        request: AffordRequest? = small,
    ) = stateOf(facts, request).needs.map { it.kind }

    // ----- N6 -----

    @Test fun `N6 a fresh user with a small request has no needs`() {
        assertEquals(emptyList(), kinds(laptopFacts()))
    }

    @Test fun `N6 a balance older than 7 days is confirmed, 7 days exactly is not`() {
        fun withAnchor(daysAgo: Long) = laptopFacts().let { f -> f.copy(accounts = f.accounts.map { it.copy(latestAnchorOn = DEC3.minusDays(daysAgo)) }) }
        assertFalse(NeedKind.CONFIRM_BALANCE in kinds(withAnchor(7)))
        assertTrue(NeedKind.CONFIRM_BALANCE in kinds(withAnchor(8)))
    }

    @Test fun `N6 a large request confirms the balance and the commitments row`() {
        val k = kinds(laptopFacts(), laptop)
        assertTrue(NeedKind.CONFIRM_BALANCE in k)
        assertTrue(NeedKind.CONFIRM_COMMITMENTS in k)
    }

    @Test fun `N6 a purchase above 10 percent of the income checks the commitments even when it is not large`() {
        val k = kinds(laptopFacts(balance = r(1_000_000)), AffordRequest(amount = r(9_000)))
        assertTrue(NeedKind.CONFIRM_COMMITMENTS in k)
        assertFalse(NeedKind.CONFIRM_COMMITMENTS in kinds(laptopFacts(balance = r(1_000_000)), AffordRequest(amount = r(8_500))))
    }

    @Test fun `N6 income unknown is required`() {
        val f = laptopFacts().let { it.copy(income = IncomeFacts(null, 1, 0L), periods = it.periods.map { p -> p.copy(expectedIncome = null) }) }
        val need = stateOf(f, small).needs.first { it.kind == NeedKind.ASK_INCOME }
        assertTrue(need.required)
    }

    @Test fun `N6 no debt, no flex 1 limit and no budget asks for the fixed costs (required)`() {
        val f = laptopFacts().copy(
            categories = listOf(CategoryFact("fun", "Fun", Bucket.WANTS, 5)),
            periods = laptopFacts().periods.map { it.copy(lines = emptyList()) },
            history = emptyList(),
        )
        assertTrue(stateOf(f, small).needs.first { it.kind == NeedKind.ASK_FIXED_COSTS }.required)
    }

    @Test fun `N6 a logged salary more than 10 percent off the profile confirms the amount`() {
        fun received(v: Long) = laptopFacts().let { it.copy(income = it.income.copy(receivedInCurrent = v)) }
        assertFalse(NeedKind.CONFIRM_SALARY_AMOUNT in kinds(received(r(76_500)))) // exactly 10% off
        assertTrue(NeedKind.CONFIRM_SALARY_AMOUNT in kinds(received(r(76_499))))
    }

    @Test fun `N6 a salary not confirmed for more than 60 days is confirmed, and a drifting salary day too`() {
        val old = laptopFacts().let { it.copy(income = it.income.copy(lastConfirmedSalaryOn = DEC3.minusDays(61))) }
        assertTrue(NeedKind.CONFIRM_SALARY_AMOUNT in kinds(old))
        val drift = laptopFacts().let { it.copy(income = it.income.copy(salaryDayDrifted = true)) }
        assertTrue(NeedKind.CONFIRM_SALARY_DAY in kinds(drift))
    }

    @Test fun `N6 more left the accounts than was logged asks about a new EMI or bill`() {
        val f = laptopFacts().copy(capture = listOf(CaptureSample(30, r(20_000), r(9_000))))
        assertTrue(NeedKind.ASK_UNTRACKED in kinds(f))
        assertFalse(NeedKind.ASK_UNTRACKED in kinds(laptopFacts().copy(capture = listOf(CaptureSample(30, r(20_000), r(8_500))))))
    }

    @Test fun `N6 a card without a due day is asked`() {
        val f = laptopFacts().let { it.copy(accounts = it.accounts + AccountFact("card", "Card", AccountKind.CARD, 0L, null, dueDay = null)) }
        assertTrue(NeedKind.ASK_CARD_DUE in kinds(f))
    }

    @Test fun `N6 the same payment near the same day in two periods is asked about, only for a large request`() {
        val repeat = laptopFacts().let { f ->
            f.copy(
                history =
                f.history + listOf(HistoryEntry("misc", LocalDate.of(2026, 11, 5), r(4_300)), HistoryEntry("misc", LocalDate.of(2026, 10, 6), r(4_250))),
            )
        }
        assertTrue(NeedKind.ASK_IS_EMI in kinds(repeat, laptop))
        assertFalse(NeedKind.ASK_IS_EMI in kinds(repeat, small))
    }

    @Test fun `N6 thin history raises no ask, it lowers the grade`() {
        val f = laptopFacts().copy(dataDepthDays = 5)
        assertTrue(stateOf(f, small).assumptions.any { it.code == AssumptionCode.THIN_HISTORY })
        assertEquals(emptyList(), kinds(f))
    }

    @Test fun `N12 the needs come in the order of their impact`() {
        val f = laptopFacts().copy(
            accounts = laptopFacts().accounts.map { it.copy(latestAnchorOn = DEC3.minusDays(20)) },
            income = laptopFacts().income.copy(salaryDayDrifted = true),
        )
        assertEquals(listOf(NeedKind.CONFIRM_BALANCE, NeedKind.CONFIRM_SALARY_DAY, NeedKind.CONFIRM_COMMITMENTS), kinds(f, laptop))
    }

    // ----- §7.2 -----

    @Test fun `7_2 every request has the common facts, an EMI request the offer facts, a loan the loan facts`() {
        val ids = { r: AffordRequest -> FactSchemas.forRequest(r).map { it.id } }
        assertTrue(FactId.AMOUNT in ids(laptop) && FactId.EMI_FEE !in ids(laptop))
        assertTrue(FactId.EMI_FEE in ids(laptop.copy(methodsAccepted = setOf(Method.EMI_OFFER))))
        assertTrue(FactId.LOAN_RATE in ids(laptop.copy(loan = LoanTerms(1_000, 60))))
        assertTrue(FactId.TRAVEL_REFUNDABLE in ids(laptop.copy(type = RequestType.TRAVEL)))
        assertTrue(FactSchemas.forRequest(laptop).first { it.id == FactId.AMOUNT }.required)
        assertTrue(FactSchemas.forRequest(laptop.copy(methodsAccepted = setOf(Method.EMI_OFFER))).first { it.id == FactId.EMI_MONTHS }.required)
        assertEquals(ids(laptop).distinct(), ids(laptop))
    }

    // ----- §7.5 consistency checks -----

    private val offer = EmiOffer("o", 6, monthlyMinor = r(7_825), firstEmiOn = LocalDate.of(2027, 1, 3))

    @Test fun `7_5 monthly times months below the price is flagged, at the price it is not`() {
        val below = checks.offer(offer.copy(monthlyMinor = r(7_499)), r(45_000), DEC3)
        assertTrue(below.any { it is Inconsistency.TotalBelowPrice })
        assertFalse(checks.offer(offer.copy(monthlyMinor = r(7_500)), r(45_000), DEC3).any { it is Inconsistency.TotalBelowPrice })
    }

    @Test fun `7_5 an implied rate above 60 percent or below minus 1 percent does not fit`() {
        val high = checks.offer(offer.copy(monthlyMinor = r(10_000)), r(45_000), DEC3)
        assertTrue(high.any { it is Inconsistency.ImpliedRateOutOfRange })
        assertTrue(checks.offer(offer.copy(monthlyMinor = r(7_400)), r(45_000), DEC3).any { it is Inconsistency.ImpliedRateOutOfRange })
        assertFalse(checks.offer(offer, r(45_000), DEC3).any { it is Inconsistency.ImpliedRateOutOfRange })
    }

    @Test fun `7_5 a monthly amount above the price offers the likely fix`() {
        val fix = checks.monthlyRange(r(78_250), r(45_000))
        assertIs<Inconsistency.OutOfRange>(fix)
        assertEquals(r(7_825), fix.likelyFix)
        assertNull(checks.monthlyRange(r(45_000), r(45_000)))
    }

    @Test fun `AF-E86 a monthly amount and a rate that do not match are flagged until the user says which is right`() {
        val both = offer.copy(rateBps = 1_000)
        assertTrue(checks.offer(both, r(45_000), DEC3).any { it is Inconsistency.RateMonthlyMismatch })
        val cost = EmiCosting(rules).cost(both, r(45_000), DEC3)
        assertTrue(cost.rateMonthlyMismatch)
        assertTrue(cost.monthly >= r(7_825)) // the higher total is used
    }

    @Test fun `AF-E87 a no-cost offer that adds up to more than the price is not truly no-cost`() {
        val noCost = offer.copy(type = OfferType.NO_COST, paidBy = PaidBy.CREDIT_CARD)
        val found = checks.offer(noCost, r(45_000), DEC3).filterIsInstance<Inconsistency.NotTrulyNoCost>()
        assertEquals(r(1_950), found.single().extra)
        assertTrue(checks.offer(noCost.copy(feeMinor = r(1_950)), r(45_000), DEC3).none { it is Inconsistency.NotTrulyNoCost })
    }

    @Test fun `7_5 a salary day that the month does not have is clamped and said so`() {
        assertEquals(Inconsistency.SalaryDayClamped(31, 30), checks.salaryDay(31, YearMonth.of(2026, 11)))
        assertEquals(Inconsistency.SalaryDayClamped(30, 28), checks.salaryDay(30, YearMonth.of(2027, 2)))
        assertNull(checks.salaryDay(30, YearMonth.of(2026, 12)))
    }

    @Test fun `7_5 a number outside the facts valid range is flagged`() {
        val months = FactSchemas.forRequest(laptop.copy(methodsAccepted = setOf(Method.EMI_OFFER))).first { it.id == FactId.EMI_MONTHS }
        assertNull(checks.range(months, 120))
        assertEquals(FactId.EMI_MONTHS, checks.range(months, 121)?.fact)
        assertEquals(FactId.EMI_MONTHS, checks.range(months, 0)?.fact)
    }

    // ----- N2 normalisation, N4 tier -----

    private val periodEnd = LocalDate.of(2026, 12, 31)

    private fun ready(draft: RequestDraft) = assertIs<Normalised.Ready>(RequestNormaliser.normalise(draft, DEC3, periodEnd))

    @Test fun `AF-E01 no amount asks for it`() {
        assertEquals(Normalised.NeedsAmount, RequestNormaliser.normalise(RequestDraft(), DEC3, periodEnd))
        assertEquals(AskId.A1, DialoguePlanner().amountAsk(false).id)
    }

    @Test fun `AF-E02 a range uses the upper bound and says so`() {
        val n = ready(RequestDraft(amounts = listOf(AmountMention(r(40_000), upToMinor = r(50_000)))))
        assertEquals(r(50_000), n.request.amount)
        assertTrue(n.assumptions.any { it.code == AssumptionCode.RANGE_UPPER_BOUND })
    }

    @Test fun `N2 an amount joined by plus is summed and an about-amount is noted`() {
        val n = ready(RequestDraft(amounts = listOf(AmountMention(r(45_000), approximate = true), AmountMention(r(2_000), addsToPrevious = true))))
        assertEquals(r(47_000), n.request.amount)
        assertTrue(n.assumptions.any { it.code == AssumptionCode.APPROXIMATE_AMOUNT })
    }

    @Test fun `AF-E03 a foreign currency amount asks for the rupee amount`() {
        val n = RequestNormaliser.normalise(RequestDraft(amounts = listOf(AmountMention(5_000)), foreignCurrency = true), DEC3, periodEnd)
        assertEquals(Normalised.NeedsRupeeAmount, n)
        assertEquals(AskReason.FOREIGN_CURRENCY, DialoguePlanner().amountAsk(true).reason)
    }

    @Test fun `AF-E04 a deadline in the past is today and says so, this month is the period end`() {
        val past = ready(RequestDraft(amounts = listOf(AmountMention(r(100))), deadline = DeadlineMention(DEC3.minusDays(2))))
        assertEquals(DEC3, past.request.deadline)
        assertTrue(past.assumptions.any { it.code == AssumptionCode.DEADLINE_IN_PAST })
        assertEquals(periodEnd, ready(RequestDraft(amounts = listOf(AmountMention(r(100))), deadline = DeadlineMention(thisMonth = true))).request.deadline)
        assertEquals(DEC3, ready(RequestDraft(amounts = listOf(AmountMention(r(100))), deadline = DeadlineMention(DEC3))).request.deadline)
    }

    @Test fun `AF-E05 the price after the sale is carried to the request`() {
        assertEquals(r(50_000), ready(RequestDraft(amounts = listOf(AmountMention(r(45_000))), priceLater = r(50_000))).request.priceLater)
    }

    @Test fun `AF22 the message's payment strength decides the accepted methods, a saved preference only fills a silence`() {
        val saved = setOf(Method.FULL_NOW)
        fun methods(
            s: PaymentStrength,
            type: RequestType = RequestType.PURCHASE,
            savedPref: Set<Method>? = saved,
        ) = ready(RequestDraft(amounts = listOf(AmountMention(r(100))), strength = s, type = type, savedMethods = savedPref)).request.methodsAccepted
        assertEquals(saved, methods(PaymentStrength.NONE))
        assertNull(methods(PaymentStrength.NONE, savedPref = null))
        assertEquals(setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.EMI_OFFER), methods(PaymentStrength.EMI_CONSIDERING))
        assertEquals(setOf(Method.EMI_OFFER), methods(PaymentStrength.EMI_ONLY)) // AF-E85: the message beats the saved preference
        assertEquals(setOf(Method.FULL_NOW, Method.WAIT_FULL), methods(PaymentStrength.EMI_EXCLUDED))
        assertEquals(setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.PARTIAL), methods(PaymentStrength.EMI_EXCLUDED, RequestType.TRAVEL))
        assertTrue(Method.PARTIAL in methods(PaymentStrength.EMI_CONSIDERING, RequestType.EDUCATION)!!)
    }

    @Test fun `AF-E09 a recurring cadence makes a recurring request, unknown bucket is a want`() {
        val n = ready(RequestDraft(amounts = listOf(AmountMention(r(1_500))), recurringEvery = Cadence.MONTHLY))
        assertEquals(RequestType.RECURRING, n.request.type)
        assertEquals(Bucket.WANTS, n.request.bucket)
    }

    @Test fun `N4 micro tier fits today's safe-to-spend with no deadline, offer or payment hint`() {
        assertTrue(Tiers.isMicro(small, r(1_000)))
        assertFalse(Tiers.isMicro(small, r(499)))
        assertFalse(Tiers.isMicro(small.copy(deadline = DEC3), r(1_000)))
        assertFalse(Tiers.isMicro(small.copy(methodsAccepted = setOf(Method.FULL_NOW)), r(1_000)))
        assertFalse(Tiers.isMicro(small.copy(bucket = Bucket.DEBT), r(1_000)))
    }
}
