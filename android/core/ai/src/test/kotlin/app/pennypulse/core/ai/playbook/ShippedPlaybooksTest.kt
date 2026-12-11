package app.pennypulse.core.ai.playbook

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.affordability.AffordCheckAction
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.actions.affordability.AffordScenarioAction
import app.pennypulse.core.actions.affordability.CutPlanAction
import app.pennypulse.core.actions.affordability.EmiEnvelopeAction
import app.pennypulse.core.actions.affordability.OfferCheckAction
import app.pennypulse.core.actions.analysis.CategoryTrendAction
import app.pennypulse.core.actions.analysis.CompareMonthsAction
import app.pennypulse.core.actions.analysis.SavingsThisMonthAction
import app.pennypulse.core.actions.analysis.SpendingByDayAction
import app.pennypulse.core.actions.analysis.TopCategoriesAction
import app.pennypulse.core.actions.behaviour.BehaviourLoader
import app.pennypulse.core.actions.behaviour.DiagnoseSpendingAction
import app.pennypulse.core.actions.behaviour.ProfileCache
import app.pennypulse.core.actions.behaviour.SpendForecastAction
import app.pennypulse.core.actions.budget.BudgetBasisAction
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.GetBudgetStatusAction
import app.pennypulse.core.actions.budget.RecurringDetectorAction
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SuggestLimitsAction
import app.pennypulse.core.actions.records.QueryLedgerAction
import app.pennypulse.core.actions.review.NoSpendDaysAction
import app.pennypulse.core.actions.review.StreakStatusAction
import app.pennypulse.core.ai.tools.AppActionProvider
import app.pennypulse.core.ai.tools.READ_DEFINITIONS
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.formats.ConfigPayloadParser
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.PlaybookFile
import app.pennypulse.formats.Playbooks
import app.pennypulse.formats.WorkflowFile
import java.io.File
import java.lang.reflect.Proxy
import java.time.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray

/** The playbooks that ship in config/source/test.json, checked against the real tool cards: every step, argument and proposal is real. */
class ShippedPlaybooksTest {
    private val clock = Clock.systemUTC()
    private val reads: List<Action<*, *>> = listOf(
        BudgetPaceAction(port()), QueryLedgerAction(port()), CompareMonthsAction(port()), CategoryTrendAction(port(), port()),
        SafeToSpendAction(port()), SavingsThisMonthAction(port()), StreakStatusAction(port()), TopCategoriesAction(port()),
        NoSpendDaysAction(port(), port(), port(), clock), GetBudgetStatusAction(port()), SpendingByDayAction(port(), clock),
        BudgetBasisAction(port(), port(), port(), port(), clock), RecurringDetectorAction(port(), port(), port(), port(), clock),
        SuggestLimitsAction(port(), port(), port(), port(), clock), DiagnoseSpendingAction(loader()), SpendForecastAction(loader()),
        AffordCheckAction(afford()), AffordScenarioAction(afford()), EmiEnvelopeAction(afford()), OfferCheckAction(afford()), CutPlanAction(afford()),
    )

    private fun afford() = AffordRunner(port(), port(), port(), port(), clock)

    private fun loader() = BehaviourLoader(port(), port(), port(), port(), port(), ProfileCache { 0 }, Clock.systemUTC())
    private val policy = PolicyEngine { GateDecision.Allowed }
    private val actions = SetActionCatalog(reads.toSet())
    private val catalog = ToolCatalog(AppActionProvider(actions, ActionExecutor(actions, policy) { _, _, _ -> error("No writes") }, port(), policy))
    private val payload = (ConfigPayloadParser.parse(File("../../../config/source/test.json").readBytes()) as app.pennypulse.domain.result.PennyResult.Ok).value
    private val playbooks = (payload.playbooks as JsonArray).map { FormatJson.decodeFromJsonElement(PlaybookFile.serializer(), it) }
    private val v1 = (payload.workflows as JsonArray).map { FormatJson.decodeFromJsonElement(WorkflowFile.serializer(), it) }
    private fun library(version: String = "0.3.0") = PlaybookLibrary({ playbooks }, catalog, version)

    @Test fun everyShippedPlaybookRunsAgainstTheRealToolCards() {
        assertEquals(playbooks.map { it.id }, library().runnable().map { it.id })
    }

    @Test fun aNewerAppVersionIsRequiredWhenTheFileSaysSo() {
        assertTrue(library("0.2.9").runnable().isEmpty())
    }

    @Test fun aStepWithAnArgumentTheToolDoesNotTakeIsNotRunnable() {
        val file = playbooks.first { it.id == "budget_health" }
        val bad = file.copy(open = listOf(file.open.first().copy(args = mapOf("nope" to "x"))) + file.open.drop(1))
        assertNull(PlaybookLibrary({ listOf(bad) }, catalog, "0.3.0").runnable("budget_health"))
        assertNotNull(PlaybookLibrary({ listOf(file) }, catalog, "0.3.0").runnable("budget_health"))
    }

    @Test fun aFirstFileWithTheSameIdWins() {
        val first = playbooks.first { it.id == "month_summary" }
        val twin = first.copy(goal = "other")
        assertEquals(first.goal, PlaybookLibrary({ listOf(first, twin) }, catalog, "0.3.0").runnable("month_summary")?.goal)
    }

