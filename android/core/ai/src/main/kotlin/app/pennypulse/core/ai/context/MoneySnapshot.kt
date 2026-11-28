package app.pennypulse.core.ai.context

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.analysis.GetIncomeAction
import app.pennypulse.core.actions.analysis.GetSpendingAction
import app.pennypulse.core.actions.analysis.IncomeReport
import app.pennypulse.core.actions.analysis.RankedCategory
import app.pennypulse.core.actions.analysis.SpendingQuery
import app.pennypulse.core.actions.analysis.SpendingReport
import app.pennypulse.core.actions.analysis.TopCategoriesAction
import app.pennypulse.core.actions.analysis.TopCategoriesQuery
import app.pennypulse.core.actions.behaviour.DiagnoseSpendingAction
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.DaysLeftInPeriodAction
import app.pennypulse.core.actions.budget.DaysLeftReport
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SafeToSpendQuery
import app.pennypulse.core.actions.budget.SafeToSpendReport
import app.pennypulse.core.actions.categories.ListCategoriesAction
import app.pennypulse.core.actions.records.LastEntriesAction
import app.pennypulse.core.actions.records.LedgerCompare
import app.pennypulse.core.actions.records.LedgerQuery
import app.pennypulse.core.actions.records.LedgerReport
import app.pennypulse.core.actions.records.QueryLedgerAction
import app.pennypulse.core.actions.records.TransactionHit
import app.pennypulse.core.actions.review.StreakStatus
import app.pennypulse.core.actions.review.StreakStatusAction
import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.HabitForecast
import app.pennypulse.domain.behaviour.PaceVerdict
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.result.getOrNull
import app.pennypulse.domain.review.ReviewMarks
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the snapshot says about how money is spent (LLD 23 §11.4), so "any habits I should know about?" needs no loop: the habit
 * with the largest month-end total, the fixed payments paid or still due, and how much of the period was observed.
 */
data class SpendingHabits(
    val topHabit: HabitForecast?,
    val committedPaid: List<String>,
    val committedDue: List<String>,
    val observedDays: Int,
    val days: Int,
    val periodEnd: LocalDate,
) {
    companion object {
        /** The engine call these come from: where the running period is heading. */
        val QUESTION = QuestionFrame(asks = setOf(SpendAsk.FORECAST))

        fun of(analysis: Analysis): SpendingHabits? {
            val period = analysis.window.budget ?: return null
            return SpendingHabits(
                analysis.forecast?.habits?.firstOrNull { !it.hidden },
                analysis.verdicts.filter { it.verdict == PaceVerdict.PAID }.map { it.name },
                analysis.verdicts.filter { it.verdict == PaceVerdict.DUE }.map { it.name },
                analysis.coverage.observed,
                analysis.coverage.days,
                period.endsOn,
            )
        }
    }
}

/** The same action results serve the existing local templates and the masked C5 layer. */
data class SnapshotFacts(
    val asOf: Instant,
    val period: PeriodSpan,
    val days: DaysLeftReport?,
    val spending: SpendingReport?,
    val changeHundredths: Long?,
    val income: IncomeReport?,
    val safe: SafeToSpendReport?,
    val pace: BudgetPaceReport?,
    val withoutLimit: Int?,
    val top: List<RankedCategory>,
    val recent: List<TransactionHit>,
    val streak: StreakStatus?,
    val toReview: Int,
    val completePeriods: Int,
    val behaviour: SpendingHabits? = null,
) {
    fun read(action: ActionName, input: Any?): Any? = when (action) {
        StreakStatusAction.NAME -> streak.takeIf { input == Unit }
        SafeToSpendAction.NAME -> safe.takeIf { input == SafeToSpendQuery() }
        DaysLeftInPeriodAction.NAME -> days.takeIf { input == period.id }
        GetSpendingAction.NAME -> spending.takeIf { input == SpendingQuery(period.id) }
        BudgetPaceAction.NAME -> pace.takeIf { input == period.id }
        else -> null
    }
}

