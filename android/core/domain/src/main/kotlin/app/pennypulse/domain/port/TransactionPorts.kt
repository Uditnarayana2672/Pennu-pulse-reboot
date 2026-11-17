package app.pennypulse.domain.port

import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.budget.TxnPrefill
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.flow.Flow

/** Every live account with its derived balance (ADR-01), for the logger's pickers and the Accounts page. */
interface AccountReader {
    fun observeAccountsWithBalances(): Flow<List<AccountWithBalance>>
}

/**
 * Account writes (P8 part E). Called only by the account actions. Create and update are one call, as the dialog saves name, icon and a
 * changed balance in one tap and one Room transaction (Phase 0, point 2: no separate `correct_balance`). Broken rules come back as
 * `Validation` keyed by [app.pennypulse.domain.accounts.AccountProblem].
 */
interface AccountWriter {
    /** Returns the account's id. */
    suspend fun saveAccount(draft: AccountDraft): PennyResult<String>

    suspend fun archive(id: String): PennyResult<Unit>

    suspend fun restore(id: String): PennyResult<Unit>

    /** Soft delete; refused while any transaction points at it. */
    suspend fun delete(id: String): PennyResult<Unit>
}

/**
 * Saves and edits transactions, expense, income and transfer alike (D4: one Room transaction each). Called only by
 * `log_transaction` and `edit_transaction`. A broken rule comes back as `Validation` keyed by [app.pennypulse.domain.budget.TransactionProblem].
 */
interface TransactionWriter {
    suspend fun saveTransaction(draft: TransactionDraft): PennyResult<SaveSummary>

    suspend fun editTransaction(
        id: String,
        edit: TxnEdit,
    ): PennyResult<Unit>
}

/** A stored transaction as the logger opens it for editing; null when it has gone. */
interface TransactionLookup {
    suspend fun prefill(id: String): TxnPrefill?
}