    @Test fun theFiveConvertedPlaybooksKeepTheirV1FilesAndTheOtherTwentyOneStayV1() {
        val converted = playbooks.map { it.id }.filter { it != "plan_budget" && it != "diagnose_spending" && it != "afford_purchase" }
        assertEquals(listOf("overspend_why", "budget_health", "month_summary", "can_i_spend", "compare_last_month"), converted)
        assertEquals(26, v1.size)
        assertEquals(21, v1.count { it.id !in converted })
        converted.forEach { id -> assertTrue(v1.first { it.id == id }.steps.isNotEmpty(), "$id v1 file still has its steps") }
    }

    /** LLD 23 §8.3: one turn over an answer that is already complete, with nothing to ask or propose during a diagnosis. */
    @Test fun diagnoseSpendingExplainsAndNeverAsksOrProposes() {
        val file = playbooks.single { it.id == "diagnose_spending" }
        assertEquals(Playbooks.MODE_EXPLAIN, file.agent.mode)
        assertEquals(listOf("diagnose_spending"), file.open.map { it.action })
        assertTrue(!file.agent.mayAsk && file.agent.mayPropose.isEmpty())
        assertTrue(library().runnable("diagnose_spending") != null)
    }

    /** LLD 24 §13: one explain turn over the phone's complete answer; the asks come from the dialogue planner, so the model asks nothing. */
    @Test fun affordPurchaseOpensOnAffordCheckAndNeverAsksOrProposes() {
        val file = playbooks.single { it.id == "afford_purchase" }
        assertEquals(Playbooks.MODE_EXPLAIN, file.agent.mode)
        assertEquals(listOf("afford_check"), file.open.map { it.action })
        assertEquals(setOf("amount", "deadline", "emi"), file.open.single().args.keys)
        assertTrue(!file.agent.mayAsk && file.agent.mayPropose.isEmpty(), "proposals come in part G, once the writes exist")
        assertEquals("tmpl.afford", file.answer.template)
        assertNotNull(library().runnable("afford_purchase"))
        assertNull(v1.firstOrNull { it.id == "afford_purchase" }, "no v1 twin: an old phone keeps can_i_spend")
    }

    @Test fun planBudgetMayProposeOnlyLimitsAndOpensOnTheBudgetSkills() {
        val plan = playbooks.first { it.id == "plan_budget" }
        assertEquals(listOf("set_budget", "copy_budgets_from_last_month"), plan.agent.mayPropose)
        assertEquals(listOf("budget_basis", "get_budget_status", "recurring_detector"), plan.open.map { it.action })
        assertTrue("suggest_limits" in plan.agent.extraTools)
        playbooks.filter { it.id != "plan_budget" && it.id != "overspend_why" }.forEach { assertEquals(emptyList(), it.agent.mayPropose, it.id) }
    }

    /**
     * P17 part A: every step a phone may run from a shipped file (v2 as written, v1 through [Playbooks.fromV1]) names only arguments its
     * real tool card takes, with literal values the card accepts. `budget_tight`'s `only: over_pace` failed here before.
     */
    @Test fun everyShippedV1AndV2StepValidatesAgainstItsToolCard() {
        val steps = playbooks.flatMap { file -> file.open.map { "${file.id} (v2)" to it } } +
            v1.flatMap { file -> Playbooks.fromV1(file).open.map { "${file.id} (v1)" to it } }
        val problems = steps.flatMap { (where, step) ->
            val card = cardArgs(step.action) ?: return@flatMap listOf("$where ${step.action}: no tool card")
            step.args.mapNotNull { (key, value) ->
                val arg = card.firstOrNull { it.name == key } ?: return@mapNotNull "$where ${step.action}: unknown argument $key"
                if (value.startsWith("$")) return@mapNotNull null
                val ok = when (arg.type) {
                    "integer" -> value.toIntOrNull()?.let { it in (arg.minimum ?: Int.MIN_VALUE)..(arg.maximum ?: Int.MAX_VALUE) } == true
                    "string" -> arg.choices.isEmpty() || value in arg.choices
                    else -> true
                }
                if (ok) null else "$where ${step.action}: $key=$value not accepted"
            }
        }
        assertEquals(emptyList(), problems)
    }

    @Test fun budgetTightConvertsToARunnableOverPaceStep() {
        val tight = Playbooks.fromV1(v1.first { it.id == "budget_tight" })
        assertEquals(mapOf("period" to "this", "only" to "over_pace"), tight.open.single().args)
        assertEquals(listOf("all", "over_pace"), catalog.find("budget_pace")!!.args.first { it.name == "only" }.choices)
    }

    @Test fun compareMonthsV1ArgumentsAreRenamedToTheCardsNames() {
        val compare = Playbooks.fromV1(v1.first { it.id == "compare_last_month" }).open.single()
        assertEquals(setOf("period_a", "period_b", "category"), compare.args.keys)
    }

    /** The real card's arguments: the playbook catalog's reads, or any other shipped read card. */
    private fun cardArgs(action: String) = catalog.find(action)?.args ?: READ_DEFINITIONS[action]?.args

    private inline fun <reified T : Any> port(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> error("Unexpected read") } as T
}
