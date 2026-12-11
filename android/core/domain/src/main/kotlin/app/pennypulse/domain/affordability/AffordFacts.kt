package app.pennypulse.domain.affordability

import app.pennypulse.domain.behaviour.SpendKind
import app.pennypulse.domain.debt.DebtPosition
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/**
 * The raw facts the engine rebuilds its state from (N5). Plain data only: an adapter in :core:data fills it from the ledger, accounts,
 * budget, debt schedules and settings, so everything under `affordability` stays pure and testable. All money is minor units.
 */
data class AccountFact(
    val id: String,
    val name: String,
    val kind: AccountKind,
    /** Derived balance (ADR-01). Negative when overdrawn; for a card, minus what is owed. */
    val balance: Long,
    val latestAnchorOn: LocalDate?,
    /** A card's payment day of the month. */
    val dueDay: Int? = null,
)

/** A To-review expense: captured but not confirmed, and not yet in the balances. */
data class PendingExpense(val categoryId: String?, val amount: Long, val date: LocalDate)

/**
 * A category and what the Budget page knows of it. [flexibility] is the effective one (override applied, ADR-02);
 * [spentCurrent] is what was spent in it in the current period.
 */
data class CategoryFact(
    val id: String,
    val name: String,
    val bucket: Bucket,
    val flexibility: Int,
    val templateKey: String? = null,
    val hasRecurring: Boolean = false,
    val kind: SpendKind? = null,
    val spentCurrent: Long = 0L,
    /** The category's Debt schedule (P18), if it has one. */
    val debt: DebtPosition? = null,
)

/** One category's limit in one period. [carriedIn] is the rollover (ADR-04); the effective limit is the sum. */
data class LimitLine(val categoryId: String, val limit: Long, val carriedIn: Long = 0L) {
    val effective: Long get() = limit + carriedIn
}

/** A budget period the app knows (the current one, and any later one the user has opened). [lines] empty = no limits set. */
data class BudgetPeriodFact(val span: PeriodSpan, val expectedIncome: Long?, val lines: List<LimitLine>)

/** One logged expense from the last completed periods, used for averages and spike removal. */
data class HistoryEntry(val categoryId: String, val date: LocalDate, val amount: Long)

data class IncomeFacts(
    /** Profile → monthly income. */
    val profileMonthly: Long?,
    /** 1..28 or [app.pennypulse.domain.period.PeriodPlanner.LAST_DAY]. */
    val salaryDay: Int,
    /** Salary-category income logged in the current period. */
    val receivedInCurrent: Long,
    val lastConfirmedSalaryOn: LocalDate? = null,
    /** The salary arrived on a different day than the saved one twice running (N6). The adapter does not detect this yet. */
    val salaryDayDrifted: Boolean = false,
)

/** Between two balance anchors: how many days, what was logged going out, and what the anchors imply was NOT logged. */
data class CaptureSample(val days: Int, val logged: Long, val unlogged: Long)

/** A fixed cost the user confirmed in a facts card ("Gym ₹1,500 on the 5th"), monthly. */
data class ConfirmedItem(val label: String, val categoryId: String?, val amount: Long, val dayOfMonth: Int?, val endsOn: LocalDate? = null)

data class AffordFacts(
    val today: LocalDate,
    val accounts: List<AccountFact>,
    val pending: List<PendingExpense>,
    val categories: List<CategoryFact>,
    /** The current period first (it contains [today]), then any later period that exists. */
    val periods: List<BudgetPeriodFact>,
    /** The last completed periods (up to three), most recent first. */
    val pastPeriods: List<PeriodSpan>,
    val history: List<HistoryEntry>,
    val income: IncomeFacts,
    val capture: List<CaptureSample> = emptyList(),
    val confirmed: List<ConfirmedItem> = emptyList(),
    val reservations: List<Reservation> = emptyList(),
    /** Settings → cushion, if the user saved one. */
    val savedCushion: Long? = null,
    /** The emergency-fund goal's saved amount, if there is one. */
    val emergencyFundSaved: Long? = null,
    /** Days from the first logged entry to today. */
    val dataDepthDays: Int = 0,
) {
    init {
        require(periods.isNotEmpty() && today in periods.first().span) { "afford_current_period" }
    }
}
