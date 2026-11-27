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
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** Part D end to end with a fake model: slots, opening steps, the loop with the playbook card, and proposals as review rows. */
abstract class PlaybookReplayFixture {
    @get:Rule val dir = TemporaryFolder()
    private val empty = JsonObject(emptyMap())

    /** Wall time the test moves on (understanding, a slow model). The loop's deadline reads this clock; its timeout uses test time. */
    protected var elapsedMs = 0L

    /** How long the fake model takes to answer a turn, in test time. */
    protected var modelDelayMs = 0L
    private val clock = object : Clock() {
        private val start = Instant.parse("2026-11-25T08:00:00Z")

        override fun getZone() = ZoneOffset.UTC

        override fun withZone(zone: java.time.ZoneId?) = this

        override fun instant(): Instant = start.plusMillis(elapsedMs)
    }
    protected val playbooks = (ConfigPayloadParser.parse(File("../../../config/source/test.json").readBytes()) as PennyResult.Ok).value.playbooks.let {
        (it as JsonArray).map { e -> FormatJson.decodeFromJsonElement(PlaybookFile.serializer(), e) }.associateBy { f -> f.id }
    }
    protected val calls = mutableListOf<Pair<String, JsonObject>>()
    private var active = 0
    protected var peak = 0
    protected val bodies = mutableListOf<JsonObject>()
    protected val events = mutableListOf<HarnessEvent>()
    protected val proposed = mutableListOf<List<Proposal>>()
    protected var locked = false
    protected var modelCalls = 0

    private val toolNames = mapOf(
        "budget_pace" to listOf("period", "category", "only"),
        "query_ledger" to listOf("category", "period", "measure", "group_by", "top"),
        "compare_months" to listOf("period_a", "period_b", "category"),
        "category_trend" to listOf("category", "months"),
        "safe_to_spend" to listOf("amount"),
        "savings_this_month" to listOf("period"),
        "streak_status" to emptyList(),
        "top_categories" to listOf("period", "count"),
        "no_spend_days" to listOf("period"),
        "get_budget_status" to listOf("period", "category"),
        "spending_by_day" to listOf("period"),
        "budget_basis" to listOf("basis", "target_period"),
        "recurring_detector" to emptyList(),
        "suggest_limits" to listOf("strategy"),
    )
    protected var recordedFacts = false
    private val fixtureAmounts = mapOf(
        "safe_to_spend" to ("left_today" to 86000L),
        "savings_this_month" to ("saved" to 125000L),
        "compare_months" to ("change" to 22500L),
        "query_ledger" to ("total" to 349000L),
        "suggest_limits" to ("row1.limit" to 300000L),
        "top_categories" to ("row1.spent" to 210000L),
        "spending_by_day" to ("average_per_day" to 17500L),
        "get_budget_status" to ("row1.left" to 77500L),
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
            // As strict as AppActionProvider: an argument the card does not take fails the step (P17 part A, budget_tight `only`).
            args.keys.firstOrNull { it !in toolNames[tool].orEmpty() }?.let {
                return PennyResult.Err(app.pennypulse.domain.result.PennyError.Validation(mapOf(it to "invalid_tool_argument")))
            }
            active++
            peak = maxOf(peak, active)
            delay(5)
            active--
            if (recordedFacts) {
                val field = fixtureAmounts[tool]
                val ref = field?.let { "$resultId.${it.first}" }
                val fact = when {
                    ref != null -> "$tool {$ref}"
                    tool == "budget_pace" -> "Food is over pace"
                    else -> "$tool checked"
                }
                val refs = if (ref == null || field == null) emptyMap() else mapOf(ref to Held.Amount(Money(field.second)))
                return PennyResult.Ok(ToolResult(resultId, listOf(fact), empty, refs))
            }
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
    protected val trace = object : RunTrace {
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

    protected fun runner(vararg replies: String?, resolver: SlotResolver = SlotResolver.NONE): PlaybookRunner {
        val loop = replayLoop(*replies)
        return PlaybookRunner(catalog, selector, loop, desk, IdGenerator { "row-${n++}" }, resolver, periods, Texts(), AppLockState { locked })
    }

    protected fun replayLoop(vararg replies: String?): AgentLoop {
        var i = 0
        return AgentLoop(
            catalog, selector, ContextBuilder({ ContextBudget(10_000) }),
            AgentModel { _, body ->
                modelCalls++
                bodies += body
                if (modelDelayMs > 0) {
                    delay(modelDelayMs)
                    elapsedMs += modelDelayMs
                }
                replies.getOrNull(i++)
            },
            LedgerStore(dir.root, kotlinx.coroutines.Dispatchers.Unconfined), AppLockState { locked }, clock, { LoopLimits.from(it) },
            { it == "set_budget" || it == "copy_budgets_from_last_month" }, { null },
        )
    }

    protected fun request(text: String = "Why food?", slots: Map<String, String> = emptyMap()): PlaybookRequest {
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

    protected fun answer(text: String = "Done") = """{"action":"answer","note":"","answer":{"text":"$text","covers":["g1"]}}"""

    protected fun rows(vararg rows: String) =
        """{"action":"propose","note":"","propose":{"action":"set_budget","rows":[${rows.joinToString()}],"why":"Kept rent, trimmed Food."}}"""
}
