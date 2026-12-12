package app.pennypulse.domain.affordability

import app.pennypulse.domain.ai.Language
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** LLD 24 §7.4 to §7.7: the ask plan, the validator, the fixed templates, answers and the case (AF-E60 to E62, E90 to E93). */
class AffordAskTest {
    private val rules = AffordRules()
    private val planner = DialoguePlanner(rules)
    private val updates = CaseUpdates(rules)
    private val today = DEC3
    private val christmas = LocalDate.of(2026, 12, 25)

    private fun request(methods: Set<Method>? = null) = AffordRequest(
        amount = r(45_000),
        itemKind = ItemKind.LAPTOP,
        deadline = christmas,
        methodsAccepted = methods,
    )

    private fun plan(
        spec: AskSpec,
        request: AffordRequest = request(),
        facts: AffordFacts = laptopFacts(),
    ) = AskPlans.of(spec, request, stateOf(facts, request))

    private fun methodPlan() = plan(AskSpec(AskId.A8, AskKind.MULTI, AskReason.METHOD_UNKNOWN, listOf(FactId.METHOD), listOf("wait", "emi", "any")))

    private fun monthsPlan() = plan(
        AskSpec(AskId.A11, AskKind.FORM, AskReason.OFFER_FACTS, listOf(FactId.EMI_MONTHS, FactId.EMI_MONTHLY_OR_RATE), required = true),
    )

    // ----- the validator (§7.4, AF-E91) -----

    @Test fun `AF-E91 the fixed templates always pass the validator, in all three languages`() {
        val plans = listOf(
            methodPlan(),
            monthsPlan(),
            plan(AskSpec(AskId.A10, AskKind.SINGLE, AskReason.OFFER_EXISTS, listOf(FactId.EMI_EXISTS), listOf("yes_enter", "seen_no_numbers", "no"))),
            plan(AskSpec(AskId.A13, AskKind.SINGLE, AskReason.NEEDED_NOW, listOf(FactId.NEEDED_NOW), listOf("needed", "can_wait"))),
            plan(AskSpec(AskId.A14, AskKind.SINGLE, AskReason.CUTS_OPEN, listOf(FactId.CUTS_OPEN), listOf("yes", "no"))),
            plan(AskSpec(AskId.A9, AskKind.SINGLE, AskReason.PARTIAL_ALLOWED, listOf(FactId.PARTIAL_ALLOWED), listOf("yes", "no", "not_sure"))),
            plan(AskSpec(AskId.A9, AskKind.SINGLE, AskReason.PARTIAL_DATE, listOf(FactId.PARTIAL_BY))),
            plan(AskSpec(AskId.A2, AskKind.CONFIRM_FACTS, AskReason.FACTS_CHECK, listOf(FactId.BALANCE, FactId.INCOME, FactId.SALARY_DAY, FactId.FIXED_COSTS))),
        )
        for (p in plans) {
            for (language in Language.entries) {
                val ask = AskTemplates.of(p, language)
                assertEquals(AskVerdict.Valid, AskValidator.check(p, ask), "${p.id} $language")
            }
        }
    }

    @Test fun `AF-E91 an option label with a number that is not the candidate's is rejected`() {
        val p = monthsPlan()
        val ask = AskTemplates.of(p, Language.EN)
        val bad = ask.copy(
            fields = ask.fields.map { f ->
                if (f.key ==
                    AskPlans.F_MONTHS
                ) {
                    f.copy(options = f.options.map { if (it.id == "m6") it.copy(label = "7 months") else it })
                } else {
                    f
                }
            },
        )
        val verdict = assertIs<AskVerdict.Invalid>(AskValidator.check(p, bad))
        assertTrue(AskProblem.INVENTED_NUMBER in verdict.problems)
    }

    @Test fun `a question or reason that carries a number, or a date, is rejected`() {
        val p = methodPlan()
        val ask = AskTemplates.of(p, Language.EN)
        assertIs<AskVerdict.Invalid>(AskValidator.check(p, ask.copy(question = "Paying 45,000 today isn't safe. Which can you consider?")))
        assertIs<AskVerdict.Invalid>(AskValidator.check(p, ask.copy(reason = "Pay by 5 Jan")))
        assertEquals(AskVerdict.Valid, AskValidator.check(p, ask.copy(question = "Paying {r1} today isn't safe. Which can you consider?")))
    }

