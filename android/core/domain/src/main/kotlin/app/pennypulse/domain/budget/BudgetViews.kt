package app.pennypulse.domain.budget

import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan

/** One screenful for the Budget page (was `BoardData` in :core:data, P8 part C). */
data class BoardView(
    val periodId: String,
    val span: PeriodSpan,
    val closed: Boolean,
    val isCurrent: Boolean,
    val hasPrevious: Boolean,
    /** S-BU-1 / C-15: forward is allowed from the current period or any earlier one, never from the +1 period. */
    val hasNext: Boolean,
    val percentages: BucketPercentages,
    val model: BoardModel,
    /** Starts after today (P7 §0.5): "An upcoming period. Limits you set here start when it begins." */
    val isUpcoming: Boolean = false,
    /** "Set budget from last month" is offered: this period has no limits and the one before it has some. */
    val canCopyPrevious: Boolean = false,
    /** The limits came from "Set budget from last month". */
    val copiedFromPrevious: Boolean = false,
    /** The Debt section (P18): every Debt category, with what is due. Its limits are also among [model]'s rows; the screen shows them here only. */
    val debts: List<app.pennypulse.domain.debt.DebtRow> = emptyList(),
)

/** What the limit sheet opens with. */
data class LimitSeed(
    val categoryId: String,
    val name: String,
    val icon: String,
    val bucket: Bucket,
    val exists: Boolean,
    val limit: Money?,
    val rollover: RolloverMode,
    val flexibility: Int,
    val categoryFlexibility: Int,
)

/** Which limit: one category in one period. */
data class LimitKey(val periodId: String, val categoryId: String)

/**
 * A limit to create or update (S-BU-8/9/13). [rollover] null keeps the stored mode and cap (ADR-04); [flexibility] is written as
 * `budget_limit.flexibility_override`, never to the category (ADR-02).
 */
data class LimitChange(val key: LimitKey, val limit: Money, val rollover: RolloverMode?, val flexibility: Int?)

/** This period's expected income and bucket split (S-BU-3). */
data class IncomeSplitChange(val periodId: String, val income: Money, val percentages: BucketPercentages)

/** A budget rule the user broke, as the key a [app.pennypulse.domain.result.PennyError.Validation] carries under [FIELD]. */
enum class BudgetProblem(val key: String) {
    LIMIT_RANGE("budget_limit_range"),
    FLEXIBILITY_RANGE("budget_flexibility_range"),
    CATEGORY_NOT_FOUND("budget_category_not_found"),
    ALREADY_HAS_LIMITS("budget_already_has_limits"),
    NO_PREVIOUS_PERIOD("budget_no_previous_period"),
    PERIOD_NOT_FOUND("budget_period_not_found"),
    INCOME_RANGE("budget_income_range"),
    PERCENTAGES_INVALID("budget_percentages_invalid"),
    ;

    companion object {
        const val FIELD = "budget"

        fun fromKey(key: String?): BudgetProblem? = entries.firstOrNull { it.key == key }
    }
}

/** The [app.pennypulse.domain.result.PennyError.Conflict] reason for a write to a closed period: closed periods never change. */
const val CLOSED_PERIOD = "closed_period"
