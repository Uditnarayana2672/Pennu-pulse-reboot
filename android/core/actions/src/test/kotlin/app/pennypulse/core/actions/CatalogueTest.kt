package app.pennypulse.core.actions

import app.pennypulse.core.actions.accounts.ArchiveAccountAction
import app.pennypulse.core.actions.accounts.CreateAccountAction
import app.pennypulse.core.actions.accounts.DeleteAccountAction
import app.pennypulse.core.actions.accounts.GetBalanceAction
import app.pennypulse.core.actions.accounts.ListAccountsAction
import app.pennypulse.core.actions.accounts.RestoreAccountAction
import app.pennypulse.core.actions.accounts.UpdateAccountAction
import app.pennypulse.core.actions.affordability.AffordCheckAction
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.actions.affordability.AffordScenarioAction
import app.pennypulse.core.actions.affordability.CutPlanAction
import app.pennypulse.core.actions.affordability.EmiEnvelopeAction
import app.pennypulse.core.actions.affordability.OfferCheckAction
import app.pennypulse.core.actions.analysis.CategoryTrendAction
import app.pennypulse.core.actions.analysis.CompareMonthsAction
import app.pennypulse.core.actions.analysis.GetIncomeAction
import app.pennypulse.core.actions.analysis.GetSpendingAction
import app.pennypulse.core.actions.analysis.SavingsThisMonthAction
import app.pennypulse.core.actions.analysis.SpendingByAccountAction
import app.pennypulse.core.actions.analysis.SpendingByDayAction
import app.pennypulse.core.actions.analysis.TopCategoriesAction
import app.pennypulse.core.actions.behaviour.BehaviourLoader
import app.pennypulse.core.actions.behaviour.DiagnoseSpendingAction
import app.pennypulse.core.actions.behaviour.OverrunStatusAction
import app.pennypulse.core.actions.behaviour.ProfileCache
import app.pennypulse.core.actions.budget.BudgetBasisAction
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.CopyBudgetsFromLastMonthAction
import app.pennypulse.core.actions.budget.DaysLeftInPeriodAction
import app.pennypulse.core.actions.budget.GetBudgetStatusAction
import app.pennypulse.core.actions.budget.RecurringDetectorAction
import app.pennypulse.core.actions.budget.RemoveLimitAction
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SetBudgetAction
import app.pennypulse.core.actions.budget.SetIncomeSplitAction
import app.pennypulse.core.actions.budget.SuggestLimitsAction
import app.pennypulse.core.actions.categories.ArchiveCategoryAction
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.categories.DeleteCategoryAction
import app.pennypulse.core.actions.categories.ListCategoriesAction
import app.pennypulse.core.actions.categories.MergeCategoriesAction
import app.pennypulse.core.actions.categories.RenameCategoryAction
import app.pennypulse.core.actions.categories.RestoreCategoryAction
import app.pennypulse.core.actions.records.BiggestEntriesAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.GetEntryAction
import app.pennypulse.core.actions.records.LastEntriesAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.records.LoggingGapsAction
import app.pennypulse.core.actions.records.QueryLedgerAction
import app.pennypulse.core.actions.records.SearchTransactionsAction
import app.pennypulse.core.actions.records.UnusualEntriesAction
import app.pennypulse.core.actions.review.ListLearnedAction
import app.pennypulse.core.actions.review.ListOpenProposalsAction
import app.pennypulse.core.actions.review.NoSpendDaysAction
import app.pennypulse.core.actions.review.StreakStatusAction
import app.pennypulse.core.actions.settings.ChangeSalaryDateAction
import app.pennypulse.core.actions.settings.DeleteAllDataAction
import app.pennypulse.core.actions.settings.ExportDataAction
import app.pennypulse.core.actions.settings.SetPreferenceAction
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyResult
import java.lang.reflect.Proxy
import java.time.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.test.runTest

