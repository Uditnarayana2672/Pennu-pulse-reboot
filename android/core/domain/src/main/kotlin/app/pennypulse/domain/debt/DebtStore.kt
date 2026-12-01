package app.pennypulse.domain.debt

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.flow.Flow

/** A schedule with what has been spent against it since it was entered. */
data class DebtPosition(val detail: DebtDetail, val spentSinceCreated: Money)

/**
 * Port: the Debt schedules (P18). Owned by the domain, implemented on the main database so the Drive backup carries it. Saving a
 * schedule, or removing one, also brings the derived limits of the current and future periods up to date (DT-C4), in the same
 * transaction. Closed periods never change.
 */
interface DebtStore {
    fun observe(): Flow<List<DebtPosition>>

    suspend fun load(): List<DebtPosition>

    suspend fun find(categoryId: String): DebtPosition?

    /** Writes the schedule after [DebtValidator] has passed, then re-derives the limits. */
    suspend fun save(detail: DebtDetail): PennyResult<Unit>

    /** Soft-deletes the schedule and removes its derived limits from the current period on (DT-C9). */
    suspend fun remove(categoryId: String)
}
