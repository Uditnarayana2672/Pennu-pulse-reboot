package app.pennypulse.core.data.accounts

import androidx.room.withTransaction
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.database.entity.BalanceAnchorEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.accounts.AccountBalanceCalculator
import app.pennypulse.domain.accounts.AccountMovement
import app.pennypulse.domain.accounts.AccountRules
import app.pennypulse.domain.accounts.BalanceObservation
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class AccountRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) {
    fun observeAccountsWithBalances(): Flow<List<AccountWithBalance>> =
        db.invalidationTracker.createFlow("account", "balance_anchor", "txn").map {
            db.withTransaction {
                val at = Instant.now(clock)
                db.accountDao().allLive().map { account ->
                    AccountWithBalance(account, balanceAt(account.id, at), db.txnDao().liveAccountRowCount(account.id))
                }
            }
        }

    /** Event-time balance using current transaction rows, not historical edit versions. */
    suspend fun getDerivedBalance(accountId: String, at: Instant = Instant.now(clock)): Long = db.withTransaction {
        liveAccount(accountId)
        balanceAt(accountId, at)
    }

    suspend fun save(id: String?, name: String, icon: String, type: String, balanceMinor: Long?): String = db.serializedTransaction {
        val existing = id?.let { liveAccount(it) }
        val normalized = AccountRules.normalizedName(name)
        AccountRules.validateType(type, existing?.type)
        if (existing == null) requireNotNull(balanceMinor) { "Opening balance is required when creating an account" }
        if (existing?.isArchived != true) requireUniqueName(normalized, id)
        val stamp = Instant.now(clock).toDbTime()
        val at = Instant.parse(stamp)
        val accountId = existing?.id ?: ids.newId()
        // Freeze evidence before adding the new observation, without creating a transaction.
        val estimate = if (existing != null && balanceMinor != null) balanceAt(accountId, at) else null
        val gap = if (estimate != null) Math.subtractExact(requireNotNull(balanceMinor), estimate) else null
        if (existing == null) {
            db.accountDao().insert(
                AccountEntity(
                    id = accountId, userId = LocalUser.ID, name = name.trim(), nameNormalized = normalized,
                    type = type, icon = icon, sortOrder = db.accountDao().allLive().size, createdAt = stamp, updatedAt = stamp,
                ),
            )
        } else {
            db.accountDao().update(
                existing.copy(
                    name = name.trim(),
                    nameNormalized = normalized,
                    icon = icon,
                    type = type,
                    updatedAt = stamp,
                    version = Math.incrementExact(existing.version),
                ),
            )
        }
        if (balanceMinor != null) {
            db.balanceAnchorDao().insert(
                BalanceAnchorEntity(
                    id = ids.newId(), userId = existing?.userId ?: LocalUser.ID, accountId = accountId,
                    amountMinor = balanceMinor, observedAt = stamp, observedOnLocal = at.atZone(clock.zone).toLocalDate().toString(),
                    source = if (existing == null) "opening" else "manual", isOpening = existing == null,
                    estimatedAtTimeMinor = estimate, gapMinor = gap, createdAt = stamp,
                ),
            )
        }
        accountId
    }

    suspend fun archiveAccount(accountId: String): Unit = db.serializedTransaction {
        val account = liveAccount(accountId)
        if (!account.isArchived) {
            val stamp = Instant.now(clock).toDbTime()
            db.accountDao().update(account.copy(isArchived = true, archivedAt = stamp, updatedAt = stamp, version = Math.incrementExact(account.version)))
        }
    }

    suspend fun restoreAccount(accountId: String): Unit = db.serializedTransaction {
        val account = liveAccount(accountId)
        if (account.isArchived) {
            requireUniqueName(account.nameNormalized, accountId)
            check(!account.isDefault || db.accountDao().allLive().none { it.id != accountId && !it.isArchived && it.isDefault }) {
                "Another active account is already the default"
            }
            db.accountDao().update(
                account.copy(isArchived = false, archivedAt = null, updatedAt = Instant.now(clock).toDbTime(), version = Math.incrementExact(account.version)),
            )
        }
    }

    suspend fun deleteAccount(accountId: String): Unit = db.serializedTransaction {
        val account = liveAccount(accountId)
        AccountRules.requireUnreferenced(db.txnDao().accountRowCount(accountId))
        val stamp = Instant.now(clock).toDbTime()
        db.accountDao().update(account.copy(deletedAt = stamp, updatedAt = stamp, version = Math.incrementExact(account.version)))
    }

    private suspend fun liveAccount(id: String): AccountEntity =
        checkNotNull(db.accountDao().get(id)?.takeIf { it.deletedAt == null }) { "Account does not exist or has been deleted: $id" }

    private suspend fun requireUniqueName(normalized: String, exceptId: String?) {
        require(db.accountDao().allLive().none { it.id != exceptId && !it.isArchived && it.nameNormalized == normalized }) {
            "An active account named '$normalized' already exists"
        }
    }

    private suspend fun balanceAt(accountId: String, at: Instant): Long = AccountBalanceCalculator.calculateAt(
        db.balanceAnchorDao().forAccount(accountId).map { BalanceObservation(it.amountMinor, Instant.parse(it.observedAt)) },
        db.txnDao().forAccount(accountId).map {
            AccountMovement(
                it.amountMinor,
                it.direction,
                Instant.parse(it.occurredAt),
                it.transferRole,
                it.deletedAt != null,
            )
        },
        at,
    )
}

data class AccountWithBalance(val account: AccountEntity, val balanceMinor: Long, val transactionCount: Int)