/**
 * Catalogue-wide rules (LLD 04 §7, P8 part G), checked for every action at once. Written from the policy table, not from the code.
 * A Konsist rule keeps this list complete: every Action class in :core:actions must be constructed here and provided in :app.
 */
class CatalogueTest {
    /** A port nobody may call: these rules are decided by the policy before an action runs. */
    private inline fun <reified T : Any> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            fail("The catalogue rules must not reach a port, but ${T::class.simpleName}.${method.name} was called")
        } as T

    private val all: List<Action<*, *>> =
        listOf(
            DeleteTransactionAction(unused()), LogTransactionAction(unused()), EditTransactionAction(unused()),
            SearchTransactionsAction(unused(), unused()), QueryLedgerAction(unused()), GetEntryAction(unused()),
            SetBudgetAction(unused()), RemoveLimitAction(unused()), CopyBudgetsFromLastMonthAction(unused()), SetIncomeSplitAction(unused()),
            GetBudgetStatusAction(unused()), BudgetPaceAction(unused()),
            CreateAccountAction(unused()), UpdateAccountAction(unused()), ArchiveAccountAction(unused()), RestoreAccountAction(unused()),
            DeleteAccountAction(unused()), ListAccountsAction(unused()), GetBalanceAction(unused()),
            CreateCategoryAction(unused()), RenameCategoryAction(unused()), ArchiveCategoryAction(unused()), RestoreCategoryAction(unused()),
            DeleteCategoryAction(unused()), MergeCategoriesAction(unused()), ListCategoriesAction(unused()),
            SetPreferenceAction(unused(), unused(), unused(), unused(), unused()), ChangeSalaryDateAction(unused()), ExportDataAction(unused()),
            DeleteAllDataAction(unused()),
            GetSpendingAction(unused()), GetIncomeAction(unused()), TopCategoriesAction(unused()), CompareMonthsAction(unused()),
            SavingsThisMonthAction(unused()),
            SafeToSpendAction(unused()), DaysLeftInPeriodAction(unused(), unused(), Clock.systemUTC()), SpendingByAccountAction(unused()),
            SpendingByDayAction(unused(), Clock.systemUTC()), CategoryTrendAction(unused(), unused()), BiggestEntriesAction(unused(), unused()),
            UnusualEntriesAction(unused(), unused(), unused(), unused()), LoggingGapsAction(unused(), unused(), Clock.systemUTC()),
            LastEntriesAction(unused(), unused()), NoSpendDaysAction(unused(), unused(), unused(), Clock.systemUTC()), StreakStatusAction(unused()),
            ListOpenProposalsAction(unused()), ListLearnedAction(unused(), unused(), unused()),
            BudgetBasisAction(unused(), unused(), unused(), unused(), Clock.systemUTC()),
            SuggestLimitsAction(unused(), unused(), unused(), unused(), Clock.systemUTC()),
            RecurringDetectorAction(unused(), unused(), unused(), unused(), Clock.systemUTC()),
            DiagnoseSpendingAction(loader()), OverrunStatusAction(loader()),
            app.pennypulse.core.actions.behaviour.SpendForecastAction(loader()),
            app.pennypulse.core.actions.behaviour.SetSpendPreferenceAction(unused()),
            app.pennypulse.core.actions.behaviour.ConfirmLabelAction(unused()),
            app.pennypulse.core.actions.behaviour.DismissFindingAction(unused()),
            app.pennypulse.core.actions.behaviour.ConfirmLinkAction(unused()),
            app.pennypulse.core.actions.behaviour.RemoveLinkAction(unused()),
            AffordCheckAction(afford()), AffordScenarioAction(afford()), EmiEnvelopeAction(afford()), OfferCheckAction(afford()),
            CutPlanAction(afford()),
        )

    private fun afford() = AffordRunner(unused(), unused(), unused(), unused(), Clock.systemUTC())

    private fun loader() = BehaviourLoader(unused(), unused(), unused(), unused(), unused(), ProfileCache { 0 }, Clock.systemUTC())
    private val specs = all.map { it.spec }
    private val policy = PolicyEngine { GateDecision.Allowed }
    private val people = listOf(Channel.VOICE, Channel.CHAT, Channel.AGENT)

    /** P9 A3: docs/formats/action-names.txt is append-only. A renamed action keeps its old name as an alias. */
    @Test fun everyFrozenActionNameStillResolves() {
        val frozen = java.io.File("../../../docs/formats/action-names.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() }
        val catalog = SetActionCatalog(all.toSet())
        val gone = frozen.filter { catalog.find(ActionName(it)) == null }
        assertTrue(gone.isEmpty(), "action names removed without an alias: $gone")
        val unlisted = specs.map { it.name.value } - frozen.toSet()
        assertTrue(unlisted.isEmpty(), "add new actions to docs/formats/action-names.txt: $unlisted")
    }

    @Test fun theStepOneCatalogueIsComplete() {
        val expected =
            setOf(
                // LLD 04 §5
                "log_transaction", "edit_transaction", "delete_transaction", "search_transactions",
                "list_categories", "create_category", "rename_category", "archive_category", "merge_categories",
                "list_accounts", "create_account", "get_balance",
                "get_budget_status", "budget_pace", "set_budget", "copy_budgets_from_last_month",
                "get_spending", "top_categories", "compare_months", "get_income", "savings_this_month", "set_preference",
                // P8 step 1 (prompt and the Phase 0 plan approved on 2026-11-17)
                "remove_limit", "set_income_split", "update_account", "archive_account", "restore_account", "delete_account",
                "restore_category", "delete_category", "change_salary_date", "export_data", "delete_all_data",
                // P13 part F: the reads the starting workflows need (LLD 21 §7.1)
                "safe_to_spend", "days_left_in_period", "spending_by_account", "spending_by_day", "category_trend", "biggest_entries",
                "unusual_entries", "logging_gaps", "last_entries", "no_spend_days", "streak_status", "list_open_proposals", "list_learned",
                "query_ledger", "get_entry",
                // P16a part D: the budget skills (LLD 22 §14.3)
                "budget_basis", "suggest_limits", "recurring_detector",
                // P17 part C: the behaviour engine's skills (LLD 23 §11.2)
                "diagnose_spending", "overrun_status",
                // P17 part E: the forecast (LLD 23 §6)
                "spend_forecast",
                // P17 part G
                "set_spend_preference", "confirm_label", "dismiss_finding",
                // P17 part H
                "confirm_link", "remove_link",
                // P19 part D: the affordability skills (LLD 24 §13)
                "afford_check", "afford_scenario", "emi_envelope", "offer_check", "cut_plan",
            )
        val names = specs.map { it.name.value }
        assertEquals(names.size, names.toSet().size, "action names are unique")
        assertEquals(expected, names.toSet())
    }

    @Test fun everyActionHasAFeatureKeyAndASensitivityForEveryOutputField() {
        specs.forEach { spec ->
            assertTrue(spec.featureKey in setOf(FeatureKey.SCREENS_ALL, FeatureKey.READS_BASIC), "${spec.name.value} has a step-1 feature key")
            val keys = spec.outputFields.map { it.key }
            assertEquals(keys.size, keys.toSet().size, "${spec.name.value} names each output field once")
            assertTrue(keys.all { it.isNotBlank() }, "${spec.name.value} output keys are named")
        }
        // Sensitivity has no default (OutputField's constructor requires it), so a field cannot exist without one.
        assertTrue(specs.filter { it.kind == ActionKind.READ }.all { it.outputFields.isNotEmpty() }, "every read says what it returns")
    }

    @Test fun moneyFiguresAboutTheUserStayCore() {
        fun sensitivity(
            action: String,
            field: String,
        ) = specs.single { it.name.value == action }.outputFields.single { it.key == field }.sensitivity
        assertEquals(Sensitivity.CORE, sensitivity("get_balance", "balance"))
        assertEquals(Sensitivity.CORE, sensitivity("list_accounts", "balance"))
        assertEquals(Sensitivity.CORE, sensitivity("list_accounts", "name"))
        assertEquals(Sensitivity.CORE, sensitivity("get_income", "total"))
        assertEquals(Sensitivity.CORE, sensitivity("savings_this_month", "saved"))
        assertEquals(Sensitivity.CORE, sensitivity("get_budget_status", "expected_income"))
        assertEquals(Sensitivity.CORE, sensitivity("export_data", "file"))
        assertEquals(Sensitivity.NOTE, sensitivity("search_transactions", "note"))
        assertEquals(Sensitivity.CORE, sensitivity("search_transactions", "account"))
        assertEquals(Sensitivity.CORE, sensitivity("safe_to_spend", "today"))
        assertEquals(Sensitivity.CORE, sensitivity("safe_to_spend", "left_today"))
        assertEquals(Sensitivity.CORE, sensitivity("spending_by_account", "account"))
        assertEquals(Sensitivity.CORE, sensitivity("list_learned", "target"))
        assertEquals(Sensitivity.NOTE, sensitivity("list_learned", "word"))
        assertEquals(Sensitivity.NOTE, sensitivity("biggest_entries", "note"))
        assertEquals(Sensitivity.CORE, sensitivity("unusual_entries", "account"))
    }

    @Test fun noActionMovesMoneyOrSendsMessages() {
        val forbidden = Regex("pay|send|message|sms|email|mail|upi|withdraw|remit|notify|share|post|call")
        specs.forEach { assertTrue(!forbidden.containsMatchIn(it.name.value), "${it.name.value} looks like it moves money or sends something") }
    }

    @Test fun everyWriteFromVoiceChatOrTheAgentGoesToReview() =
        runTest {
            val proposed = mutableListOf<String>()
            val executor =
                ActionExecutor(
                    SetActionCatalog(all.toSet()),
                    policy,
                    ReviewSink { name, _, _ -> PennyResult.Ok(Unit).also { proposed += name.value } },
                )
            val writes = specs.filter { it.kind == ActionKind.WRITE }
            assertTrue(writes.isNotEmpty())
            writes.forEach { spec ->
                people.forEach { channel ->
                    assertEquals(PolicyDecision.ToReview, policy.decide(spec, ActionContext(channel, locked = false)), "${spec.name.value} from $channel")
                    assertEquals(PennyResult.Ok(Proposed), executor.execute(spec.name, Unit, ActionContext(channel, locked = false)))
                }
            }
            assertEquals(writes.size * people.size, proposed.size)
        }

    @Test fun everyDeleteAsksEveryTimeAndIsNeverOfferedToSmsOrImport() {
        specs.filter { it.kind == ActionKind.DESTRUCTIVE }.forEach { spec ->
            (people + Channel.MANUAL + Channel.WIDGET).forEach { channel ->
                assertEquals(PolicyDecision.Confirm, policy.decide(spec, ActionContext(channel, locked = false)), "${spec.name.value} from $channel")
            }
            listOf(Channel.SMS, Channel.IMPORT).forEach { channel ->
                assertEquals(PolicyDecision.Deny(DenyReason.NOT_OFFERED), policy.decide(spec, ActionContext(channel, locked = false)))
            }
        }
    }

    @Test fun whileLockedOnlyLockSafeActionsRun() {
        assertEquals(setOf("log_transaction"), specs.filter { it.lockSafe }.map { it.name.value }.toSet(), "quick-add is the only lock-safe action")
        specs.forEach { spec ->
            Channel.entries.forEach { channel ->
                val decision = policy.decide(spec, ActionContext(channel, locked = true, confirmedBy = Confirmation.Dialog))
                if (spec.lockSafe) {
                    assertTrue(decision != PolicyDecision.Deny(DenyReason.LOCKED), "${spec.name.value} is lock-safe")
                } else {
                    assertEquals(PolicyDecision.Deny(DenyReason.LOCKED), decision, "${spec.name.value} from $channel while locked")
                }
            }
        }
    }
}
