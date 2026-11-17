package app.pennypulse.domain.port

import app.pennypulse.domain.budget.RecordsView
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.flow.Flow

/** The Records page's read side (S-RE-1..S-RE-6). Emits null when the period does not exist. */
interface RecordsReader {
    fun observe(periodId: String): Flow<RecordsView?>
}

/** Soft-deletes a transaction; either leg of a transfer removes both (S-RE-10). Called only by `delete_transaction`. */
interface TransactionDeleter {
    suspend fun deleteTransaction(id: String): PennyResult<Unit>
}
