package app.pennypulse.feature.analysis

import app.pennypulse.core.data.analysis.AnalysisData
import app.pennypulse.domain.analysis.AccountTotal
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.analysis.CategoryTotal
import app.pennypulse.domain.analysis.DayTotal
import app.pennypulse.domain.analysis.Label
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
    ): AnalysisData {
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
        return AnalysisData(period, hasPrevious = true, hasNext = true, snapshot = snap)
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

    fun ready(pane: AnalysisPane, data: AnalysisData = data()) = AnalysisUiState(AnalysisLoad.Ready(data), pane)
}
