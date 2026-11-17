package app.pennypulse.domain.port

import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.IncomeSplitChange
import app.pennypulse.domain.budget.LimitChange
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.budget.LimitSeed
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.flow.Flow

/** The Budget page's board for one period, and what the limit sheet opens with. */
interface BudgetBoardReader {
    fun observeBoard(periodId: String): Flow<BoardView?>

    /** Null when the category has gone. */
    suspend fun limitSeed(key: LimitKey): LimitSeed?
}

/**
 * Budget writes, each scoped to ONE open period (D4: one Room transaction each). Called only by the budget actions.
 * A closed period comes back as `Conflict(CLOSED_PERIOD)`; a broken rule as `Validation` keyed by [app.pennypulse.domain.budget.BudgetProblem].
 */
interface BudgetWriter {
    suspend fun setLimit(change: LimitChange): PennyResult<Unit>

    suspend fun clearLimit(key: LimitKey): PennyResult<Unit>

    /** "Set budget from last month": returns how many limits were copied. */
    suspend fun copyPlanFromPrevious(periodId: String): PennyResult<Int>

    suspend fun setIncomeSplit(change: IncomeSplitChange): PennyResult<Unit>
}
