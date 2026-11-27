package app.pennypulse.core.ai.context

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.analysis.RankedCategory
import app.pennypulse.core.actions.behaviour.BehaviourLoader
import app.pennypulse.core.actions.behaviour.DiagnoseSpendingAction
import app.pennypulse.core.actions.behaviour.ProfileCache
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.CategoryPace
import app.pennypulse.core.actions.budget.SafeToSpendReport
import app.pennypulse.core.actions.budget.SpendBand
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.tools.AppActionProvider
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.ConfigPayloadParser
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.PlaybookFile
import java.io.File
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * P17 part F: the shipped `diagnose_spending` turn fits every plan's shipped context budgets, with a full money snapshot. A turn
 * that doesn't fit is silently never sent, and the user only ever sees the phone's own answer.
 */
class DiagnoseContextBudgetTest {
    private val payload = (ConfigPayloadParser.parse(File("../../../config/source/test.json").readBytes()) as PennyResult.Ok).value
    private val file = (payload.playbooks as JsonArray).map { FormatJson.decodeFromJsonElement(PlaybookFile.serializer(), it) }
        .single { it.id == "diagnose_spending" }
    private val today = LocalDate.parse("2026-11-24")
    private val names = listOf("Food", "Rent & Housing", "EMI & Loans", "Transport", "Shopping", "Groceries", "Entertainment", "Bills & Utilities")

    private val snapshot = SnapshotFacts(
        Instant.EPOCH, PeriodSpan("p", today.withDayOfMonth(1), today.withDayOfMonth(30)), null, null, 1_200, null,
        SafeToSpendReport(Money(100), Money(100), Money(100), Money(100), SpendBand.WITHIN_TODAY),
        BudgetPaceReport(Percent(800), names.map { CategoryPace(it, BudgetStatus.Breached, Percent(1_100)) }),
        2, names.take(5).map { RankedCategory(it, Money(500_000), 2_000) }, emptyList(), null, 0, 3,
        SpendingHabits(null, names.take(3), names.takeLast(2), 22, 24, today.withDayOfMonth(30)),
    )

    /** The real cards of the skills the turn offers, from the real provider. */
    private fun catalog(): ToolCatalog {
        val loader = BehaviourLoader(port(), port(), port(), port(), port(), ProfileCache { 0 }, Clock.systemUTC())
        val actions = SetActionCatalog(setOf(DiagnoseSpendingAction(loader)))
        val policy = PolicyEngine { GateDecision.Allowed }
        return ToolCatalog(AppActionProvider(actions, ActionExecutor(actions, policy) { _, _, _ -> error("No writes") }, port(), policy))
    }

    private inline fun <reified T : Any> port(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> error("Unexpected read") } as T

    private fun build(plan: String): PennyResult<AgentContext> {
        val card = buildJsonObject {
            put("id", file.id)
            put("goal", file.goal)
            put("returns", file.returns)
            put("mode", file.agent.mode)
            put("guidance", file.agent.guidance)
            put("max_words", file.answer.maxWords)
            put("slots", JsonObject(emptyMap<String, JsonPrimitive>()))
        }
        val question = PreparedInput(
            "Where did I overspend this month apart from EMI, why, and will I make it to month end?",
            Language.EN,
            emptyList(),
            today,
            categories = names.map { CategoryOption(it.lowercase(), it, false) },
        )
        val tools = file.open.map { it.action } + file.agent.extraTools
        val offered = tools.map { checkNotNull(catalog().find(it)) }
        val input = ContextInput(
            AgentLane.L2, question, AgentUserCard("plain", plan = plan, monthsUsing = 4), ZoneOffset.UTC,
            listOf("Records: find entries and totals", "Budgets: limits and pace", "Analysis: compare periods and trends"),
            offered, playbookTools = tools.toSet(), playbook = card, snapshot = snapshot, ledger = JsonObject(emptyMap()),
            budget = TurnBudget(1, 3, 0, 0, false), includeToolIds = true,
        )
        return ContextBuilder({ ContextBudget.from(payload, it) }).build(input, PrivacyFloor.agentRequest(Identity(), emptyList()))
    }

    @Test fun theDiagnoseTurnFitsEveryPlan() {
        assertEquals(listOf("diagnose_spending"), file.open.map { it.action } + file.agent.extraTools)
        for (plan in listOf("free", "pro", "max")) {
            val built = assertIs<PennyResult.Ok<AgentContext>>(build(plan), "$plan: ${build(plan)}")
            assertTrue(built.value.estimate <= ContextBudget.from(payload, plan).input)
        }
    }
}
