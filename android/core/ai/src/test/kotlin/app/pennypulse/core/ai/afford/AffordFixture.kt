package app.pennypulse.core.ai.afford

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.affordability.AffordCheckAction
import app.pennypulse.core.actions.affordability.AffordHabits
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.actions.affordability.AffordScenarioAction
import app.pennypulse.core.actions.affordability.CutPlanAction
import app.pennypulse.core.actions.affordability.EmiEnvelopeAction
import app.pennypulse.core.actions.affordability.OfferCheckAction
import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.core.ai.context.AgentUserCard
import app.pennypulse.core.ai.context.ContextBudget
import app.pennypulse.core.ai.context.ContextBuilder
import app.pennypulse.core.ai.context.ContextInput
import app.pennypulse.core.ai.context.TurnBudget
import app.pennypulse.core.ai.harness.ContentTemplates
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
import app.pennypulse.core.ai.playbook.PlaybookRequest
import app.pennypulse.core.ai.playbook.PlaybookRunner
import app.pennypulse.core.ai.playbook.SlotResolver
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.tools.AppActionProvider
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.domain.affordability.AccountFact
import app.pennypulse.domain.affordability.AccountKind
import app.pennypulse.domain.affordability.AffordFacts
import app.pennypulse.domain.affordability.AffordRules
import app.pennypulse.domain.affordability.BudgetPeriodFact
import app.pennypulse.domain.affordability.CategoryFact
import app.pennypulse.domain.affordability.HistoryEntry
import app.pennypulse.domain.affordability.IncomeFacts
import app.pennypulse.domain.affordability.LimitLine
import app.pennypulse.domain.ai.AmountCandidate
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.formats.ContentParser
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.PlaybookFile
import app.pennypulse.formats.Playbooks
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/**
 * LLD 24 §7.8 through the real playbook runner with a fake model: the question stops at the dialogue's ask, the reply goes back into the same
 * run, and the answer is the phone's own (no model call). "Can I buy a bike on EMI?" is asked once and ends in the EMI envelope.
 */