    @Test fun `more than five options, or too few, or an option that is not a candidate is rejected`() {
        val p = methodPlan()
        val ask = AskTemplates.of(p, Language.EN)
        val six = ask.copy(options = ask.options + (1..3).map { ComposedOption("x$it", "Extra") })
        assertTrue(AskProblem.TOO_MANY_OPTIONS in assertIs<AskVerdict.Invalid>(AskValidator.check(p, six)).problems)
        assertTrue(AskProblem.UNKNOWN_OPTION in assertIs<AskVerdict.Invalid>(AskValidator.check(p, six)).problems)
        val one = ask.copy(options = ask.options.take(1))
        assertTrue(AskProblem.TOO_FEW_OPTIONS in assertIs<AskVerdict.Invalid>(AskValidator.check(p, one)).problems)
    }

    @Test fun `multi-select on options that exclude each other is rejected, and on the method ask it is accepted`() {
        val months = plan(AskSpec(AskId.A10, AskKind.SINGLE, AskReason.OFFER_EXISTS, listOf(FactId.EMI_EXISTS), listOf("yes_enter", "seen_no_numbers", "no")))
        val single = AskTemplates.of(months, Language.EN)
        val multi = single.copy(maxSelect = 3)
        assertTrue(AskProblem.MULTI_ON_EXCLUSIVE in assertIs<AskVerdict.Invalid>(AskValidator.check(months, multi)).problems)
        val method = methodPlan()
        assertEquals(AskVerdict.Valid, AskValidator.check(method, AskTemplates.of(method, Language.EN).copy(maxSelect = 3)))
    }

    @Test fun `a label longer than 40 characters or a reason longer than 80 is rejected`() {
        val p = methodPlan()
        val ask = AskTemplates.of(p, Language.EN)
        val long = ask.copy(options = ask.options.map { it.copy(label = "x".repeat(41)) }, reason = "y".repeat(81))
        val problems = assertIs<AskVerdict.Invalid>(AskValidator.check(p, long)).problems
        assertTrue(AskProblem.LABEL_TOO_LONG in problems && AskProblem.REASON_TOO_LONG in problems)
    }

    @Test fun `the composer may not change the kind to one the plan does not allow`() {
        val p = methodPlan()
        assertTrue(
            AskProblem.KIND_NOT_ALLOWED in
                assertIs<AskVerdict.Invalid>(AskValidator.check(p, AskTemplates.of(p, Language.EN).copy(kind = AskKind.FORM))).problems,
        )
    }

    // ----- plans: the engine owns the numbers -----

    @Test fun `the facts card carries the engine's values and only the rows that matter`() {
        val spec = AskSpec(AskId.A2, AskKind.CONFIRM_FACTS, AskReason.FACTS_CHECK, listOf(FactId.BALANCE, FactId.SALARY_DAY))
        val p = plan(spec)
        assertEquals(listOf(FactId.BALANCE, FactId.SALARY_DAY), p.rows.map { it.fact })
        assertNotNull(p.rows.first().minor)
    }

    @Test fun `the offer form shows only the missing rows and prefills what the message gave`() {
        val offer = EmiOffer("o1", 6, monthlyMinor = r(7_825))
        val req = request().copy(offers = listOf(offer))
        val spec = AskSpec(AskId.A11, AskKind.FORM, AskReason.OFFER_FACTS, listOf(FactId.EMI_TYPE, FactId.EMI_FEE))
        val keys = plan(spec, req).fields.map { it.key }
        assertEquals(listOf(AskPlans.F_TYPE, AskPlans.F_FEE), keys)
    }

    // ----- answers and the case -----

