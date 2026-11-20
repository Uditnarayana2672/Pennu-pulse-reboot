package app.pennypulse.core.actions.budget

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.Proposed
import app.pennypulse.core.actions.ReviewSink
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.IncomeSplitChange
import app.pennypulse.domain.budget.LimitChange
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.budget.LimitSeed
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.BudgetWriter
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class BudgetActionsTest {
    private val calls = mutableListOf<Any>()
    private val writer =
        object : BudgetWriter {
            override suspend fun setLimit(change: LimitChange): PennyResult<Unit> = ok(change, Unit)

            override suspend fun clearLimit(key: LimitKey): PennyResult<Unit> = ok(key, Unit)

            override suspend fun copyPlanFromPrevious(periodId: String): PennyResult<Int> = ok(periodId, 7)

            override suspend fun setIncomeSplit(change: IncomeSplitChange): PennyResult<Unit> = ok(change, Unit)

            private fun <T> ok(
                call: Any,
                value: T,
            ): PennyResult<T> {
                calls += call
                return PennyResult.Ok(value)
            }
        }

    private val span = PeriodSpan("p1", LocalDate.parse("2026-08-01"), LocalDate.parse("2026-08-30"))
    private val food = BoardLimit("food", "Food", "tabler:utensils", Bucket.WANTS, 3, Money(300_000), Money(20_000), Money(250_000), RolloverMode.NONE)
    private val board =
        BoardView(
            span.id,
            span,
            closed = false,
            isCurrent = true,
            hasPrevious = false,
            hasNext = true,
            percentages = BucketPercentages(50, 30, 20, 0),
            model = BudgetBoardBuilder.build(
                span,
                LocalDate.parse("2026-08-15"),
                Money(5_000_000),
                BucketPercentages(50, 30, 20, 0),
                listOf(food),
                emptyList(),
                false,
            ),
        )
    private val reader =
        object : BudgetBoardReader {
            override fun observeBoard(periodId: String): Flow<BoardView?> = flowOf(board.takeIf { periodId == it.periodId })

            override suspend fun limitSeed(key: LimitKey): LimitSeed? = null
        }

    private val change = LimitChange(LimitKey("p1", "food"), Money(300_000), rollover = null, flexibility = 2)

    private fun executor(sink: ReviewSink = NoReviewSink) =
        ActionExecutor(
            SetActionCatalog(
                setOf(
                    SetBudgetAction(writer),
                    RemoveLimitAction(writer),
                    CopyBudgetsFromLastMonthAction(writer),
                    SetIncomeSplitAction(writer),
                    GetBudgetStatusAction(reader),
                    BudgetPaceAction(reader),
                ),
            ),
            PolicyEngine { GateDecision.Allowed },
            sink,
        )

    @Test fun theWritesAreScreenWritesThatAreNotLockSafe() {
        val specs = listOf(SetBudgetAction(writer), RemoveLimitAction(writer), CopyBudgetsFromLastMonthAction(writer), SetIncomeSplitAction(writer)).map {
            it.spec
        }
        assertEquals(listOf("set_budget", "remove_limit", "copy_budgets_from_last_month", "set_income_split"), specs.map { it.name.value })
        specs.forEach {
            assertEquals(ActionKind.WRITE, it.kind)
            assertEquals(FeatureKey.SCREENS_ALL, it.featureKey)
            assertTrue(!it.lockSafe, "${it.name.value} is not lock-safe")
        }
        assertEquals(listOf("copied" to Sensitivity.PUBLIC), CopyBudgetsFromLastMonthAction(writer).spec.outputFields.map { it.key to it.sensitivity })
    }

    @Test fun budgetStatusShowsLimitsAndSpendButKeepsIncomeCore() {
        val spec = GetBudgetStatusAction(reader).spec
        assertEquals(ActionKind.READ, spec.kind)
        assertEquals(FeatureKey.READS_BASIC, spec.featureKey)
        assertEquals(setOf("expected_income"), spec.outputFields.filter { it.sensitivity == Sensitivity.CORE }.map { it.key }.toSet())
        assertEquals("categories" to Sensitivity.PUBLIC, spec.outputFields.single { it.key == "categories" }.let { it.key to it.sensitivity })
    }

    @Test fun budgetPaceIsAPublicRead() {
        val spec = BudgetPaceAction(reader).spec
        assertEquals(ActionKind.READ, spec.kind)
        assertTrue(spec.outputFields.all { it.sensitivity == Sensitivity.PUBLIC })
    }

    @Test fun setBudgetPassesTheChangeThrough() =
        runTest {
            assertEquals(PennyResult.Ok(Unit), executor().run<Unit>(SetBudgetAction.NAME, change))
            assertEquals(listOf<Any>(change), calls)
        }

    @Test fun removeCopyAndIncomeSplitReachTheWriter() =
        runTest {
            val split = IncomeSplitChange("p1", Money(5_000_000), BucketPercentages(50, 30, 20, 0))
            assertEquals(PennyResult.Ok(Unit), executor().run<Unit>(RemoveLimitAction.NAME, LimitKey("p1", "food")))
            assertEquals(PennyResult.Ok(7), executor().run<Int>(CopyBudgetsFromLastMonthAction.NAME, "p2"))
            assertEquals(PennyResult.Ok(Unit), executor().run<Unit>(SetIncomeSplitAction.NAME, split))
            assertEquals(listOf(LimitKey("p1", "food"), "p2", split), calls)
        }

    @Test fun aLockedBudgetWriteIsRefused() =
        runTest {
            val result = executor().execute(SetBudgetAction.NAME, change, ActionContext(Channel.WIDGET, locked = true))
            assertTrue(result is PennyResult.Err)
            assertTrue(calls.isEmpty())
        }

    @Test fun aSpokenLimitGoesToReviewAndWritesNothing() =
        runTest {
            val proposed = mutableListOf<Any?>()
            val sink =
                ReviewSink { _, input, _ ->
                    proposed += input
                    PennyResult.Ok(Unit)
                }
            val result = executor(sink).execute(SetBudgetAction.NAME, change, ActionContext(Channel.VOICE, locked = false))
            assertEquals<PennyResult<Any?>>(PennyResult.Ok(Proposed), result)
            assertEquals(listOf<Any?>(change), proposed)
            assertTrue(calls.isEmpty())
        }

    @Test fun budgetStatusReportsEffectiveLimitSpentAndLeft() =
        runTest {
            val report = (executor().run<BudgetStatusReport>(GetBudgetStatusAction.NAME, "p1") as PennyResult.Ok).value
            assertEquals(Money(5_000_000), report.expectedIncome)
            assertEquals(span.startsOn to span.endsOn, report.startsOn to report.endsOn)
            // Effective limit = 3,000 + 200 carried in; 2,500 spent; 700 left.
            assertEquals(listOf(CategoryBudgetStatus("Food", Money(320_000), Money(250_000), Money(70_000))), report.categories)
        }

    @Test fun budgetPaceGivesTheVerdictPerCategory() =
        runTest {
            val report = (executor().run<BudgetPaceReport>(BudgetPaceAction.NAME, "p1") as PennyResult.Ok).value
            assertEquals(board.model.header.pace, report.periodElapsed)
            val row = board.model.rows.single()
            assertEquals(listOf(CategoryPace("Food", row.figures.status, row.figures.spentPct)), report.categories)
            assertTrue(report.categories.single().status == BudgetStatus.OverPace || report.categories.single().status == BudgetStatus.Breached)
        }

    @Test fun anUnknownPeriodIsNotFound() =
        runTest {
            assertEquals(PennyResult.Err(PennyError.NotFound), executor().run<BudgetStatusReport>(GetBudgetStatusAction.NAME, "nope"))
            assertEquals(PennyResult.Err(PennyError.NotFound), executor().run<BudgetPaceReport>(BudgetPaceAction.NAME, "nope"))
        }
}
