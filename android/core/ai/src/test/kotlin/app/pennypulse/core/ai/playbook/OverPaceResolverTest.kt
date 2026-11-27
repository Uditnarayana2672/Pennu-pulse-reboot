package app.pennypulse.core.ai.playbook

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.CategoryPace
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ReviewMarks
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** 25 Nov: "where did I overspend apart from EMI" got EMI. A commitment is never the over-pace slot (P17 part A, SB6). */
class OverPaceResolverTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-03T08:00:00Z"), ZoneOffset.UTC)
    private val period = PeriodSpan("nov", LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"))
    private var pace = emptyList<CategoryPace>()

    private fun resolver(): SnapshotSlotResolver {
        val paceAction = object : Action<String, BudgetPaceReport> {
            override val spec = ActionSpec(BudgetPaceAction.NAME, ActionKind.READ, FeatureKey.READS_BASIC, false, emptyList())

            override suspend fun run(input: String, ctx: ActionContext) = PennyResult.Ok(BudgetPaceReport(Percent(66), pace))
        }
        val actions = SetActionCatalog(setOf(paceAction))
        val executor = ActionExecutor(actions, PolicyEngine { GateDecision.Allowed }) { _, _, _ -> PennyResult.Ok(Unit) }
        val ledger = object : LedgerReader {
            override suspend fun history() = LedgerHistory(listOf(period), period.startsOn)

            override suspend fun entries(from: LocalDate, to: LocalDate) = emptyList<LedgerEntry>()

            override suspend fun entry(id: String): LedgerEntry? = null
        }
        val review = object : ReviewMarks {
            override fun observe() = flowOf(emptyMap<String, app.pennypulse.domain.review.ReviewReason>())

            override suspend fun mark(txnId: String, reason: app.pennypulse.domain.review.ReviewReason) = error("Unexpected write")

            override suspend fun clear(txnId: String) = error("Unexpected write")
        }
        val snapshot = MoneySnapshot(executor, ledger, port<PeriodNavigator>(), review, clock) { false }
        return SnapshotSlotResolver(snapshot, port())
    }

    private val question = PreparedInput(
        "Where did I overspend?",
        Language.EN,
        emptyList(),
        LocalDate.parse("2026-11-03"),
        categories = listOf(CategoryOption("emi", "EMI & Loans", false), CategoryOption("food", "Food", false), CategoryOption("rent", "Rent", false)),
    )

    @Test fun emiPaidOnDayOneIsSkippedAndFoodIsTheOverPaceCategory() = runTest {
        pace = listOf(
            CategoryPace("EMI & Loans", BudgetStatus.Paid, Percent(1000), fixed = true),
            CategoryPace("Rent", BudgetStatus.Breached, Percent(1100), fixed = true),
            CategoryPace("Food", BudgetStatus.OverPace, Percent(400)),
        )
        assertEquals("food", resolver().resolve("over_pace_categories", question))
    }

    @Test fun onlyCommitmentsOverMeansNoOverPaceCategory() = runTest {
        pace = listOf(CategoryPace("Rent", BudgetStatus.Breached, Percent(1100), fixed = true))
        assertNull(resolver().resolve("over_pace_categories", question))
    }

    private inline fun <reified T : Any> port(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> error("Unexpected call") } as T
}
