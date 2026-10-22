package app.pennypulse.domain.analysis

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/** One row of the category aggregate, already resolved through `merged_into_category_id` (ADR-11). A null id is "no category". */
data class CategoryTotal(val categoryId: String?, val amount: Money)

/** One row of the account aggregate. A null id is a transaction with no account (C-28). */
data class AccountTotal(val accountId: String?, val expense: Money, val income: Money)

data class DayTotal(val day: LocalDate, val amount: Money)

/** How the page names a category or account (deleted and archived rows keep their stored name). A blank name means "none": the page words it. */
data class Label(val name: String, val icon: String?)

/** [hundredths] is the share in hundredths of a percent: 6267 is 62.67%. The shares of one rollup add up to exactly 10000. */
data class CategoryShare(val key: String?, val name: String, val icon: String?, val amount: Money, val hundredths: Int)

/** The merged "Other (n)" slice has an empty [label] and [otherCount] = n; the page supplies the words. */
data class DonutSlice(val label: String, val amount: Money, val hundredths: Int, val colorIndex: Int, val otherCount: Int = 0) {
    val isOther: Boolean get() = otherCount > 0
}

data class Rollup(val total: Money, val shares: List<CategoryShare>, val slices: List<DonutSlice>) {
    val isEmpty: Boolean get() = total.isZero
}

data class AccountRow(val key: String?, val name: String, val icon: String?, val expense: Money, val income: Money)

data class DayValue(val day: LocalDate, val amount: Money)

/** [intensity] is 0 for an empty day, otherwise 1..5 relative to the period's own busiest day. */
data class CalendarCell(val day: LocalDate?, val amount: Money, val intensity: Int, val showMonth: Boolean)

data class AnalysisSnapshot(
    val period: PeriodSpan,
    val expense: Money,
    val income: Money,
    val accountRows: List<AccountRow>,
    val expenseRollup: Rollup,
    val incomeRollup: Rollup,
    val expenseDaily: List<DayValue>,
    val incomeDaily: List<DayValue>,
) {
    /** Income minus expense; negative when the period overspent. */
    val total: Money get() = income - expense
    val isEmpty: Boolean get() = expense.isZero && income.isZero
}
