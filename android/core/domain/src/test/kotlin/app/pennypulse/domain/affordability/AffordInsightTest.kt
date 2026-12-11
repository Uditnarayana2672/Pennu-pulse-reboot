package app.pennypulse.domain.affordability

import app.pennypulse.domain.behaviour.Claim
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** LLD 24 part D: the insight pack (N29) and the layered report (N30), on the §12 worked examples. */
class AffordInsightTest {
    private val engine = AffordEngine()
    private val insights = InsightBuilder()
    private val reports = ReportBuilder()
    private val christmas = LocalDate.of(2026, 12, 25)
    private val jan1 = LocalDate.of(2027, 1, 1)
    private val offer = EmiOffer("o1", 6, monthlyMinor = r(7_825), firstEmiOn = LocalDate.of(2027, 1, 3))

    private fun state(balance: Long = r(38_000)) = stateOf(laptopFacts(balance = balance))

    private fun laptop(
        methods: Set<Method>? = null,
        offers: List<EmiOffer> = listOf(offer),
    ) = AffordRequest(amount = r(45_000), itemKind = ItemKind.LAPTOP, deadline = christmas, offers = offers, methodsAccepted = methods)

    private class Case(val request: AffordRequest, val state: FinancialState, val decision: Decision, val pack: InsightPack, val report: LayeredReport)

    private fun case(
        request: AffordRequest = laptop(),
        state: FinancialState = state(),
        habits: List<HabitInput> = emptyList(),
        past: PastOutcome? = null,
    ): Case {
        val d = engine.evaluate(request, state)
        val pack = insights.build(request, state, d, habits, past)
        return Case(request, state, d, pack, reports.build(request, state, d, pack))
    }

    private fun LayeredReport.section(key: String) = sections.firstOrNull { it.key == key }

    private fun ReportSection.money(name: String) = assertIs<ReportValue.Money>(values.getValue(name)).minor

    private fun ReportSection.day(name: String) = assertIs<ReportValue.Day>(values.getValue(name)).date

    // ----- N29 insight pack -----

    @Test fun `N29 the shortfall waterfall of the s12 laptop adds up to 4,800 free until salary`() {
        val w = assertNotNull(case().pack.waterfall)
        assertEquals(r(38_000), w.open)
        assertEquals(0L, w.income)
        assertEquals(r(4_200), w.commitmentsTotal) // the bike EMI on 5 Dec; December's rent is already paid
        assertEquals(r(14_000), w.spending)
        assertEquals(r(15_000), w.cushion)
        assertEquals(r(4_800), w.free)
        assertEquals(LocalDate.of(2026, 12, 31), w.upTo)
        assertEquals(w.free, w.open + w.income - w.commitmentsTotal - w.spending - w.cushion)
    }

    @Test fun `N29 the waterfall adds up for any opening balance`() {
        for (balance in listOf(r(20_000), r(38_000), r(58_000), r(120_000))) {
            val w = assertNotNull(case(state = state(balance)).pack.waterfall)
            assertEquals(w.free, w.open + w.income - w.commitmentsTotal - w.spending - w.cushion, "balance $balance")
        }
    }

    @Test fun `N29 the binding day is the lowest point, the day before salary`() {
        val b = assertNotNull(case().pack.binding)
        assertEquals(LocalDate.of(2026, 12, 31), b.date)
        assertEquals(r(4_800), b.headroom)
        assertTrue(b.dayBeforeSalary)
    }

    @Test fun `N29 what would change the answer - more today, wait until 1 Jan, first EMI after the late salary, keep some aside`() {
        val changes = case().pack.changes
        assertEquals(Change.MoreToday(r(45_000) - r(4_800)), changes.filterIsInstance<Change.MoreToday>().single())
        assertEquals(Change.WaitUntil(jan1), changes.filterIsInstance<Change.WaitUntil>().single())
        assertEquals(Change.FirstEmiOnOrAfter(LocalDate.of(2027, 1, 5)), changes.filterIsInstance<Change.FirstEmiOnOrAfter>().single())
        assertEquals(Change.KeepAside(r(5_200)), changes.filterIsInstance<Change.KeepAside>().single()) // 5,155 rounded up to ₹100
    }

    @Test fun `N29 the EMI in everyday terms - 1,950 extra is about 3 days, EMIs go from 4,200 to 12,025 which is 14 percent of salary`() {
        val c = case()
        val t = c.pack.terms[c.decision.options.indexOf(c.decision.chosen)]
        // The shown total adds the default processing fee and its GST when the offer states none (Q0 b), so the shown extra is above 1,950.
        assertEquals(c.decision.chosen!!.totalShown - r(45_000), t.extraCost)
        assertTrue(t.extraCost > r(1_950) && t.extraCost < r(3_500), "was ${t.extraCost}")
        assertEquals(((t.extraCost + c.pack.usualPerDay / 2) / c.pack.usualPerDay).toInt(), t.extraInDays)
        assertEquals(r(4_200), t.monthlyDebtBefore)
        assertEquals(r(12_025), t.monthlyDebtAfter)
        assertEquals(1_414, t.debtShareAfterBps)
        assertEquals(6, t.months)
        val before = assertNotNull(t.freeBefore)
        assertTrue(before in r(42_800)..r(44_800), "was $before") // the LLD's ₹43,800 a month
        assertEquals(before - r(7_825), t.freeAfter)
    }

