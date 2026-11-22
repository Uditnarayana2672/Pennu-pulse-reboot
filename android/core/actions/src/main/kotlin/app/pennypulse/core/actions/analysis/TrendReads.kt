package app.pennypulse.core.actions.analysis

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/*
 * Analysis reads for the starting workflows (P13 part F, LLD 21 §7.1). Transfers are never counted: the Analysis port leaves them
 * out. Every average and comparison is computed here, in whole paise, never by a model.
 */

private fun spec(
    name: ActionName,
    vararg fields: Pair<String, Sensitivity>,
) = ActionSpec(name, ActionKind.READ, FeatureKey.READS_BASIC, lockSafe = false, outputFields = fields.map { OutputField(it.first, it.second) })

private suspend fun AnalysisReader.snapshot(periodId: String): AnalysisSnapshot? = observe(periodId).first()?.snapshot

/** Spending per account in a period. [name] is the account's name (CORE: the cloud sees `ACCOUNT_n`). */
data class AccountSpend(val name: String, val spent: Money)

/** `spending_by_account` (READ): account names are CORE, amounts PUBLIC. Accounts with no spending are left out. Input: period id. */
class SpendingByAccountAction(private val analysis: AnalysisReader) : Action<String, List<AccountSpend>> {
    override val spec = spec(NAME, "account" to Sensitivity.CORE, "spent" to Sensitivity.PUBLIC)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<List<AccountSpend>> {
        val s = analysis.snapshot(input) ?: return PennyResult.Err(PennyError.NotFound)
        return PennyResult.Ok(s.accountRows.filter { it.expense.minor > 0 }.sortedByDescending { it.expense.minor }.map { AccountSpend(it.name, it.expense) })
    }

    companion object {
        val NAME = ActionName("spending_by_account")
    }
}

/**
 * Spending per day of a period, up to today. Saturday and Sunday are the weekend. Averages are per day that has passed (days of the
 * period up to today, whether anything was spent or not), rounded down to the paisa; zero when no such day has passed.
 */
data class DaySpending(
    val days: List<Pair<LocalDate, Money>>,
    val spent: Money,
    val daysPassed: Int,
    val averagePerDay: Money,
    val weekdayAverage: Money,
    val weekendAverage: Money,
    val busiestDay: LocalDate?,
)

/** `spending_by_day` (READ): all PUBLIC. Input: period id. */
class SpendingByDayAction(private val analysis: AnalysisReader, private val clock: Clock) : Action<String, DaySpending> {
    override val spec =
        spec(
            NAME,
            "days" to Sensitivity.PUBLIC,
            "spent" to Sensitivity.PUBLIC,
            "days_passed" to Sensitivity.PUBLIC,
            "average_per_day" to Sensitivity.PUBLIC,
            "weekday_average" to Sensitivity.PUBLIC,
            "weekend_average" to Sensitivity.PUBLIC,
            "busiest_day" to Sensitivity.PUBLIC,
        )

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<DaySpending> {
        val s = analysis.snapshot(input) ?: return PennyResult.Err(PennyError.NotFound)
        val today = LocalDate.now(clock)
        val last = minOf(s.period.endsOn, today)
        val byDay = s.expenseDaily.associate { it.day to it.amount.minor }
        val passed = if (last.isBefore(s.period.startsOn)) {
            emptyList()
        } else {
            generateSequence(s.period.startsOn) {
                it.plusDays(1)
            }.takeWhile { !it.isAfter(last) }.toList()
        }
        val weekend = passed.filter { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY }
        val weekdays = passed - weekend.toSet()
        fun average(days: List<LocalDate>) = if (days.isEmpty()) 0L else days.sumOf { byDay[it] ?: 0L } / days.size
        val spent = passed.sumOf { byDay[it] ?: 0L }
        val busiest = passed.filter { (byDay[it] ?: 0L) > 0 }.maxByOrNull { byDay.getValue(it) }
        return PennyResult.Ok(
            DaySpending(
                days = passed.map { it to Money(byDay[it] ?: 0L) },
                spent = Money(spent),
                daysPassed = passed.size,
                averagePerDay = Money(average(passed)),
                weekdayAverage = Money(average(weekdays)),
                weekendAverage = Money(average(weekend)),
                busiestDay = busiest,
            ),
        )
    }

