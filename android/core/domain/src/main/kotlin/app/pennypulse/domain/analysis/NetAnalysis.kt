package app.pennypulse.domain.analysis

import app.pennypulse.domain.behaviour.LinkSide
import app.pennypulse.domain.behaviour.Recoveries
import app.pennypulse.domain.money.Money

/**
 * One period's totals as chat says them (P17 part H, Udit: chat only): spending at personal cost, and income without what settled a
 * payment. The Analysis page keeps the recorded figures.
 */
object NetAnalysis {
    fun of(snapshot: AnalysisSnapshot, links: Recoveries): AnalysisSnapshot {
        val payments = links.counted.filter { it.spent.date in snapshot.period }.map { it.spent to it.amount }
        val income = links.counted.filter { it.back.date in snapshot.period }.map { it.back to it.amount }
        if (payments.isEmpty() && income.isEmpty()) return snapshot
        val expenseRollup = rollup(snapshot.expenseRollup, payments)
        val incomeRollup = rollup(snapshot.incomeRollup, income)
        return snapshot.copy(
            expense = less(snapshot.expense, payments.map { it.second }),
            income = less(snapshot.income, income.map { it.second }),
            accountRows = snapshot.accountRows.map { row ->
                row.copy(
                    expense = less(row.expense, payments.filter { it.first.accountId == row.key }.map { it.second }),
                    income = less(row.income, income.filter { it.first.accountId == row.key }.map { it.second }),
                )
            }.filter { !it.expense.isZero || !it.income.isZero },
            expenseRollup = expenseRollup,
            incomeRollup = incomeRollup,
            expenseDaily = daily(snapshot.expenseDaily, payments),
            incomeDaily = daily(snapshot.incomeDaily, income),
        )
    }

    private fun less(total: Money, taken: List<Money>) = (total - Money(taken.sumOf { it.minor })).coerceAtLeast(Money.ZERO)

    private fun daily(days: List<DayValue>, taken: List<Pair<LinkSide, Money>>) =
        days.map { day -> day.copy(amount = less(day.amount, taken.filter { it.first.date == day.day }.map { it.second })) }

    private fun rollup(rollup: Rollup, taken: List<Pair<LinkSide, Money>>): Rollup {
        val totals = rollup.shares.map { share ->
            CategoryTotal(share.key, less(share.amount, taken.filter { it.first.categoryId == share.key }.map { it.second }))
        }
        val labels = rollup.shares.associate { it.key to Label(it.name, it.icon) }
        return AnalysisMath.rollup(totals) { labels.getValue(it) }
    }
}