    @Test fun `AF-E61 both and all arrive as several ids and become the accepted methods`() {
        val applied = updates.apply(AffordCase(request()), methodPlan(), AskAnswer.Choice(listOf("wait", "emi")), today)
        val case = assertIs<Applied.Next>(applied).case
        assertEquals(setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.EMI_OFFER), case.request.methodsAccepted)
        val any = assertIs<Applied.Next>(updates.apply(AffordCase(request()), methodPlan(), AskAnswer.Choice(listOf("any")), today)).case
        assertEquals(setOf(Method.FULL_NOW, Method.WAIT_FULL, Method.PARTIAL, Method.EMI_OFFER), any.request.methodsAccepted)
    }

    @Test fun `no fact is asked twice in a case, and the planner moves on after an answer`() {
        val req = request()
        val state = stateOf(laptopFacts(), req)
        var case = AffordCase(req)
        val seen = mutableListOf<AskId>()
        repeat(6) {
            val step = planner.next(case.request, state, case.session)
            if (step !is DialogueStep.Ask) return@repeat
            seen += step.spec.id
            val p = AskPlans.of(step.spec, case.request, state)
            val answer = when (p.id) {
                AskId.A8 -> AskAnswer.Choice(listOf("wait"))
                AskId.A2 -> AskAnswer.Facts(emptyMap(), correct = true)
                else -> AskAnswer.Skipped
            }
            case = assertIs<Applied.Next>(updates.apply(case, p, answer, today)).case
        }
        assertEquals(seen.size, seen.toSet().size, "each ask once: $seen")
    }

    @Test fun `AF-E62 once the cap is used the planner reports with the facts it did not ask`() {
        val req = request()
        val state = stateOf(laptopFacts(), req)
        val used = DialogueSession(asksUsed = rules.maxAsks)
        val step = planner.next(req, state, used)
        assertIs<DialogueStep.Report>(step)
    }

    @Test fun `AF-E92 a fact the user supplies later replaces the assumption in the re-run`() {
        val req = request()
        val facts = laptopFacts()
        val before = stateOf(facts, req)
        val spec = AskSpec(AskId.A2, AskKind.CONFIRM_FACTS, AskReason.FACTS_CHECK, listOf(FactId.BALANCE))
        val p = AskPlans.of(spec, req, before)
        val answer = AskAnswer.Facts(mapOf(FactId.BALANCE to Typed.Amount(r(500_000))), correct = false)
        val case = assertIs<Applied.Next>(updates.apply(AffordCase(req), p, answer, today)).case
        assertEquals(r(500_000), case.overrides.balance)
        assertTrue(case.writes.any { it is FactWrite.Balance })
        val after = stateOf(case.overrides.applyTo(facts), req)
        assertEquals(r(500_000), after.opening - (before.opening - facts.accounts.filter { it.kind != AccountKind.CARD }.sumOf { it.balance }))
    }

    @Test fun `an edited salary day is clamped and offered through the salary rule`() {
        val p = AskPlans.of(
            AskSpec(AskId.A2, AskKind.CONFIRM_FACTS, AskReason.FACTS_CHECK, listOf(FactId.SALARY_DAY)),
            request(),
            stateOf(laptopFacts(), request()),
        )
        val case = assertIs<Applied.Next>(
            updates.apply(AffordCase(request()), p, AskAnswer.Facts(mapOf(FactId.SALARY_DAY to Typed.Day(31)), false), today),
        ).case
        assertEquals(app.pennypulse.domain.period.PeriodPlanner.LAST_DAY, (case.writes.single() as FactWrite.SalaryDay).day)
    }

    @Test fun `an offer whose months times monthly is below the price is asked again, not used`() {
        val p = monthsPlan()
        val answer = AskAnswer.Form(mapOf(AskPlans.F_MONTHS to Typed.Number(6), AskPlans.F_MONTHLY to Typed.Amount(r(5_000))))
        val reask = assertIs<Applied.Reask>(updates.apply(AffordCase(request()), p, answer, today))
        assertTrue(reask.problems.any { it is Inconsistency.TotalBelowPrice })
    }

    @Test fun `a good offer form becomes the offer and no write is queued for it (offer facts stay in the case)`() {
        val p = monthsPlan()
        val answer = AskAnswer.Form(mapOf(AskPlans.F_MONTHS to Typed.Number(6), AskPlans.F_MONTHLY to Typed.Amount(r(7_825))))
        val case = assertIs<Applied.Next>(updates.apply(AffordCase(request()), p, answer, today)).case
        assertEquals(6, case.request.offers.single().months)
        assertTrue(case.writes.isEmpty())
    }

    @Test fun `a new fixed cost is offered as a debt proposal`() {
        val spec = AskSpec(AskId.A2, AskKind.CONFIRM_FACTS, AskReason.FACTS_CHECK, listOf(FactId.NEW_COMMITMENT))
        val p = AskPlans.of(spec, request(), stateOf(laptopFacts(), request()))
        val case = assertIs<Applied.Next>(
            updates.apply(AffordCase(request()), p, AskAnswer.Facts(mapOf(FactId.NEW_COMMITMENT to Typed.Amount(r(2_000))), false), today),
        ).case
        assertEquals(FactWrite.Debt(r(2_000)), case.writes.single())
        assertEquals(r(2_000), case.overrides.newCommitment)
    }

    @Test fun `the partial date becomes the deadline only when there was none`() {
        val spec = AskSpec(AskId.A9, AskKind.SINGLE, AskReason.PARTIAL_DATE, listOf(FactId.PARTIAL_BY))
        val none = request().copy(deadline = null)
        val p = AskPlans.of(spec, none, stateOf(laptopFacts(), none))
        val date = LocalDate.of(2027, 1, 5)
        val case = assertIs<Applied.Next>(updates.apply(AffordCase(none), p, AskAnswer.Value(Typed.Date(date)), today)).case
        assertEquals(date, case.request.deadline)
        val kept = assertIs<Applied.Next>(updates.apply(AffordCase(request()), p, AskAnswer.Value(Typed.Date(date)), today)).case
        assertEquals(christmas, kept.request.deadline)
    }
}
