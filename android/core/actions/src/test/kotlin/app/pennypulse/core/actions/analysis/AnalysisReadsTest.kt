package app.pennypulse.core.actions.analysis

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.analysis.AnalysisView
import app.pennypulse.domain.analysis.CategoryTotal
import app.pennypulse.domain.analysis.Label
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** Invented figures (test-only). July: food 3,000, travel 1,000, rent 6,000; income 20,000. August: food 4,500; income 0. */
class AnalysisReadsTest {
    private val names = mapOf("food" to "Food", "travel" to "Travel", "rent" to "Rent", "pay" to "Wages")

    private fun view(
        id: String,
        expenses: List<CategoryTotal>,
        incomes: List<CategoryTotal>,
    ): AnalysisView {
        val span = PeriodSpan(id, LocalDate.parse("2026-07-01"), LocalDate.parse("2026-07-31"))
        val label = { key: String? -> Label(key?.let(names::get).orEmpty(), null) }
        val snapshot =
            AnalysisSnapshot(
                span,
                Money(expenses.sumOf { it.amount.minor }),
                Money(incomes.sumOf { it.amount.minor }),
                emptyList(),
                AnalysisMath.rollup(expenses, label),
                AnalysisMath.rollup(incomes, label),
                emptyList(),
                emptyList(),
            )
        return AnalysisView(span, hasPrevious = false, hasNext = false, snapshot = snapshot)
    }

    private val views =
        mapOf(
            "jul" to
                view(
                    "jul",
                    listOf(CategoryTotal("food", Money(300_000)), CategoryTotal("travel", Money(100_000)), CategoryTotal("rent", Money(600_000))),
                    listOf(CategoryTotal("pay", Money(2_000_000))),
                ),
            "aug" to view("aug", listOf(CategoryTotal("food", Money(450_000))), emptyList()),
        )
    private val analysis =
        object : AnalysisReader {
            override fun observe(periodId: String): Flow<AnalysisView?> = flowOf(views[periodId])
        }
    private val ctx = ActionContext.MANUAL

    @Test fun everyReadIsAReadsBasicReadThatIsNotLockSafe() {
        listOf(
            GetSpendingAction(analysis),
            GetIncomeAction(analysis),
            TopCategoriesAction(analysis),
            CompareMonthsAction(analysis),
            SavingsThisMonthAction(analysis),
        ).forEach {
            assertEquals(ActionKind.READ, it.spec.kind)
            assertEquals(FeatureKey.READS_BASIC, it.spec.featureKey)
            assertEquals(false, it.spec.lockSafe)
        }
    }

    @Test fun sensitivitiesFollowLld04() {
        fun fields(spec: app.pennypulse.core.actions.ActionSpec) = spec.outputFields.associate { it.key to it.sensitivity }
        assertEquals(setOf(Sensitivity.PUBLIC), fields(GetSpendingAction(analysis).spec).values.toSet())
        assertEquals(setOf(Sensitivity.CORE), fields(GetIncomeAction(analysis).spec).values.toSet(), "income totals are CORE")
        assertEquals(setOf(Sensitivity.PUBLIC), fields(TopCategoriesAction(analysis).spec).values.toSet())
        assertEquals(setOf(Sensitivity.PUBLIC), fields(CompareMonthsAction(analysis).spec).values.toSet())
        val savings = fields(SavingsThisMonthAction(analysis).spec)
        assertEquals(Sensitivity.CORE, savings["saved"], "the savings amount is CORE")
        assertEquals(Sensitivity.PUBLIC, savings["saved_of_income"], "the ratio is PUBLIC")
    }

    @Test fun spendingIsTheTotalOrOneCategoryByIdOrName() =
        runTest {
            val spending = GetSpendingAction(analysis)
            assertEquals(PennyResult.Ok(SpendingReport(null, Money(1_000_000))), spending.run(SpendingQuery("jul"), ctx))
            assertEquals(PennyResult.Ok(SpendingReport("Food", Money(300_000))), spending.run(SpendingQuery("jul", "food"), ctx))
            assertEquals(PennyResult.Ok(SpendingReport("Travel", Money(100_000))), spending.run(SpendingQuery("jul", " TRAVEL "), ctx))
            assertEquals(PennyResult.Ok(SpendingReport("Travel", Money.ZERO)), spending.run(SpendingQuery("aug", "Travel"), ctx))
        }

    @Test fun incomeGivesTheTotalAndItsCategories() =
        runTest {
            assertEquals(PennyResult.Ok(IncomeReport(Money(2_000_000), listOf("Wages" to Money(2_000_000)))), GetIncomeAction(analysis).run("jul", ctx))
        }

    @Test fun topCategoriesAreRankedAndCapped() =
        runTest {
            val top = (TopCategoriesAction(analysis).run(TopCategoriesQuery("jul", 2), ctx) as PennyResult.Ok).value
            assertEquals(listOf("Rent", "Food"), top.map { it.name })
            assertEquals(listOf(6_000, 3_000), top.map { it.shareHundredths })
            assertEquals(1, (TopCategoriesAction(analysis).run(TopCategoriesQuery("jul", 0), ctx) as PennyResult.Ok).value.size)
        }

    @Test fun compareMonthsComputesTheChangeAndTrend() =
        runTest {
            val food = (CompareMonthsAction(analysis).run(CompareQuery("jul", "aug", "Food"), ctx) as PennyResult.Ok).value
            assertEquals(Comparison("Food", Money(300_000), Money(450_000), Money(150_000), 500, Trend.UP), food)
            val all = (CompareMonthsAction(analysis).run(CompareQuery("jul", "aug"), ctx) as PennyResult.Ok).value
            assertEquals(Trend.DOWN, all.trend)
            assertEquals(-550, all.changeTenths)
            val fromNothing = (CompareMonthsAction(analysis).run(CompareQuery("aug", "jul", "Travel"), ctx) as PennyResult.Ok).value
            assertNull(fromNothing.changeTenths, "no base, no percentage")
        }

    @Test fun savingsAreIncomeMinusSpendingWithARatio() =
        runTest {
            assertEquals(PennyResult.Ok(SavingsReport(Money(1_000_000), Percent(500))), SavingsThisMonthAction(analysis).run("jul", ctx))
            assertEquals(PennyResult.Ok(SavingsReport(Money(-450_000), null)), SavingsThisMonthAction(analysis).run("aug", ctx))
        }

    @Test fun anUnknownPeriodIsNotFound() =
        runTest {
            assertEquals(PennyResult.Err(PennyError.NotFound), GetIncomeAction(analysis).run("nope", ctx))
            assertEquals(PennyResult.Err(PennyError.NotFound), CompareMonthsAction(analysis).run(CompareQuery("jul", "nope"), ctx))
        }
}
