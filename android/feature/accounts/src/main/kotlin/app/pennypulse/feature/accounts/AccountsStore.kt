package app.pennypulse.feature.accounts

import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.accounts.AccountWithBalance
import kotlinx.coroutines.flow.Flow

/** Feature-local seam for testing suspended UI operations without changing the shared repository. */
internal interface AccountsStore {
    fun observeAccountsWithBalances(): Flow<List<AccountWithBalance>>
    suspend fun save(id: String?, name: String, icon: String, type: String, balanceMinor: Long?): String
    suspend fun archiveAccount(id: String)
    suspend fun restoreAccount(id: String)
    suspend fun deleteAccount(id: String)
}

internal class RepositoryAccountsStore(private val repository: AccountRepository) : AccountsStore {
    override fun observeAccountsWithBalances() = repository.observeAccountsWithBalances()
    override suspend fun save(id: String?, name: String, icon: String, type: String, balanceMinor: Long?) =
        repository.save(id, name, icon, type, balanceMinor)
    override suspend fun archiveAccount(id: String) = repository.archiveAccount(id)
    override suspend fun restoreAccount(id: String) = repository.restoreAccount(id)
    override suspend fun deleteAccount(id: String) = repository.deleteAccount(id)
}