/** Session cache. Every action write and local day boundary makes outstanding reads stale. */
class MoneySnapshot(
    private val executor: ActionExecutor,
    private val ledger: LedgerReader,
    private val periods: PeriodNavigator,
    private val review: ReviewMarks,
    private val clock: Clock,
    private val lock: AppLockState,
) {
    private data class Cached(val today: LocalDate, val revision: Long, val facts: SnapshotFacts)

    private val mutex = Mutex()
    private var cached: Cached? = null

    suspend fun current(): PennyResult<SnapshotFacts> = mutex.withLock {
        if (lock.isLocked()) {
            cached = null
            return@withLock PennyResult.Err(PennyError.Locked)
        }
        val today = LocalDate.now(clock)
        val writes = executor.writeState
        if (writes.active != 0) return@withLock PennyResult.Err(PennyError.Unavailable(retryable = true))
        cached?.takeIf { it.today == today && it.revision == writes.revision && today in it.facts.period }?.let {
            return@withLock PennyResult.Ok(it.facts)
        }
        val facts = load(today) ?: return@withLock PennyResult.Err(PennyError.NotFound)
        if (lock.isLocked()) return@withLock PennyResult.Err(PennyError.Locked)
        if (executor.writeState != writes || LocalDate.now(clock) != today) return@withLock PennyResult.Err(PennyError.Unavailable(retryable = true))
        cached = Cached(today, writes.revision, facts)
        PennyResult.Ok(facts)
    }

    private suspend fun load(today: LocalDate): SnapshotFacts? {
        var history = ledger.history()
        if (history.periods.isEmpty()) return null
        if (history.periods.none { today in it }) {
            periods.prepareCurrent()
            history = ledger.history()
        }
        val period = history.periods.firstOrNull { today in it } ?: return null
        val id = period.id
        val days = read<DaysLeftReport>(DaysLeftInPeriodAction.NAME, id)
        val spending = read<SpendingReport>(GetSpendingAction.NAME, SpendingQuery(id))
        val comparison = read<LedgerReport>(QueryLedgerAction.NAME, LedgerQuery(today, compare = LedgerCompare.SAME_POINT_LAST_PERIOD, includeReview = true))
        val income = read<IncomeReport>(GetIncomeAction.NAME, id)
        val safe = read<SafeToSpendReport>(SafeToSpendAction.NAME, SafeToSpendQuery())
        val pace = read<BudgetPaceReport>(BudgetPaceAction.NAME, id)
        val categories = read<List<CategoryWithStats>>(ListCategoriesAction.NAME, CategoryKind.EXPENSE)
        val unlimited = categories?.map { it.category }?.count { !it.archived && it.bucket?.isBudgetable == true }
        val limited = pace?.categories?.count { it.status != BudgetStatus.NoLimit }
        val without = if (unlimited != null && limited != null) (unlimited - limited).coerceAtLeast(0) else null
        val top = read<List<RankedCategory>>(TopCategoriesAction.NAME, TopCategoriesQuery(id)).orEmpty()
        val recent = read<List<TransactionHit>>(LastEntriesAction.NAME, 5).orEmpty()
        val streak = read<StreakStatus>(StreakStatusAction.NAME, Unit)
        val behaviour = read<Analysis>(DiagnoseSpendingAction.NAME, SpendingHabits.QUESTION)?.let(SpendingHabits::of)
        return SnapshotFacts(
            clock.instant(), period, days, spending, comparison?.comparison?.changeHundredths, income, safe, pace,
            without, top, recent, streak, review.observe().first().size, history.periods.count { it.endsOn < today }, behaviour,
        )
    }

    private suspend fun <T> read(action: ActionName, input: Any?): T? =
        if (lock.isLocked()) null else executor.run<T>(action, input, ActionContext(Channel.AGENT, locked = false)).getOrNull()
}