    @Test fun `N29 month by month the EMI plan keeps 19,800 at the end of December and 55,775 after the first EMI in January`() {
        val c = case()
        val months = c.pack.months.single { it.index == c.decision.options.indexOf(c.decision.chosen) }.months
        assertEquals(LocalDate.of(2026, 12, 31), months[0].monthEnd)
        assertEquals(r(19_800), months[0].balance)
        assertEquals(r(63_600) - r(7_825), months[1].balance)
        assertTrue(months.size in 7..12)
    }

    @Test fun `N29 comparison rows say the EMI is tight, paying now is unsafe, waiting misses the deadline`() {
        val c = case()
        fun row(m: Method) = c.pack.rows.first { it.method == m }
        assertEquals(Risk.TIGHT, row(Method.EMI_OFFER).risk)
        assertTrue(row(Method.EMI_OFFER).chosen)
        assertEquals(Risk.UNSAFE, row(Method.FULL_NOW).risk)
        assertTrue(row(Method.WAIT_FULL).failReasons.any { it is FailReason.MissesDeadline })
    }

    @Test fun `N29 habit levers only use findings whose claims allow a plain amount, and cover the extra cost`() {
        val allowed = HabitInput("F1", "Food delivery", r(6_000), setOf(Claim.LEDGER))
        val lever = case(habits = listOf(allowed)).pack.habits.single()
        assertEquals(r(550), lever.cutPerMonth) // 3,125.82 extra over 6 months = 521, up to the next ₹50
        assertEquals(6, lever.months)
        assertTrue(case(habits = listOf(allowed.copy(claims = setOf(Claim.TIME)))).pack.habits.isEmpty())
        assertTrue(case(habits = listOf(allowed.copy(monthlyAverage = r(900)))).pack.habits.isEmpty(), "never more than a third of the habit")
    }

    @Test fun `N29 the past outcome hook and the assumptions come through, grade B`() {
        val c = case(past = PastOutcome.WaitedThenBought(6))
        assertEquals(PastOutcome.WaitedThenBought(6), c.pack.pastOutcome)
        assertEquals(Grade.B, c.pack.grade)
        assertTrue(c.pack.assumptions.any { it.code == AssumptionCode.UNDATED_COMMITMENT })
        assertNull(c.pack.cushionImpact)
    }

    @Test fun `N29 free on the full date - after salary 48,600 is free through January`() {
        assertEquals(r(48_600), case().pack.freeOnFullDate)
    }

    @Test fun `AF-C4 the insight pack and the report are the same twice`() {
        val a = case()
        val b = case()
        assertEquals(a.pack, b.pack)
        assertEquals(a.report, b.report)
    }

    // ----- N30 layered report -----

    @Test fun `N30 the s12 laptop report has a verdict, why, when in full, options, risk, what changes it and confidence B`() {
        val r = case().report
        val verdict = assertNotNull(r.section("verdict.plan_emi"))
        assertEquals(r(7_825), verdict.money("monthly"))
        assertEquals(6, assertIs<ReportValue.Count>(verdict.values.getValue("months")).n)
        val why = assertNotNull(r.section("why.waterfall"))
        assertEquals(r(4_800), why.money("free"))
        assertEquals(r(14_000), why.money("spending"))
        val whenLater = assertNotNull(r.section("when.later_free"))
        assertEquals(jan1, whenLater.day("date"))
        assertEquals(r(48_600), whenLater.money("free"))
        val late = assertNotNull(r.section("risk.late_salary"))
        assertTrue(late.money("short") in 515_000L..516_000L)
        assertEquals(3, assertIs<ReportValue.Count>(late.values.getValue("days")).n)
        assertNotNull(r.section("change.keep_aside"))
        assertNotNull(r.section("confidence.b")?.rows?.firstOrNull { it.key == "assumption.undated_commitment" })
    }

    @Test fun `N30 option rows carry the reason for a no and the everyday terms for the EMI`() {
        val rows = assertNotNull(case().report.section("options")).rows
        val keys = rows.map { it.key }
        assertTrue("option.emi.tight" in keys, keys.toString())
        val full = rows.first { it.key == "option.full.no" }
        assertEquals("reason.cushion", full.parts.getValue("reason").key)
        assertTrue("option.wait.late" in keys)
        val partial = rows.first { it.key == "option.partial.no" }
        assertEquals("reason.partial_not_allowed", partial.parts.getValue("reason").key)
        assertEquals("terms.full", rows.first { it.key == "option.emi.tight" }.parts.getValue("terms").key)
    }

