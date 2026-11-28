package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import app.pennypulse.formats.ConfigPayloadParser
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.Playbooks
import app.pennypulse.formats.WorkflowFile
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class PlaybookRunnerTest : PlaybookReplayFixture() {
    private val v1 = (ConfigPayloadParser.parse(File("../../../config/source/test.json").readBytes()) as PennyResult.Ok).value.workflows.let {
        (it as JsonArray).map { e -> FormatJson.decodeFromJsonElement(WorkflowFile.serializer(), e) }.associateBy { f -> f.id }
    }

    /** 25 Nov: budget_tight → "Tell me more" → "Could not check budget_pace". The converted step now runs; the answer keeps its read. */
    @Test fun budgetTightTellMeMoreRunsTheOverPaceStep() = runTest {
        val tight = Playbooks.fromV1(v1.getValue("budget_tight"))
        val more = tight.copy(agent = tight.agent.copy(mode = Playbooks.MODE_EXPLAIN))
        val outcome = runner(answer("Food is running ahead")).run(more, request("Tell me more"), trace)
        assertEquals(PlaybookOutcome.Done, outcome)
        assertEquals(JsonPrimitive("over_pace"), calls.single().second["only"])
        val text = events.filterIsInstance<HarnessEvent.Replied>().last().text
        assertFalse("Could not check" in text, text)
        assertEquals("Food is running ahead", text)
    }

    /** SB3 / LLD 23 §11.1: the loop times out after the opening reads succeeded. The reply is those reads, never only "couldn't finish". */
    @Test fun aTimeoutAfterASuccessfulReadShowsTheRead() = runTest {
        modelDelayMs = 60_000
        runner(answer("too late")).run(playbooks.getValue("overspend_why"), request(slots = mapOf("category" to "food")), trace)
        val text = events.filterIsInstance<HarnessEvent.Replied>().last().text
        assertTrue("budget_pace done" in text && "query_ledger done" in text, text)
        assertFalse("couldn’t finish" in text, text)
        assertFalse("too late" in text)
    }

    /** Decision 11: the Free 20 s counts loop time only. Seconds already spent understanding the message do not shorten the loop. */
    @Test fun theLoopClockStartsAfterUnderstanding() = runTest {
        elapsedMs = 15_000 // the understand call took 15 s before the playbook started
        modelDelayMs = 10_000 // the first turn takes 10 s: 25 s since the message, 10 s of loop time
        runner(answer("Food ran over")).run(playbooks.getValue("overspend_why"), request(slots = mapOf("category" to "food")), trace)
        assertEquals("Food ran over", events.filterIsInstance<HarnessEvent.Replied>().last().text)
    }

    @Test fun overspendWhyRunsItsThreeOpeningStepsTogetherThenTheLoopAnswersWithThePlaybookCard() = runTest {
        val file = playbooks.getValue("overspend_why")
        val outcome = runner(answer("Food ran over")).run(file, request(slots = mapOf("category" to "food")), trace)
        assertEquals(PlaybookOutcome.Done, outcome)
        assertEquals(listOf("budget_pace", "query_ledger", "compare_months"), calls.map { it.first })
        assertTrue(peak > 1, "independent opening steps run together")
        val args = calls.first { it.first == "query_ledger" }.second
        assertEquals(JsonArray(listOf(JsonPrimitive("food"))), args["category"])
        assertEquals(JsonPrimitive(5), args["top"])
        assertEquals(JsonPrimitive("this"), args["period"])
        val c5 = bodies.single().getValue("layers").jsonObject.getValue("C5").toString()
        assertTrue("overspend_why" in c5 && "Find the cause" in c5)
        assertTrue("\"status\":\"done\"" in bodies.single().getValue("layers").jsonObject.getValue("C7").toString())
        assertEquals("Food ran over", events.filterIsInstance<HarnessEvent.Replied>().last().text)
    }

    @Test fun aSlotResolverFillsTheCategoryBeforeAnyAsk() = runTest {
        val file = playbooks.getValue("overspend_why")
        val resolver = SlotResolver { name, _ -> if (name == "over_pace_categories") "fun" else null }
        runner(answer(), resolver = resolver).run(file, request(), trace)
        assertEquals(JsonArray(listOf(JsonPrimitive("fun"))), calls.first { it.first == "query_ledger" }.second["category"])
    }

    @Test fun aRequiredSlotNoResolverCanFillIsHandedBackToBeAsked() = runTest {
        val file = playbooks.getValue("overspend_why")
        val outcome = runner().run(file, request(), trace)
        assertEquals("ASK_WHICH_CATEGORY", assertIs<PlaybookOutcome.NeedsSlot>(outcome).slot.ask)
        assertEquals(emptyList(), calls)
        assertEquals(0, modelCalls)
    }

    @Test fun planBudgetRowsAreFilledOnThePhoneFromRefsForTheNextPeriod() = runTest {
        val file = playbooks.getValue("plan_budget")
        val proposal = rows(
            """{"category":"food","amount":"{r1.limit}"}""",
            """{"category":"fun","amount":"{r1.limit}"}""",
            """{"category":"gone","amount":"{r1.limit}"}""",
            """{"category":"pay","amount":"{r1.limit}"}""",
            """{"category":"fun","amount":"{r1.zero}"}""",
        )
        val outcome = runner(proposal).run(file, request("Set my budget for next month"), trace)
        assertEquals(2, assertIs<PlaybookOutcome.Proposed>(outcome).rows)
        val limits = proposed.single().filterIsInstance<Proposal.SetLimit>()
        assertEquals(listOf("food", "fun"), limits.map { it.categoryId })
        assertTrue(limits.all { it.amount == Money(300_000) && it.periodId == "next" })
        assertEquals(listOf("budget_basis", "get_budget_status", "recurring_detector"), calls.map { it.first })
        assertEquals(JsonPrimitive("next"), calls.first().second["target_period"])
        val text = events.filterIsInstance<HarnessEvent.Replied>().last().text
        assertTrue(text.startsWith("Kept rent, trimmed Food.") && text.endsWith("Edit any row before saving."), text)
        assertEquals(
            HarnessEvent.Proposed(listOf("batch-1"), 2, joined = false, advisedBy = "plan_budget"),
            events.filterIsInstance<HarnessEvent.Proposed>().single(),
        )
    }

    @Test fun aProposalWithALiteralAmountIsRefusedTwiceAndOnlyTheFreeCopyReachesTheForm() = runTest {
        val file = playbooks.getValue("plan_budget")
        val bad = rows("""{"category":"food","amount":"8000"}""")
        runner(bad, bad).run(file, request(), trace)
        assertTrue(proposed.flatten().none { it is Proposal.SetLimit }, "no row was built from a number the model wrote")
        assertEquals(listOf<Proposal>(Proposal.CopyBudgets("row-0", periodId = "next")), proposed.flatten())
    }

    @Test fun bg10WithNoCloudAnswerPlanBudgetPutsCopyLastMonthInTheFormForFree() = runTest {
        val file = playbooks.getValue("plan_budget")
        val outcome = runner(null).run(file, request("Plan my budget"), trace)
        assertEquals(1, assertIs<PlaybookOutcome.Proposed>(outcome).rows)
        val copy = proposed.single().single()
        assertEquals(Proposal.CopyBudgets("row-0", periodId = "next"), copy)
        val text = events.filterIsInstance<HarnessEvent.Replied>().last().text
        assertTrue("Copy last month's budget?" in text, text)
    }

    @Test fun aPlaybookWithNoAgentAnswersFromItsTemplateAndFactsWithoutTheModel() = runTest {
        val file = playbooks.getValue("budget_health").let { it.copy(agent = it.agent.copy(mode = "none")) }
        assertEquals(PlaybookOutcome.Done, runner().run(file, request(), trace))
        assertEquals(0, modelCalls)
        assertTrue("budget_pace done" in events.filterIsInstance<HarnessEvent.Replied>().last().text)
    }

    @Test fun anExplainPlaybookCannotAddMoreReadsThanItsExtraStepBudget() = runTest {
        val file = playbooks.getValue("compare_last_month") // maxExtraSteps 2, one opening step
        val ids = listOf("query_ledger", "category_trend", "safe_to_spend")
        val twice = """{"action":"tools","note":"","tools":[${ids.joinToString { """{"id":"$it","args":{}}""" }}]}"""
        runner(twice, twice, answer()).run(file, request("Compare"), trace)
        assertTrue(calls.size <= 1 + 2, "opening step plus at most two extra reads, got ${calls.map { it.first }}")
    }

    @Test fun aLockedAppRunsNothing() = runTest {
        locked = true
        assertEquals(PlaybookOutcome.Locked, runner().run(playbooks.getValue("budget_health"), request(), trace))
        assertEquals(emptyList(), calls)
        assertEquals(0, modelCalls)
    }
}
