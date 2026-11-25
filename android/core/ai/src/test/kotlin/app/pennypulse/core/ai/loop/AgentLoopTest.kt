package app.pennypulse.core.ai.loop

import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.core.ai.context.AgentUserCard
import app.pennypulse.core.ai.context.ContextBudget
import app.pennypulse.core.ai.context.ContextBuilder
import app.pennypulse.core.ai.context.ContextInput
import app.pennypulse.core.ai.context.PlanReplace
import app.pennypulse.core.ai.context.PlanSkip
import app.pennypulse.core.ai.context.PlanStep
import app.pennypulse.core.ai.context.TurnBudget
import app.pennypulse.core.ai.context.TurnPlanUpdate
import app.pennypulse.core.ai.context.TurnToolCall
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.RunStep
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolDescriptor
import app.pennypulse.core.ai.tools.ToolInput
import app.pennypulse.core.ai.tools.ToolProvider
import app.pennypulse.core.ai.tools.ToolResult
import app.pennypulse.core.ai.tools.ToolReturns
import app.pennypulse.core.ai.tools.Toolset
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class AgentLoopTest {
    @get:Rule val dir = TemporaryFolder()
    private val empty = JsonObject(emptyMap())
    private val clock = Clock.fixed(Instant.parse("2026-11-25T08:00:00Z"), ZoneOffset.UTC)
    private val read = TurnToolCall("read", empty)
    private val events = mutableListOf<HarnessEvent>()
    private val bodies = mutableListOf<JsonObject>()
    private var executions = 0
    private var active = 0
    private var peak = 0
    private val provider = object : ToolProvider {
        override fun descriptors() = listOf("read", "other", "third").map { tool ->
            ToolDescriptor(
                ActionSpec(ActionName(tool), ActionKind.READ, FeatureKey.READS_BASIC, false, emptyList()),
                tool,
                emptyList(),
                ToolReturns(listOf("Checked"), emptyList(), emptyList(), emptyList(), emptyList(), "No data"),
                Toolset.RECORDS,
                minAppVersion = "1",
                tags = setOf("records"),
            )
        }
        override suspend fun run(tool: String, resultId: String, args: JsonObject, input: ToolInput, locked: Boolean): PennyResult<ToolResult> {
            executions++
            active++
            peak = maxOf(peak, active)
            delay(5)
            active--
            return PennyResult.Ok(ToolResult(resultId, listOf("Spent {$resultId.total}"), empty, mapOf("$resultId.total" to Held.Amount(Money(62950)))))
        }
    }
    private val catalog = ToolCatalog(provider)
    private val trace = object : RunTrace {
        override suspend fun emit(e: HarnessEvent) {
            events += e
        }
        override suspend fun begin(name: StepName, where: Where, tool: String) = object : RunStep {
            override suspend fun finish(result: String) = Unit
            override suspend fun fail(reason: String) = Unit
        }
    }

    private fun request(n: Int = 1) = AgentRequest(
        "one-message",
        ContextInput(
            AgentLane.L2,
            PreparedInput("Why food?", Language.EN, emptyList(), LocalDate.now(clock)),
            AgentUserCard("plain", plan = "free", monthsUsing = 1),
            clock.zone,
            emptyList(),
            catalog.descriptors,
            ledger = empty,
            budget = TurnBudget(0, 0, 0, 0, false),
        ),
        (1..n).map { LoopGoal("g$it", it, "Question $it") },
        PrivacyFloor.agentRequest(Identity(), emptyList()),
        template = "Template",
    )
    private fun loop(vararg replies: String?, killOnEnd: Boolean = false): AgentLoop {
        var i = 0
        return AgentLoop(
            catalog, ToolsetSelector(catalog, PolicyEngine { GateDecision.Allowed }), ContextBuilder({ ContextBudget(10000) }),
            AgentModel { id, body ->
                assertEquals("one-message", id)
                bodies += body
                if (killOnEnd && i == replies.size) throw CancellationException("process stopped")
                replies.getOrNull(i++)
            },
            LedgerStore(dir.root, kotlinx.coroutines.Dispatchers.Unconfined), AppLockState { false }, clock, { LoopLimits.from(it) }, { false }, { null },
        )
    }
    private fun tools(vararg ids: String) = """{"action":"tools","note":"Checking","tools":[${ids.joinToString { """{"id":"$it","args":{}}""" }}]}"""
    private fun answer(vararg goals: String, text: String = "Done") =
        """{"action":"answer","note":"","answer":{"text":"$text","covers":[${goals.joinToString { "\"" + it + "\"" }}]}}"""
    private fun layer(index: Int, name: String) = bodies[index].getValue("layers").jsonObject.getValue(name).toString()

    @Test fun sectionsStayInQuestionOrderAndRejectForeignGoals() = runTest {
        val wrong = """{"action":"answer","note":"","answer":{"text":"Done","covers":["g1","g2"],"sections":[{"goal":"unknown","text":"Travel"}]}}"""
        val right = """{"action":"answer","note":"","answer":{"text":"Done","covers":["g1","g2"],
            "sections":[{"goal":"g2","text":"Travel","followups":["Show trips"]},{"goal":"g1","text":"Food"}]}}"""
        loop(wrong, right).run(request(2), trace)
        val out = events.filterIsInstance<HarnessEvent.Replied>().single().sections
        assertEquals(listOf("Food", "Travel"), out.map { it.text })
        assertEquals(listOf("Show trips"), out.last().followups)
    }

    @Test fun rejectingFinishedPlaybookReopensWithSameIdAndRetainsFacts() = runTest {
        val runner = loop(tools("read"), answer("g1"), answer("g1", text = "Travel"))
        val initial = request()
        runner.run(initial, trace)
        runner.run(initial.copy(context = initial.context.copy(lane = AgentLane.L3)), trace, reopen = true)
        assertEquals(3, bodies.size)
        assertTrue("read" in layer(2, "C7"))
        assertEquals("Travel", events.filterIsInstance<HarnessEvent.Replied>().last().text)
    }

    @Test fun al05LastAnswerFactsAreAvailableOnlyInTheirConversationAndAccount() = runTest {
        val runner = loop(tools("read"), answer("g1"))
        val initial = request().let { it.copy(owner = "owner", context = it.context.copy(currentMessageId = "message")) }
        runner.run(initial, trace)
        val next = PrivacyFloor.agentRequest(Identity(), emptyList())
        assertEquals(null, runner.previousResult(initial.id, "other", setOf("message"), next))
        assertEquals(null, runner.previousResult(initial.id, "owner", emptySet(), next))
        assertTrue(runner.previousResult(initial.id, "owner", setOf("message"), next) != null)
        assertEquals(Held.Amount(Money(62950)), next.resolve("{r1.total}"))
    }

    @Test fun investigateInThreeTurnsAndReuseTheOriginalResult() = runTest {
        val result = loop(tools("read"), tools("read"), answer("g1", text = "Spent {r1.total}")).run(request(), trace)
        assertEquals(1, executions)
        assertTrue("Reuse r1" in layer(2, "C7"))
        assertTrue("629" in assertIs<LoopOutcome.Reply>(result).text)
        assertTrue("\"final\":true" in layer(2, "C11"))
    }

    @Test fun threeParallelReadsAndOneRewriteAfterInvalidJson() = runTest {
        loop("?", tools("read", "other", "third"), answer("g1")).run(request(), trace)
        assertEquals(3, peak)
        assertTrue("r1.total" in layer(2, "C9") && "r3.total" in layer(2, "C9"))
        assertEquals(3, bodies.size)
        assertTrue("Invalid turn JSON" in layer(1, "C7"))
    }

    @Test fun invalidTwiceFallsBackWithoutExecuting() = runTest {
        val reply = assertIs<LoopOutcome.Reply>(loop(tools("export_data"), "bad").run(request(), trace))
        assertTrue("Template" in reply.text)
        assertEquals(0, executions)
        assertEquals(2, bodies.size)
    }

    @Test fun lostCloudUsesTemplateAndLookBeforeAskUsesTheDefaultPeriod() = runTest {
        val ask = """{"kind":"which_period","text":"When?",
          "options":[{"label":"This","value":"this"},{"label":"Last","value":"last"}],"why_user_only":"ambiguous","looked_at":[]}"""
        val result = loop("""{"action":"ask","note":"","ask":$ask}""", null).run(request(), trace)
        assertTrue("answered from your data" in layer(1, "C7"))
        assertTrue(events.contains(HarnessEvent.Reasoning("Found it in your data", onPhone = true)))
        assertTrue("Template" in assertIs<LoopOutcome.Reply>(result).text)
    }

    @Test fun wrongPlaybookSwitchesOnceWithExistingSteps() = runTest {
        val stop = """{"action":"stop","note":"","stop":{"reason":"wrong_playbook","goal":"Investigate"}}"""
        loop(tools("read"), stop, answer("g1")).run(request(), trace)
        assertEquals("\"L3\"", bodies.last()["lane"].toString())
        assertTrue("r1.total" in layer(2, "C7"))
    }

    @Test fun fiveQuestionsShareOneLedgerAndTwoAskNowChips() = runTest {
        val reply = assertIs<LoopOutcome.Reply>(loop(answer("g1", "g2", "g3")).run(request(5), trace))
        assertEquals(2, reply.chips.count { it.label.startsWith("Ask now") })
        assertTrue("\"limit\":5" in layer(0, "C11"))
        assertFalse("Question 4" in layer(0, "C7"))
    }

    @Test fun twoQuestionsGetCoverageTurnAndPartialFinal() = runTest {
        val a = answer("g1")
        val reply = assertIs<LoopOutcome.Reply>(loop(a, a, a, a).run(request(2), trace))
        assertTrue("g2 not covered" in layer(1, "C7"))
        assertTrue("Couldn’t cover: Question 2" in reply.text)
    }

    @Test fun resumeAfterKillRestoresCompletedStepsAndMoneyReferences() = runTest {
        try {
            loop(tools("read"), killOnEnd = true).run(request(), trace)
            error("expected interruption")
        } catch (_: CancellationException) { }
        val reply = assertIs<LoopOutcome.Reply>(loop(answer("g1", text = "Spent {r1.total}")).run(request(), trace))
        assertEquals(1, executions)
        assertTrue("629" in reply.text)
        assertTrue("\"turn\":2" in layer(bodies.lastIndex, "C11"))
    }

    @Test fun onlyTheCurrentAnswerCountsForCoverage() = runTest {
        val r = loop(answer("g1"), answer("g2")).run(request(2), trace)
        assertEquals(2, bodies.size)
        assertTrue("\"final\":true" in layer(1, "C11"))
        assertTrue("Couldn’t cover: Question 1" in assertIs<LoopOutcome.Reply>(r).text)
    }

    @Test fun simpleSegmentIsDoneBeforeTheFirstCloudTurn() = runTest {
        val r = request(2)
        val goals = listOf(r.goals.first().copy(simple = read), r.goals.last())
        loop(answer("g2", text = "The total is {r1.total}")).run(r.copy(goals = goals), trace)
        assertEquals(1, executions)
        assertTrue("r1.total" in layer(0, "C7"))
        assertTrue("\"limit\":3" in layer(0, "C11"))
    }

    @Test fun userOnlyAskIsCheckpointedAndTheReplyContinuesTheSameLedger() = runTest {
        val ask = """{"action":"ask","note":"","ask":{"kind":"future_plan","text":"Going ahead?",
            "options":[{"label":"Yes","value":"yes"},{"label":"No","value":"no"}],"why_user_only":"future choice","looked_at":["S"]}}"""
        assertIs<LoopOutcome.Ask>(loop(ask).run(request(), trace))
        assertIs<LoopOutcome.Ask>(loop().run(request(), trace))
        val result = loop(answer("g1")).run(request(), trace, "Yes")
        assertIs<LoopOutcome.Reply>(result)
        assertEquals(2, bodies.size)
        assertTrue("User answered: Yes" in layer(1, "C7"))
    }

    @Test fun validateMoneyReferencesAndRejectUnknownRefsAndInventedNotes() {
        val r = request()
        val validator = TurnValidator(r.context, r.privacy)
        val ref = r.privacy.ref("r1.amount", Money(87000), true)
        fun proposal(value: String) = app.pennypulse.core.ai.context.TurnAction.Propose(
            "set_budget",
            JsonObject(mapOf("amount" to kotlinx.serialization.json.JsonPrimitive(value))),
            "Requested",
        )
        val fields = ProposalFields(setOf("amount"), setOf("amount"))
        assertTrue(validator.proposal(proposal(ref), fields))
        assertFalse(validator.proposal(proposal("870"), fields))
        assertFalse(validator.proposal(proposal("{r2.unknown}"), fields))
        assertEquals(null, validator.note("Checking 70 items"))
        assertEquals(null, validator.note("Checking {P6}"))
        assertEquals("Checking", validator.note("Checking"))
        assertEquals("{S.profile_income}", validator.lookup("income_amount", Money(87000)))
        assertEquals(null, validator.lookup("income_amount", null))
    }

    @Test fun planRevisionsAreAtomicAndBounded() {
        val ledger = TaskLedger(request().goals.toMutableList(), mutableListOf(), LoopLimits.from("free"))
        repeat(3) { ledger.append(read) }
        ledger.change("r1") { it.copy(status = "done") }
        val add = PlanStep("other", empty, "look")
        val valid = TurnPlanUpdate(listOf(add), listOf(PlanSkip("r2", "duplicate")), listOf(PlanReplace("r3", add)), null)
        assertFalse(ledger.revise(valid.copy(skip = listOf(PlanSkip("r1", "undo")))) { true })
        assertTrue(ledger.revise(valid) { true })
        assertEquals(listOf("done", "skipped", "pending", "pending"), ledger.plan.map { it.status })
        assertEquals("other", ledger.plan[2].call.id)
        assertFalse(ledger.revise(valid.copy(skip = emptyList(), replace = emptyList())) { true })
    }
}