    @Test fun `N30 follow-up chips - wait till 1 Jan, I took the EMI, add rent's date`() {
        val chips = assertNotNull(case().report.section("chips")).rows.map { it.key }
        assertEquals(listOf("chip.wait", "chip.took_emi", "chip.add_date"), chips)
    }

    @Test fun `N30 s12 example 2 has the money but wants the EMI - no why, no risk, one line that paying in full saves 1,950`() {
        val c = case(laptop(methods = setOf(Method.EMI_OFFER)), state(r(120_000)))
        val r = c.report
        assertNotNull(r.section("verdict.plan_emi"))
        assertNull(r.section("why.waterfall"), "nothing to explain when the money is there")
        assertNull(r.sections.firstOrNull { it.kind == SectionKind.RISKS })
        assertEquals(r(1_950), assertNotNull(r.section("when.full_also_safe_saves")).money("saving"))
        assertNull(r.section("when.later"))
        assertNull(r.section("change.keep_aside"))
        assertFalse(r.sections.any { it.key == "chip.wait" })
    }

    @Test fun `N30 a no-cost EMI says paying in full is also safe and costs nothing extra`() {
        val noCost = offer.copy(monthlyMinor = r(7_500), type = OfferType.NO_COST)
        val r = case(laptop(methods = setOf(Method.EMI_OFFER), offers = listOf(noCost)), state(r(120_000))).report
        assertNotNull(r.section("when.full_also_safe_free"))
        assertNull(r.section("when.full_also_safe_saves"))
    }

    @Test fun `N30 paying in full now is a plain yes with the lowest balance`() {
        val c = case(AffordRequest(amount = r(5_000)), state(r(120_000)))
        val v = assertNotNull(c.report.section("verdict.now"))
        assertEquals(r(5_000), v.money("amount"))
        assertTrue(v.money("lowest") >= r(15_000))
        assertNull(c.report.section("why.waterfall"))
    }

    @Test fun `N30 EMI only and no EMI passes gives the failing rule and the already-computed alternative`() {
        val steep = offer.copy(monthlyMinor = r(40_000))
        val c = case(laptop(methods = setOf(Method.EMI_OFFER), offers = listOf(steep)).copy(deadline = null))
        assertEquals(Status.NOT_AFFORDABLE, c.decision.status)
        val v = assertNotNull(c.report.section("verdict.not_with_alternative"))
        assertEquals(jan1, v.day("date"))
        assertTrue(
            c.report.sections.any { it.key == "risk.offer_rejected" } || assertNotNull(c.report.section("options")).rows.any { it.parts.containsKey("reason") },
        )
    }

    @Test fun `N30 safe only after the deadline says when it is safe from`() {
        val c = case(AffordRequest(amount = r(45_000), itemKind = ItemKind.LAPTOP, deadline = LocalDate.of(2026, 12, 10)))
        val v = assertNotNull(c.report.section("verdict.not_by_deadline"))
        assertEquals(jan1, v.day("date"))
        assertEquals(LocalDate.of(2026, 12, 10), v.day("deadline"))
    }

    @Test fun `N30 nothing within the horizon is a plain no`() {
        val c = case(AffordRequest(amount = r(50_000_000)), state())
        assertEquals(Status.NOT_AFFORDABLE, c.decision.status)
        assertNotNull(c.report.section("verdict.not"))
    }

    @Test fun `N30 the report only uses keys the content has lines for`() {
        val all = ReportKeys.ALL.toSet()
        val cases = listOf(
            case(),
            case(laptop(methods = setOf(Method.EMI_OFFER)), state(r(120_000))),
            case(AffordRequest(amount = r(5_000)), state(r(120_000))),
            case(laptop(methods = setOf(Method.EMI_OFFER), offers = listOf(offer.copy(monthlyMinor = r(40_000))))),
            case(AffordRequest(amount = r(45_000), itemKind = ItemKind.LAPTOP)),
        )
        for (c in cases) {
            val unknown = c.report.keys() - all
            assertTrue(unknown.isEmpty(), "keys with no content line: $unknown")
        }
    }

    @Test fun `N30 the EMI envelope is shown when the user has no offer`() {
        val c = case(AffordRequest(amount = r(45_000), itemKind = ItemKind.LAPTOP, deadline = christmas))
        val env = c.report.section("envelope")
        assertNotNull(env)
        assertTrue(env.rows.isNotEmpty() && env.rows.all { it.key == "envelope.row" })
    }
}
