package app.pennypulse.core.data.analysis

import androidx.room.withTransaction
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.analysis.AccountTotal
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.analysis.CategoryTotal
import app.pennypulse.domain.analysis.DayTotal
import app.pennypulse.domain.analysis.Label
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AnalysisData(val span: PeriodSpan, val hasPrevious: Boolean, val hasNext: Boolean, val snapshot: AnalysisSnapshot)

/**
 * The Analysis page's read side (S-AN-*). Every aggregate is one SQL `GROUP BY`; nothing loads transactions and loops. Transfers are
 * never counted (their direction is `transfer`), and the page re-queries whenever a transaction, category or account changes.
 */
class AnalysisRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) {
    private val planner = PeriodPlanner(clock)

    fun observe(periodId: String): Flow<AnalysisData?> =
        db.invalidationTracker.createFlow("budget_period", "txn", "category", "account").map { db.withTransaction { load(periodId) } }

    internal suspend fun load(periodId: String): AnalysisData? {
        val all = db.budgetPeriodDao().all()
        val period = all.firstOrNull { it.id == periodId } ?: return null
        val span = PeriodSpan(period.id, LocalDate.parse(period.startsOn), LocalDate.parse(period.endsOn))
        val spans = all.map { PeriodSpan(it.id, LocalDate.parse(it.startsOn), LocalDate.parse(it.endsOn)) }
        val txns = db.txnDao()
        val categories = db.categoryDao().everything().associateBy { it.id }
        val accounts = db.accountDao().everything().associateBy { it.id }
        val categoryLabel = { id: String? -> id?.let { categories[it] }?.let { Label(it.name, it.icon) } ?: Label("", null) }
        val accountLabel = { id: String? -> id?.let { accounts[it] }?.let { Label(it.name, it.icon) } ?: Label("", null) }
        val expenseByCategory = txns.analysisByCategory(periodId, OUT).map { CategoryTotal(it.categoryId, Money(it.totalMinor)) }
        val incomeByCategory = txns.analysisByCategory(periodId, IN).map { CategoryTotal(it.categoryId, Money(it.totalMinor)) }
        val byAccount = txns.analysisByAccount(periodId).map { AccountTotal(it.accountId, Money(it.expenseMinor), Money(it.incomeMinor)) }
        val expenseDays = txns.analysisByDay(periodId, OUT).map { DayTotal(LocalDate.parse(it.day), Money(it.totalMinor)) }
        val incomeDays = txns.analysisByDay(periodId, IN).map { DayTotal(LocalDate.parse(it.day), Money(it.totalMinor)) }
        val expenseRollup = AnalysisMath.rollup(expenseByCategory, categoryLabel)
        val incomeRollup = AnalysisMath.rollup(incomeByCategory, categoryLabel)
        return AnalysisData(
            span = span,
            hasPrevious = all.indexOfFirst { it.id == periodId } > 0,
            hasNext = planner.canNavigateForward(span, spans, LocalDate.now(clock)),
            snapshot = AnalysisSnapshot(
                period = span,
                expense = Money(expenseByCategory.sumOf { it.amount.minor }),
                income = Money(incomeByCategory.sumOf { it.amount.minor }),
                accountRows = AnalysisMath.accountRows(byAccount, accountLabel),
                expenseRollup = expenseRollup,
                incomeRollup = incomeRollup,
                expenseDaily = AnalysisMath.daily(span, expenseDays),
                incomeDaily = AnalysisMath.daily(span, incomeDays),
            ),
        )
    }

    private companion object {
        const val OUT = "out"
        const val IN = "in"
    }
}
