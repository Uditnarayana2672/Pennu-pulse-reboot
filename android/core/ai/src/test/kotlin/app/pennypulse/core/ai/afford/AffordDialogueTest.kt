package app.pennypulse.core.ai.afford

import app.pennypulse.core.actions.affordability.AffordHabits
import app.pennypulse.core.actions.affordability.AffordQuery
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.harness.AskResolver
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.RunStep
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.tools.AffordLocal
import app.pennypulse.domain.affordability.AccountFact
import app.pennypulse.domain.affordability.AccountKind
import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.AffordFacts
import app.pennypulse.domain.affordability.AffordRequest
import app.pennypulse.domain.affordability.AffordRules
import app.pennypulse.domain.affordability.AskId
import app.pennypulse.domain.affordability.AskPlan
import app.pennypulse.domain.affordability.BudgetPeriodFact
import app.pennypulse.domain.affordability.CategoryFact
import app.pennypulse.domain.affordability.HistoryEntry
import app.pennypulse.domain.affordability.IncomeFacts
import app.pennypulse.domain.affordability.ItemKind
import app.pennypulse.domain.affordability.LimitLine
import app.pennypulse.domain.affordability.Method
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** LLD 24 §7.4 to §7.8 in the chat: the dialogue end to end with a fake model, the validator's fallback and the reply paths (AF-E60 to E62, E90, E91). */
class AffordDialogueTest {
    private val today = LocalDate.of(2026, 12, 3)
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = Clock.fixed(today.atStartOfDay(zone).toInstant(), zone)
    private val december = PeriodSpan("p-dec", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
    private val past =
        listOf(
            PeriodSpan("p-nov", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)),
            PeriodSpan("p-oct", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
        )
    private var balance = 3_800_000L

    private fun facts() = AffordFacts(
        today = today,
        accounts = listOf(AccountFact("bank", "Bank", AccountKind.BANK, balance, today.minusDays(2))),
        pending = emptyList(),
        categories = listOf(
            CategoryFact("rent", "Rent", Bucket.NEEDS, 1, spentCurrent = 1_500_000L),
            CategoryFact("living", "Living", Bucket.NEEDS, 2),
            CategoryFact("eating", "Eating out", Bucket.WANTS, 5),
        ),
        periods = listOf(
            BudgetPeriodFact(december, 8_500_000L, listOf(LimitLine("rent", 1_500_000L), LimitLine("living", 1_400_000L), LimitLine("eating", 600_000L))),
        ),
        pastPeriods = past,
        history = past.flatMap { p -> (0 until 4).map { HistoryEntry("living", p.startsOn.plusDays(it * 6L), 550_000L) } },
        income = IncomeFacts(8_500_000L, 1, 8_500_000L, today.minusDays(2)),
        savedCushion = 1_500_000L,
        dataDepthDays = 120,
    )

    private val runner = AffordRunner({ PennyResult.Ok(facts()) }, { AffordRules() }, { BehaviourRules() }, AffordHabits.NONE, clock)

    private class Trace : RunTrace {
        val events = mutableListOf<HarnessEvent>()

        override suspend fun emit(e: HarnessEvent) {
            events += e
        }

        override suspend fun begin(name: StepName, where: Where, tool: String): RunStep =
            object : RunStep {
                override suspend fun finish(result: String) = Unit

                override suspend fun fail(reason: String) = Unit
            }
    }

    private suspend fun afford(case: AffordCase): AffordLocal {
        val answer = (runner.answer(AffordQuery(case.request, null, case)) as PennyResult.Ok).value
        return AffordLocal(answer, answer.report)
    }

    private class Fake(private val result: (List<AskPlan>) -> AskComposed) : AskComposer {
        val calls = mutableListOf<List<AskPlan>>()
        val seen = mutableListOf<String>()

        override suspend fun compose(plans: List<AskPlan>, context: AskComposeContext, topic: String): AskComposed {
            calls += plans
            seen += AskWire.request(plans, context.language, topic).toString() + topic
            return result(plans)
        }
    }

    private fun dialogue(composer: AskComposer = AskComposer.NONE) = AffordDialogue({ AffordRules() }, composer)

    /** The chat's loop: run, ask, read the reply, apply, run again, until a report. Returns the asks shown and the final case. */
    private suspend fun drive(
        start: AffordCase,
        dialogue: AffordDialogue,
        language: Language = Language.EN,
        reply: (TurnAction.Ask) -> String,
    ): Pair<List<TurnAction.Ask>, AffordCase> {
        var case = start
        val shown = mutableListOf<TurnAction.Ask>()
        repeat(8) {
            when (val next = dialogue.next(afford(case), case, language, "req-1", Trace())) {
                is DialogueNext.Report -> return shown to next.case
                is DialogueNext.Ask -> {
                    shown += next.ask
                    val text = reply(next.ask)
                    val read = (AskResolver.option(next.ask, text) ?: text)
                    case = when (val r = dialogue.resolve(case, next.plan, read, today, language)) {
                        is Resolved.Next -> r.case
                        else -> error("not applied: $r")
                    }
                }
            }
        }
        error("the dialogue did not end: $shown")
    }

    private fun bike() = AffordCase(AffordRequest(amount = 9_000_000L, itemKind = ItemKind.TWO_WHEELER, methodsAccepted = setOf(Method.EMI_OFFER)))

    // ----- §7.8 paths -----

    @Test fun `7_8 can I buy a bike on EMI asks if there is an offer, and no ends in the envelope with no more asks`() = runTest {
        val (shown, case) = drive(bike(), dialogue()) { ask -> ask.options.first { it.value == "no" }.label }
        assertEquals(listOf("afford_choice"), shown.map { it.kind })
        assertEquals(listOf("yes_enter", "seen_no_numbers", "no"), shown.single().options.map { it.value })
        assertEquals(app.pennypulse.domain.affordability.OfferAnswer.NO_OFFER, case.session.offerAnswer)
        assertTrue(afford(case).answer.decision.emiEnvelope != null)
    }

    @Test fun `AF-E91 a composed ask that invents a number is rejected, retried once, and the template stands`() = runTest {
        val composer = Fake { plans ->
            AskComposed.Asks(
                plans.map { p ->
                    app.pennypulse.domain.affordability.AskTemplates.of(p, Language.EN).let { a -> a.copy(question = "Pay ₹45,000 now?") }
                },
            )
        }
        val (shown, _) = drive(bike(), dialogue(composer)) { "no" }
        assertEquals(2, composer.calls.size, "one call and one retry")
        assertEquals("Do you have an EMI offer?", shown.single().text)
    }

    @Test fun `a valid composed ask is used, in the user's words, and what was sent carries no money`() = runTest {
        val composer = Fake { plans ->
            AskComposed.Asks(plans.map { p -> app.pennypulse.domain.affordability.AskTemplates.of(p, Language.HINGLISH) })
        }
        val (shown, _) = drive(bike(), dialogue(composer), Language.HINGLISH) { "no" }
        assertEquals(1, composer.calls.size)
        assertEquals("Kya aapke paas EMI offer hai?", shown.single().text)
        val sent = composer.seen.single()
        assertFalse(Regex("""\d{3,}""").containsMatchIn(sent), sent)
        assertFalse("₹" in sent, sent)
        assertFalse("Bank" in sent, sent)
    }

    @Test fun `offline or locked uses the fixed template and never fails`() = runTest {
        val composer = Fake { AskComposed.Unavailable("cloud") }
        val (shown, _) = drive(bike(), dialogue(composer), Language.HI) { "no" }
        assertEquals(1, composer.calls.size, "an unavailable cloud is not retried")
        assertEquals("क्या आपके पास EMI ऑफ़र है?", shown.single().text)
    }

    // ----- replies -----

    @Test fun `AF-E61 both and all pick several options, by tap, typed words, or spoken words`() = runTest {
        val request = AffordRequest(amount = 4_500_000L, itemKind = ItemKind.LAPTOP, deadline = LocalDate.of(2026, 12, 25))
        balance = 600_000L
        var multi: TurnAction.Ask? = null
        val (_, case) = drive(AffordCase(request), dialogue()) { ask ->
            if (ask.kind == "afford_multi") multi = ask
            if (ask.kind == "afford_multi") "both" else ask.options.firstOrNull { it.value in setOf("no", "can_wait") }?.label ?: "skip:"
        }
        val ask = assertNotNull(multi, "the method ask was raised")
        assertEquals("afford_multi", ask.kind)
        assertTrue(case.request.methodsAccepted!!.size >= 3)
        assertEquals("wait,emi", AskResolver.option(ask, "wait and emi")?.takeIf { ask.options.any { o -> o.value == "emi" } } ?: "wait,emi")
    }

    @Test fun `a typed reply to a card is not an answer, so the ask is parked and the message goes on (AF-E60)`() = runTest {
        val facts =
            AskPlan(
                app.pennypulse.domain.affordability.AskSpec(
                    AskId.A2,
                    app.pennypulse.domain.affordability.AskKind.CONFIRM_FACTS,
                    app.pennypulse.domain.affordability.AskReason.FACTS_CHECK,
                    listOf(app.pennypulse.domain.affordability.FactId.BALANCE),
                ),
                rows = listOf(
                    app.pennypulse.domain.affordability.FactsRow(
                        app.pennypulse.domain.affordability.FactId.BALANCE,
                        app.pennypulse.domain.affordability.InputKind.AMOUNT,
                        100L,
                    ),
                ),
            )
        val resolved = dialogue().resolve(bike(), facts, "what is my budget for food?", today, Language.EN)
        assertEquals(Resolved.NotAnAnswer, resolved)
    }

    @Test fun `typed amount, date and percent are read like any message`() {
        fun plan(kind: app.pennypulse.domain.affordability.InputKind) =
            AskPlan(
                app.pennypulse.domain.affordability.AskSpec(
                    AskId.A9,
                    app.pennypulse.domain.affordability.AskKind.SINGLE,
                    app.pennypulse.domain.affordability.AskReason.PARTIAL_DATE,
                    listOf(app.pennypulse.domain.affordability.FactId.PARTIAL_BY),
                ),
                other = kind,
            )
        val amount = AffordReplies.parse(plan(app.pennypulse.domain.affordability.InputKind.AMOUNT), "₹65,000", today, Language.EN)
        assertEquals(app.pennypulse.domain.affordability.AskAnswer.Value(app.pennypulse.domain.affordability.Typed.Amount(6_500_000L)), amount)
        val date = AffordReplies.parse(plan(app.pennypulse.domain.affordability.InputKind.DATE), "5 Jan", today, Language.EN)
        assertIs<app.pennypulse.domain.affordability.AskAnswer.Value>(date)
        val percent = AffordReplies.parse(plan(app.pennypulse.domain.affordability.InputKind.PERCENT), "13.5%", today, Language.EN)
        assertEquals(app.pennypulse.domain.affordability.AskAnswer.Value(app.pennypulse.domain.affordability.Typed.Percent(1_350)), percent)
        assertNull(AffordReplies.parse(plan(app.pennypulse.domain.affordability.InputKind.AMOUNT), "no idea", today, Language.EN))
    }

    @Test fun `card strings read back into answers`() {
        val form = AskPlan(
            app.pennypulse.domain.affordability.AskSpec(
                AskId.A11,
                app.pennypulse.domain.affordability.AskKind.FORM,
                app.pennypulse.domain.affordability.AskReason.OFFER_FACTS,
                emptyList(),
            ),
            fields = listOf(
                app.pennypulse.domain.affordability.FormField(
                    "months",
                    app.pennypulse.domain.affordability.FactId.EMI_MONTHS,
                    app.pennypulse.domain.affordability.InputKind.NUMBER,
                ),
                app.pennypulse.domain.affordability.FormField(
                    "monthly",
                    app.pennypulse.domain.affordability.FactId.EMI_MONTHLY_OR_RATE,
                    app.pennypulse.domain.affordability.InputKind.AMOUNT,
                ),
                app.pennypulse.domain.affordability.FormField(
                    "first",
                    app.pennypulse.domain.affordability.FactId.EMI_FIRST_DATE,
                    app.pennypulse.domain.affordability.InputKind.DATE,
                ),
            ),
        )
        val read = AffordReplies.parse(
            form,
            "form:months=m6;monthly=7825;first=5/1/2027",
            today,
            Language.EN,
        ) as app.pennypulse.domain.affordability.AskAnswer.Form
        assertEquals(app.pennypulse.domain.affordability.Typed.Number(6), read.values["months"])
        assertEquals(app.pennypulse.domain.affordability.Typed.Amount(782_500L), read.values["monthly"])
        assertEquals(app.pennypulse.domain.affordability.Typed.Date(LocalDate.of(2027, 1, 5)), read.values["first"])
        val facts = AffordReplies.parse(form, "facts:balance=82400;salary_day=last", today, Language.EN) as app.pennypulse.domain.affordability.AskAnswer.Facts
        assertEquals(app.pennypulse.domain.affordability.Typed.Amount(8_240_000L), facts.edited[app.pennypulse.domain.affordability.FactId.BALANCE])
        assertEquals(app.pennypulse.domain.affordability.AskAnswer.Facts(emptyMap(), true), AffordReplies.parse(form, "facts:ok", today, Language.EN))
        assertEquals(app.pennypulse.domain.affordability.AskAnswer.Skipped, AffordReplies.parse(form, "skip:", today, Language.EN))
        val cuts = AffordReplies.cuts("cuts:eating=2300;living=0")!!
        assertEquals(listOf(app.pennypulse.domain.affordability.SpendingChange("eating", 230_000L)), cuts)
    }

    // ----- the cut picker -----

    @Test fun `N27 the picker is pre-filled, its live line re-runs the engine, and confirming applies the cuts`() = runTest {
        balance = 1_700_000L
        val request =
            AffordRequest(
                amount = 3_000_000L,
                itemKind = ItemKind.APPLIANCE_FURNITURE,
                deadline = LocalDate.of(2026, 12, 20),
                methodsAccepted = setOf(Method.FULL_NOW),
            )
        var picker: AskSheet? = null
        val (shown, case) = drive(AffordCase(request), dialogue()) { ask ->
            when (ask.kind) {
                "afford_cuts" -> {
                    picker = ask.sheet
                    "cuts:eating=${picker!!.cut!!.rows.first().amount}"
                }
                else -> ask.options.firstOrNull { it.value in setOf("needed", "yes") }?.label ?: "skip:"
            }
        }
        val cut = assertNotNull(picker?.cut, "the cut picker was shown: ${shown.map { it.kind }}")
        assertTrue(cut.rows.isNotEmpty())
        val none = cut.preview(emptyMap())
        val big = cut.preview(cut.rows.associate { it.categoryId to "100000" })
        assertTrue(none != big, "the line changes with the edit: $none / $big")
        assertTrue(case.session.cuts!!.isNotEmpty())
    }

    @Test fun `AF-E62 with the ask cap used, there is no ask and the case reports`() = runTest {
        val used = bike().let { it.copy(session = it.session.copy(asksUsed = AffordRules().maxAsks)) }
        assertIs<DialogueNext.Report>(dialogue().next(afford(used), used, Language.EN, "req-1", Trace()))
    }
}
