package app.pennypulse.core.ai.playbook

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
import app.pennypulse.core.ai.context.TurnBudget
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.ProposalDesk
import app.pennypulse.core.ai.harness.RunStep
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.loop.AgentLoop
import app.pennypulse.core.ai.loop.AgentModel
import app.pennypulse.core.ai.loop.LedgerStore
import app.pennypulse.core.ai.loop.LoopGoal
import app.pennypulse.core.ai.loop.LoopLimits
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.tools.ToolArgument
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolDescriptor
import app.pennypulse.core.ai.tools.ToolInput
import app.pennypulse.core.ai.tools.ToolProvider
import app.pennypulse.core.ai.tools.ToolResult
import app.pennypulse.core.ai.tools.ToolReturns
import app.pennypulse.core.ai.tools.Toolset
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.formats.ConfigPayloadParser
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.PlaybookFile
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** Part D end to end with a fake model: slots, opening steps, the loop with the playbook card, and proposals as review rows. */
class PlaybookRunnerTest {
    @get:Rule val dir = TemporaryFolder()
    private val empty = JsonObject(emptyMap())
    private val clock = Clock.fixed(Instant.parse("2026-11-25T08:00:00Z"), ZoneOffset.UTC)
    private val playbooks = (ConfigPayloadParser.parse(File("../../../config/source/test.json").readBytes()) as PennyResult.Ok).value.playbooks.let {
        (it as JsonArray).map { e -> FormatJson.decodeFromJsonElement(PlaybookFile.serializer(), e) }.associateBy { f -> f.id }
    }
    private val calls = mutableListOf<Pair<String, JsonObject>>()
    private var active = 0
    private var peak = 0
    private val bodies = mutableListOf<JsonObject>()
    private val events = mutableListOf<HarnessEvent>()
    private val proposed = mutableListOf<List<Proposal>>()
    private var locked = false
    private var modelCalls = 0

    private val toolNames = mapOf(
        "budget_pace" to listOf("period"),
        "query_ledger" to listOf("category", "period", "measure", "group_by", "top"),
        "compare_months" to listOf("period_a", "period_b", "category"),
        "category_trend" to listOf("category", "months"),
        "safe_to_spend" to listOf("amount"),
        "savings_this_month" to listOf("period"),
        "streak_status" to emptyList(),
        "top_categories" to listOf("period", "count"),
        "no_spend_days" to listOf("period"),
        "get_budget_status" to listOf("period"),
        "spending_by_day" to listOf("period"),
        "budget_basis" to listOf("basis", "target_period"),
        "recurring_detector" to emptyList(),
        "suggest_limits" to listOf("strategy"),
    )
    private val provider = object : ToolProvider {
        override fun descriptors() = toolNames.map { (tool, args) ->
            ToolDescriptor(
                ActionSpec(ActionName(tool), ActionKind.READ, FeatureKey.READS_BASIC, false, emptyList()),
                tool,
                args.map {
                    ToolArgument(
                        it,
                        if (it == "top" || it == "count" || it == "months") {
                            "integer"
                        } else if (it == "category") {
                            "ids"
                        } else {
                            "string"
                        },
                        it,
                    )
                },
                ToolReturns(listOf("Checked $tool"), emptyList(), emptyList(), emptyList(), emptyList(), "No data"),
                Toolset.BUDGETS,
                minAppVersion = "1",
                tags = setOf("budgets"),
            )
        }

        override suspend fun run(tool: String, resultId: String, args: JsonObject, input: ToolInput, locked: Boolean): PennyResult<ToolResult> {
            calls += tool to args
            active++
            peak = maxOf(peak, active)
            delay(5)
            active--
            return PennyResult.Ok(
                ToolResult(
                    resultId,
                    listOf("$tool done"),
                    empty,
                    mapOf("$resultId.limit" to Held.Amount(Money(300_000)), "$resultId.zero" to Held.Amount(Money(0))),
                ),
            )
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
    private val desk = object : ProposalDesk {
        override suspend fun propose(transcript: String, rows: List<Proposal>, intoBatch: String?): List<String> {
            proposed += rows
            return listOf("batch-${proposed.size}")
        }

        override suspend fun batch(batchId: String): ProposalBatch? = null

        override suspend fun update(batchId: String, row: Proposal) = Unit

        override suspend fun remove(batchId: String, rowId: String) = Unit
    }
    private val periods = object : PeriodNavigator {
        override suspend fun prepareCurrent() = "current"

        override suspend fun previousPeriodId(fromId: String): String? = null

        override suspend fun nextPeriodId(fromId: String) = "next"
    }
    private var n = 0
    private val selector = ToolsetSelector(catalog, PolicyEngine { GateDecision.Allowed })

    private fun runner(vararg replies: String?, resolver: SlotResolver = SlotResolver.NONE): PlaybookRunner {
        var i = 0
        val loop = AgentLoop(
            catalog, selector, ContextBuilder({ ContextBudget(10_000) }),
            AgentModel { _, body ->
                modelCalls++
                bodies += body
                replies.getOrNull(i++)
            },
            LedgerStore(dir.root, kotlinx.coroutines.Dispatchers.Unconfined), AppLockState { locked }, clock, { LoopLimits.from(it) },
            { it == "set_budget" || it == "copy_budgets_from_last_month" }, { null },
        )
        return PlaybookRunner(catalog, selector, loop, desk, IdGenerator { "row-${n++}" }, resolver, periods, Texts(), AppLockState { locked })
    }

    private fun request(text: String = "Why food?", slots: Map<String, String> = emptyMap()): PlaybookRequest {
        val question = PreparedInput(
            text,
            Language.EN,
            emptyList(),
            LocalDate.now(clock),
            categories = listOf(CategoryOption("food", "Food", false), CategoryOption("fun", "Fun", false), CategoryOption("pay", "Pay", true)),
        )
        val context = ContextInput(
            AgentLane.L2,
            question,
            AgentUserCard("plain", plan = "free", monthsUsing = 1),
            clock.zone,
            emptyList(),
            catalog.descriptors,
            ledger = empty,
            budget = TurnBudget(0, 0, 0, 0, false),
        )
        return PlaybookRequest("one-message", context, PrivacyFloor.agentRequest(Identity(), emptyList()), listOf(LoopGoal("g1", 1, text)), slots)
    }

    private fun answer(text: String = "Done") = """{"action":"answer","note":"","answer":{"text":"$text","covers":["g1"]}}"""

    private fun rows(vararg rows: String) =
        """{"action":"propose","note":"","propose":{"action":"set_budget","rows":[${rows.joinToString()}],"why":"Kept rent, trimmed Food."}}"""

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
