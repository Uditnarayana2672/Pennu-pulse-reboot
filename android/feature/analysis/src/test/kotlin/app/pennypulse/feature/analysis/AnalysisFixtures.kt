package app.pennypulse.feature.analysis

import app.pennypulse.domain.analysis.AccountTotal
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.analysis.AnalysisView
import app.pennypulse.domain.analysis.BudgetUsage
import app.pennypulse.domain.analysis.BudgetUse
import app.pennypulse.domain.analysis.CategoryTotal
import app.pennypulse.domain.analysis.DayTotal
import app.pennypulse.domain.analysis.Label
import app.pennypulse.domain.analysis.SpendSpeed
import app.pennypulse.domain.behaviour.CategoryForecast
import app.pennypulse.domain.behaviour.DayAmount
import app.pennypulse.domain.behaviour.ForecastResult
import app.pennypulse.domain.behaviour.Trajectory
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/** Test-only data: invented names and amounts, never read by production code. */
object AnalysisFixtures {
    val today: LocalDate = LocalDate.parse("2026-08-11")
    private val period = PeriodSpan("p", LocalDate.parse("2026-07-28"), LocalDate.parse("2026-08-27"))
    private val names = mapOf("a" to "Alpha", "b" to "Bravo", "c" to "Charlie", "d" to "Delta", "e" to "Echo", "f" to "Foxtrot", "salary" to "Wages")

    private fun label(id: String?) = Label(id?.let { names[it] ?: "Category $it" }.orEmpty(), "tabler:dots")

    fun data(
        expenses: List<CategoryTotal> = defaultExpenses,
        incomes: List<CategoryTotal> = listOf(CategoryTotal("salary", Money(500_000))),
    ): AnalysisView {
        val days = listOf(DayTotal(LocalDate.parse("2026-08-03"), Money(120_000)), DayTotal(LocalDate.parse("2026-08-09"), Money(45_000)))
        val snap = AnalysisSnapshot(
            period = period,
            expense = Money(expenses.sumOf { it.amount.minor }),
            income = Money(incomes.sumOf { it.amount.minor }),
            accountRows = AnalysisMath.accountRows(
                listOf(AccountTotal("a", Money(130_000), Money(500_000)), AccountTotal(null, Money(35_000), Money.ZERO)),
                ::label,
            ),
            expenseRollup = AnalysisMath.rollup(expenses, ::label),
            incomeRollup = AnalysisMath.rollup(incomes, ::label),
            expenseDaily = AnalysisMath.daily(period, days),
            incomeDaily = AnalysisMath.daily(period, listOf(DayTotal(LocalDate.parse("2026-08-01"), Money(500_000)))),
        )
        return AnalysisView(period, hasPrevious = true, hasNext = true, snapshot = snap)
    }

    val defaultExpenses = listOf(
        CategoryTotal("a", Money(82_000)),
        CategoryTotal("b", Money(41_000)),
        CategoryTotal("c", Money(25_000)),
        CategoryTotal("d", Money(10_000)),
        CategoryTotal("e", Money(5_000)),
        CategoryTotal(null, Money(2_000)),
    )

    val twentyCategories = (1..20).map { CategoryTotal("n$it", Money(it * 1_000L)) }

    /** One row per tone: over the limit, near it, comfortably under. */
    val budgetUse = listOf(
        use("e", "Echo", 60_000, 50_000),
        use("b", "Bravo", 43_000, 50_000),
        use("a", "Alpha", 82_000, 250_000),
    )

    private fun use(id: String, name: String, spent: Long, limit: Long): BudgetUse {
        val used = Percent.ratio(spent, limit)
        return BudgetUse(id, name, "tabler:dots", Money(spent), Money(limit), used, BudgetUsage.tone(used))
    }

    fun ready(pane: AnalysisPane, data: AnalysisView = data()) =
        AnalysisUiState(AnalysisLoad.Ready(data), pane, if (pane == AnalysisPane.EXPENSE_OVERVIEW) budgetUse else emptyList())

    private fun trajectory(actual: Long, total: Long, plan: Long?, projected: Boolean = true): Trajectory {
        val lastPast = java.time.temporal.ChronoUnit.DAYS.between(period.startsOn, today)
        val left = java.time.temporal.ChronoUnit.DAYS.between(today, period.endsOn)
        return Trajectory(
            projected = projected,
            actual = Money(actual),
            bills = Money.ZERO,
            habits = Money.ZERO,
            ordinary = Money(if (projected) total - actual else 0),
            occasions = Money.ZERO,
            plan = plan?.let(::Money),
            // Uneven on purpose: spending comes in steps.
            actualByDay = (0..lastPast).map { DayAmount(period.startsOn.plusDays(it), Money(actual * (it / 3 * 3 + 2) / (lastPast / 3 * 3 + 2))) },
            forecastByDay = if (projected) (0..left).map { DayAmount(today.plusDays(it), Money(actual + (total - actual) * it / left)) } else emptyList(),
            low = Money(total * 9 / 10).takeIf { projected },
            high = Money(total * 23 / 20).takeIf { projected },
        )
    }

    fun forecast(projected: Boolean = true): ForecastResult {
        val all = trajectory(1_650_000, 3_410_000, 2_900_000, projected)
        return ForecastResult(
            period, today, all, emptyList(), all,
            listOf(
                CategoryForecast("a", "Alpha", null, trajectory(820_000, 1_694_000, 1_100_000, projected)),
                CategoryForecast("b", "Bravo", null, trajectory(410_000, 700_000, 900_000, projected)),
                CategoryForecast("c", "Charlie", null, trajectory(250_000, 516_000, null, projected)),
                CategoryForecast("z", "Zulu", null, trajectory(0, 0, null, projected)),
            ),
            emptyList(), emptyList(), null, emptyList(), null,
        )
    }

    private fun limit(name: String, lim: Long, spent: Long) =
        BoardLimit(name, name, "tabler:dots", Bucket.WANTS, 3, Money(lim), Money.ZERO, Money(spent), RolloverMode.NONE)

    fun speed() = SpendSpeed.track(
        BudgetBoardBuilder.build(
            period,
            today,
            Money(10_000_000),
            BucketPercentages(50, 30, 20, 0),
            listOf(limit("Alpha", 1_100_000, 820_000), limit("Bravo", 400_000, 410_000), limit("Charlie", 460_000, 250_000)),
            emptyList(),
            false,
        ),
        period,
        today,
    )

    /** The running period, with where it is heading. */
    fun running(projected: Boolean = true) = ready(AnalysisPane.EXPENSE_OVERVIEW).copy(forecast = forecast(projected), speed = speed())
}
