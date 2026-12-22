package app.pennypulse.core.data.accounts

import androidx.room.withTransaction
import app.pennypulse.core.data.adapterEdge
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.database.entity.BalanceAnchorEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.accounts.Account
import app.pennypulse.domain.accounts.AccountBalanceCalculator
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.accounts.AccountMovement
import app.pennypulse.domain.accounts.AccountProblem
import app.pennypulse.domain.accounts.AccountRules
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.accounts.BalanceObservation
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.AccountWriter
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class AccountRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) :
    AccountReader,
    AccountWriter {
    override fun observeAccountsWithBalances(): Flow<List<AccountWithBalance>> =
        db.invalidationTracker.createFlow("account", "balance_anchor", "txn").map {
            db.withTransaction {
                val at = Instant.now(clock)
                db.accountDao().allLive().map { account ->
                    AccountWithBalance(account.toDomain(), balanceAt(account.id, at), db.txnDao().liveAccountRowCount(account.id))
                }
            }
        }

    /** Event-time balance using current transaction rows, not historical edit versions. */
    suspend fun getDerivedBalance(accountId: String, at: Instant = Instant.now(clock)): Long = db.withTransaction {
        liveAccount(accountId)
        balanceAt(accountId, at)
    }

    @Suppress("LongParameterList")
    suspend fun save(id: String?, name: String, icon: String, type: String, balanceMinor: Long?, primary: Boolean? = null): String = db.serializedTransaction {
        val existing = id?.let { liveAccount(it) }
        val normalized = AccountRules.normalizedName(name)
        AccountRules.validateType(type, existing?.type)
        if (existing == null && balanceMinor == null) {
            throw AccountProblem.OPENING_BALANCE_REQUIRED.input("Opening balance is required when creating an account")
        }
        if (existing?.isArchived != true) requireUniqueName(normalized, id)
        val stamp = Instant.now(clock).toDbTime()
        val at = Instant.parse(stamp)
        val accountId = existing?.id ?: ids.newId()
        // Freeze evidence before adding the new observation, without creating a transaction.
        val estimate = if (existing != null && balanceMinor != null) balanceAt(accountId, at) else null
        val gap = if (estimate != null && balanceMinor != null) Math.subtractExact(balanceMinor, estimate) else null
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
        if (primary != null) setPrimary(accountId, primary, stamp)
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
            // An archived account can't be where entries go by default.
            db.accountDao().update(
                account.copy(isArchived = true, isDefault = false, archivedAt = stamp, updatedAt = stamp, version = Math.incrementExact(account.version)),
            )
        }
    }

    suspend fun restoreAccount(accountId: String): Unit = db.serializedTransaction {
        val account = liveAccount(accountId)
        if (account.isArchived) {
            requireUniqueName(account.nameNormalized, accountId)
            if (account.isDefault && db.accountDao().allLive().any { it.id != accountId && !it.isArchived && it.isDefault }) {
                throw AccountProblem.DEFAULT_TAKEN.state("Another active account is already the default")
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

    // AccountWriter (P8 part E): the methods above keep their logic; these return results instead of throwing (S1-C5).
    override suspend fun saveAccount(draft: AccountDraft): PennyResult<String> =
        adapterEdge { save(draft.id, draft.name, draft.icon, draft.type, draft.balanceMinor, draft.primary) }

    override suspend fun archive(id: String): PennyResult<Unit> = adapterEdge { archiveAccount(id) }

    override suspend fun restore(id: String): PennyResult<Unit> = adapterEdge { restoreAccount(id) }

    override suspend fun delete(id: String): PennyResult<Unit> = adapterEdge { deleteAccount(id) }

    /** One primary account at most (index `account_one_default`): the old one is cleared first, in the same transaction. */
    private suspend fun setPrimary(accountId: String, primary: Boolean, stamp: String) {
        val all = db.accountDao().allLive()
        if (primary) {
            all.filter { it.id != accountId && it.isDefault }.forEach {
                db.accountDao().update(it.copy(isDefault = false, updatedAt = stamp, version = Math.incrementExact(it.version)))
            }
        }
        val self = all.first { it.id == accountId }
        if (self.isDefault != primary && !(primary && self.isArchived)) {
            db.accountDao().update(self.copy(isDefault = primary, updatedAt = stamp, version = Math.incrementExact(self.version)))
        }
    }

    private suspend fun liveAccount(id: String): AccountEntity =
        db.accountDao().get(id)?.takeIf { it.deletedAt == null }
            ?: throw AccountProblem.NOT_FOUND.state("Account does not exist or has been deleted: $id", id)

    private suspend fun requireUniqueName(normalized: String, exceptId: String?) {
        if (db.accountDao().allLive().any { it.id != exceptId && !it.isArchived && it.nameNormalized == normalized }) {
            throw AccountProblem.NAME_TAKEN.input("An active account named '$normalized' already exists", normalized)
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

/** The screen's view of a Room row (P8 part B). */
private fun AccountEntity.toDomain() = Account(id, name, type, icon, isArchived, isPrimary = isDefault && !isArchived)