    companion object {
        val NAME = ActionName("spending_by_day")
    }
}

/** One category (or all spending when [category] is null) over the last [months] periods, oldest first. */
data class TrendQuery(val category: String? = null, val months: Int = DEFAULT_MONTHS) {
    companion object {
        const val DEFAULT_MONTHS = 6
        const val MAX_MONTHS = 12
    }
}

/**
 * [points] are (period start, spent), oldest first; only periods that exist are listed. The last one is the CURRENT period, still in
 * progress ([thisSoFar]), so it is never compared with complete periods: [trend] compares the last complete period ([lastComplete])
 * with the average of the complete periods before it ([previousAverage]), UP or DOWN when it differs by more than a tenth, else SAME;
 * null with fewer than two complete periods. (Comparing a month that is only a few days old with whole months would call every
 * category "down" at the start of every month.)
 */
data class CategoryTrend(
    val category: String?,
    val points: List<Pair<LocalDate, Money>>,
    val previousAverage: Money,
    val trend: Trend?,
    val lastComplete: Money? = null,
    val thisSoFar: Money? = null,
)

/** `category_trend` (READ): all PUBLIC (expense amounts and category names are). */
class CategoryTrendAction(private val periods: PeriodNavigator, private val analysis: AnalysisReader) : Action<TrendQuery, CategoryTrend> {
    override val spec = spec(
        NAME,
        "category" to Sensitivity.PUBLIC,
        "points" to Sensitivity.PUBLIC,
        "previous_average" to Sensitivity.PUBLIC,
        "last_complete" to Sensitivity.PUBLIC,
        "trend" to Sensitivity.PUBLIC,
    )

    override suspend fun run(
        input: TrendQuery,
        ctx: ActionContext,
    ): PennyResult<CategoryTrend> {
        val months = input.months.coerceIn(2, TrendQuery.MAX_MONTHS)
        val current = periods.prepareCurrent()
        val ids = mutableListOf(current)
        while (ids.size < months) ids += periods.previousPeriodId(ids.last()) ?: break
        var name = input.category
        // (period id, period start, spent), oldest first.
        val rows = ids.asReversed().mapNotNull { id ->
            val s = analysis.snapshot(id) ?: return@mapNotNull null
            val spent = if (input.category == null) {
                s.expense
            } else {
                val share =
                    s.expenseRollup.shares.firstOrNull { it.key == input.category }
                        ?: s.expenseRollup.shares.firstOrNull { it.name.equals(input.category, ignoreCase = true) }
                share?.let { name = it.name }
                share?.amount ?: Money.ZERO
            }
            Triple(id, s.period.startsOn, spent)
        }
        if (rows.isEmpty()) return PennyResult.Err(PennyError.NotFound)
        val complete = rows.filter { it.first != current }
        val earlier = complete.dropLast(1)
        val average = if (earlier.isEmpty()) 0L else earlier.sumOf { it.third.minor } / earlier.size
        val last = complete.lastOrNull()?.third
        val trend = when {
            last == null || earlier.isEmpty() -> null
            last.minor * TENTHS > average * (TENTHS + 1) -> Trend.UP
            last.minor * TENTHS < average * (TENTHS - 1) -> Trend.DOWN
            else -> Trend.SAME
        }
        val soFar = rows.firstOrNull { it.first == current }?.third
        return PennyResult.Ok(CategoryTrend(name, rows.map { it.second to it.third }, Money(average), trend, last, soFar))
    }

    companion object {
        val NAME = ActionName("category_trend")
        private const val TENTHS = 10L
    }
}
