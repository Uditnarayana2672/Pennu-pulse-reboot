package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.review.Proposal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class PlaybookRunnerTest : PlaybookReplayFixture() {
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
        assertEquals(HarnessEvent.Proposed(listOf("batch-1"), 2, joined = false), events.filterIsInstance<HarnessEvent.Proposed>().single())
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