abstract class AffordFixture {
    @get:Rule val dir = TemporaryFolder()
    protected val today = LocalDate.of(2026, 12, 3)
    protected val zone = ZoneId.of("Asia/Kolkata")
    protected val clock = Clock.fixed(today.atStartOfDay(zone).toInstant(), zone)
    protected val december = PeriodSpan("p-dec", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
    protected val past = listOf(
        PeriodSpan("p-nov", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)),
        PeriodSpan("p-oct", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
    )
    protected var balance = 3_800_000L

    protected fun facts() = AffordFacts(
        today = today,
        accounts = listOf(AccountFact("bank", "Bank", AccountKind.BANK, balance, today.minusDays(2))),
        pending = emptyList(),
        categories = listOf(CategoryFact("rent", "Rent", Bucket.NEEDS, 1, spentCurrent = 1_500_000L), CategoryFact("living", "Living", Bucket.NEEDS, 2)),
        periods = listOf(BudgetPeriodFact(december, 8_500_000L, listOf(LimitLine("rent", 1_500_000L), LimitLine("living", 1_400_000L)))),
        pastPeriods = past,
        history = past.flatMap { p -> (0 until 4).map { HistoryEntry("living", p.startsOn.plusDays(it * 6L), 550_000L) } },
        income = IncomeFacts(8_500_000L, 1, 8_500_000L, today.minusDays(2)),
        savedCushion = 1_500_000L,
        dataDepthDays = 120,
    )

    protected val reader = object : LedgerReader {
        override suspend fun history() = LedgerHistory(listOf(december), today.minusDays(120))

        override suspend fun entries(from: LocalDate, to: LocalDate) = emptyList<LedgerEntry>()

        override suspend fun entry(id: String): LedgerEntry? = null
    }
    protected val runner = AffordRunner({ PennyResult.Ok(facts()) }, { AffordRules() }, { BehaviourRules() }, AffordHabits.NONE, clock)
    protected val policy = PolicyEngine { GateDecision.Allowed }
    protected val actions = SetActionCatalog(
        setOf(AffordCheckAction(runner), AffordScenarioAction(runner), EmiEnvelopeAction(runner), OfferCheckAction(runner), CutPlanAction(runner)),
    )
    protected val catalog = ToolCatalog(AppActionProvider(actions, ActionExecutor(actions, policy) { _, _, _ -> error("No writes") }, reader, policy))
    protected val library = ContentParser.parseText(File("../../app/src/main/assets/content/bundled.json").readText())
    protected val texts = Texts(ContentTemplates(ContentSource { library }))
    protected val file = (
        app.pennypulse.formats.ConfigPayloadParser.parse(
            File("../../../config/source/test.json").readBytes(),
        ) as PennyResult.Ok
        ).value.playbooks
        .let { (it as JsonArray).map { e -> FormatJson.decodeFromJsonElement(PlaybookFile.serializer(), e) } }
        .single { it.id == "afford_purchase" }
    protected val phoneOnly = file.copy(agent = file.agent.copy(mode = Playbooks.MODE_NONE))

    protected val events = mutableListOf<HarnessEvent>()
    protected val proposed = mutableListOf<Proposal>()
    protected var modelCalls = 0
    protected val steps = mutableListOf<String>()
    protected val trace = object : RunTrace {
        override suspend fun emit(e: HarnessEvent) {
            events += e
        }

        override suspend fun begin(name: StepName, where: Where, tool: String): RunStep {
            steps += tool
            return object : RunStep {
                override suspend fun finish(result: String) {
                    steps += "$tool=$result"
                }

                override suspend fun fail(reason: String) = Unit
            }
        }
    }
    protected val desk = object : ProposalDesk {
        override suspend fun propose(transcript: String, rows: List<Proposal>, intoBatch: String?): List<String> {
            proposed += rows
            return listOf("batch-1")
        }

        override suspend fun batch(batchId: String): ProposalBatch? = null

        override suspend fun update(batchId: String, row: Proposal) = Unit

        override suspend fun remove(batchId: String, rowId: String) = Unit
    }
    protected val periods = object : PeriodNavigator {
        override suspend fun prepareCurrent() = "current"

        override suspend fun previousPeriodId(fromId: String): String? = null

        override suspend fun nextPeriodId(fromId: String) = "next"
    }
    protected val selector = ToolsetSelector(catalog, policy)
    protected val loop by lazy {
        AgentLoop(
            catalog, selector, ContextBuilder({ ContextBudget(10_000) }),
            AgentModel { _, _ ->
                modelCalls++
                null
            },
            LedgerStore(dir.root, kotlinx.coroutines.Dispatchers.Unconfined), AppLockState { false }, clock, { LoopLimits.from(it) }, { false }, { null },
        )
    }
    protected open val writer: AffordWriter? = null
    protected val dialogue = AffordDialogue({ AffordRules() })
    protected val play by lazy {
        PlaybookRunner(catalog, selector, loop, desk, IdGenerator { "row-1" }, SlotResolver.NONE, periods, texts, AppLockState { false }, dialogue, writer)
    }

    protected fun request(
        case: app.pennypulse.domain.affordability.AffordCase? = null,
        tellMore: Boolean = false,
        since: Long? = null,
        offered: Boolean = true,
    ): PlaybookRequest {
        val text = "can I buy a bike for 90000 on EMI"
        val question = PreparedInput(
            text,
            Language.EN,
            emptyList(),
            today,
            amounts = listOf(AmountCandidate("a1", Money(9_000_000L), 0..0)),
        )
        val context = ContextInput(
            AgentLane.L2,
            question,
            AgentUserCard("plain", plan = "free", monthsUsing = 1),
            emptyList(),
            catalog.descriptors,
            ledger = JsonObject(emptyMap()),
            budget = TurnBudget(0, 0, 0, 0, false),
        )
        return PlaybookRequest(
            "one-message",
            context,
            PrivacyFloor.agentRequest(Identity(), emptyList()),
            listOf(LoopGoal("g1", 1, text)),
            mapOf("amount" to "a1", "emi" to "only", "item_kind" to "two_wheeler"),
            afford = case,
            tellMore = tellMore,
            tellMoreOffered = offered,
            sinceVersion = since,
        )
    }
}
