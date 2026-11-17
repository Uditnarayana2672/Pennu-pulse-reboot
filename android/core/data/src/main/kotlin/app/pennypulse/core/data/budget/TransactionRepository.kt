package app.pennypulse.core.data.budget

import androidx.room.withTransaction
import app.pennypulse.core.data.adapterEdge
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.TransactionDates
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject

/** Everything the + page collects for one save. [id] is the client-generated UUID that makes the save idempotent (C-30). */
data class TransactionDraft(
    val id: String,
    val mode: AddMode,
    val amount: Money,
    val categoryId: String? = null,
    /** "Paid from" for an expense, "Into" for income. Optional (C-28). */
    val accountId: String? = null,
    val fromAccountId: String? = null,
    val toAccountId: String? = null,
    /** Null means today. */
    val date: LocalDate? = null,
    val note: String? = null,
    val entryDurationMs: Int? = null,
    val editedBeforeSave: Boolean = false,
)

/** What the toast after saving needs (S-AD-14). [remaining] is null when the category has no limit in that period. */
data class SaveSummary(
    val mode: AddMode,
    val amount: Money,
    val categoryName: String?,
    val accountName: String?,
    val toAccountName: String?,
    val remaining: Money?,
    val streak: Int,
    /** True when this id had already been saved: nothing was written the second time. */
    val duplicate: Boolean,
)

/**
 * What an edit in the logger can change (S-RE-8, P7). For a transfer [categoryId] and [accountId] do not apply; [amount], [date],
 * [note] apply to both legs (C-25) and [fromAccountId] / [toAccountId] re-point them. The bucket is not chosen: it follows the
 * category (see [TransactionRepository.edit]). Merchant, why and instrument are no longer captured and an edit leaves them alone.
 */
data class TxnEdit(
    val amount: Money,
    val categoryId: String?,
    val date: LocalDate,
    val note: String?,
    val accountId: String?,
    val fromAccountId: String? = null,
    val toAccountId: String? = null,
)

/** A stored transaction as the logger opens it in edit mode (P7 §0.2.1). For a transfer, [from] and [to] are the two legs' accounts. */
data class TxnPrefill(
    val id: String,
    val mode: AddMode,
    val amount: Money,
    val categoryId: String?,
    val accountId: String?,
    val fromAccountId: String?,
    val toAccountId: String?,
    val date: LocalDate,
    val note: String?,
)

class TransactionRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) : TransactionDeleter {
    private val periods = PeriodService(db, clock, ids)

    /**
     * D4: ONE Room transaction. Replay check -> validate -> resolve or materialise the period for the DATE -> insert row(s) with the
     * bucket frozen -> upsert habit_log -> evaluate the streak. No account balance is written: it is derived (ADR-01).
     */
    suspend fun save(draft: TransactionDraft): SaveSummary = db.serializedTransaction {
        val existing = db.txnDao().get(draft.id)
        if (existing != null) return@serializedTransaction summary(draft, existing, duplicate = true)

        require(draft.amount.minor in 1..Money.MAX_ENTRY.minor) { "Enter an amount between ₹0.01 and ₹99,99,99,999" }
        val now = Instant.now(clock)
        val zone = clock.zone
        val dates = TransactionDates.forNewTransaction(draft.date, now, zone)
        require(!dates.occurredOnLocal.isAfter(dates.createdOnLocal)) { "Future dates can't be logged yet" }
        val earliest = db.budgetPeriodDao().all().firstOrNull()?.let { LocalDate.parse(it.startsOn) }
        require(earliest == null || !dates.occurredOnLocal.isBefore(earliest.minusYears(MAX_BACKFILL_YEARS))) { "That date is too far in the past" }
        val period = periods.ensureFor(dates.occurredOnLocal)
        val stamp = now.toDbTime()
        val occurredAt = if (dates.occurredOnLocal ==
            dates.createdOnLocal
        ) {
            stamp
        } else {
            dates.occurredOnLocal.atTime(LocalTime.NOON).atZone(zone).toInstant().toDbTime()
        }
        // P7: merchant, why and instrument are no longer captured, so a new row leaves them null.
        val base = TxnEntity(
            id = draft.id, userId = LocalUser.ID, budgetPeriodId = period.id, amountMinor = draft.amount.minor, direction = "out",
            occurredAt = occurredAt, occurredOnLocal = dates.occurredOnLocal.toString(), createdAt = stamp,
            createdOnLocal = dates.createdOnLocal.toString(), updatedAt = stamp, note = draft.note?.trim()?.ifEmpty { null },
            entryMethod = "keypad", entryDurationMs = draft.entryDurationMs?.coerceAtLeast(0), editedBeforeSave = draft.editedBeforeSave,
        )
        val rows = when (draft.mode) {
            AddMode.TRANSFER -> transferRows(draft, base)
            else -> listOf(singleRow(draft, base))
        }
        db.txnDao().insertAll(rows)
        if (draft.mode != AddMode.TRANSFER) recordHabit(dates.createdOnLocal.toString(), stamp)
        summary(draft, rows.first(), duplicate = false)
    }

    /**
     * C-07 / C-08 / ADR-07: changing a date recomputes the authoritative period from the NEW date, materialising it if needed, and
     * moves both legs of a transfer together. Spend in the old and new periods then re-derives by itself; nothing else is stored.
     */
    suspend fun changeDate(id: String, newDate: LocalDate): Unit = db.serializedTransaction {
        val row = checkNotNull(db.txnDao().get(id)?.takeIf { it.deletedAt == null }) { "Transaction not found" }
        require(!newDate.isAfter(LocalDate.now(clock))) { "Future dates can't be logged yet" }
        val earliest = db.budgetPeriodDao().all().first().let { LocalDate.parse(it.startsOn) }
        require(!newDate.isBefore(earliest.minusYears(MAX_BACKFILL_YEARS))) { "That date is too far in the past" }
        val period = periods.ensureFor(newDate)
        val stamp = Instant.now(clock).toDbTime()
        val occurredAt = newDate.atTime(LocalTime.NOON).atZone(clock.zone).toInstant().toDbTime()
        val legs = listOfNotNull(row, row.transferPeerTxnId?.let { db.txnDao().get(it) })
        legs.forEach {
            db.txnDao().update(
                it.copy(
                    occurredOnLocal = newDate.toString(),
                    occurredAt = occurredAt,
                    budgetPeriodId = period.id,
                    updatedAt = stamp,
                    version = it.version + 1,
                ),
            )
        }
    }

    /**
     * S-RE-8, C-07, C-25. One transaction. A changed date recomputes the authoritative period (materialising it if needed), so spend
     * in the old and the new period re-derives by itself; balances are derived, so nothing needs repairing (S-RE-11).
     * Bucket (P7 §0.2.7): the same category keeps the row's stored bucket; a new category brings its default. `why` survives only
     * while the bucket stays WANTS. Merchant and instrument are never touched.
     */
    suspend fun edit(id: String, edit: TxnEdit): Unit = db.serializedTransaction {
        val row = checkNotNull(db.txnDao().get(id)?.takeIf { it.deletedAt == null }) { "Transaction not found" }
        require(edit.amount.minor in 1..Money.MAX_ENTRY.minor) { "Enter an amount between ₹0.01 and ₹99,99,99,999" }
        val today = LocalDate.now(clock)
        require(!edit.date.isAfter(today)) { "Future dates can't be logged yet" }
        val earliest = LocalDate.parse(db.budgetPeriodDao().all().first().startsOn)
        require(!edit.date.isBefore(earliest.minusYears(MAX_BACKFILL_YEARS))) { "That date is too far in the past" }
        val stamp = Instant.now(clock).toDbTime()
        val dateChanged = edit.date.toString() != row.occurredOnLocal
        val period = if (dateChanged) periods.ensureFor(edit.date) else null
        val occurredAt = if (dateChanged) edit.date.atTime(LocalTime.NOON).atZone(clock.zone).toInstant().toDbTime() else row.occurredAt
        val note = edit.note?.trim()?.ifEmpty { null }
        fun TxnEntity.moved() = copy(
            amountMinor = edit.amount.minor,
            note = note,
            updatedAt = stamp,
            version = version + 1,
            occurredOnLocal = edit.date.toString(),
            occurredAt = occurredAt,
            budgetPeriodId = period?.id ?: budgetPeriodId,
        )
        if (row.direction == "transfer") {
            val legs = listOfNotNull(row, row.transferPeerTxnId?.let { db.txnDao().get(it) })
            val fromLeg = legs.first { it.transferRole == "from" }
            val toLeg = legs.firstOrNull { it.transferRole == "to" }
            val from = keptOrLive(edit.fromAccountId ?: fromLeg.accountId, fromLeg.accountId)
            val to = keptOrLive(edit.toAccountId ?: toLeg?.accountId, toLeg?.accountId)
            require(from != to) { "Pick two different accounts" }
            db.txnDao().update(fromLeg.moved().copy(accountId = from))
            toLeg?.let { db.txnDao().update(it.moved().copy(accountId = to)) }
            return@serializedTransaction
        }
        val categoryId = requireNotNull(edit.categoryId) { "Pick a category" }
        val category = checkNotNull(db.categoryDao().get(categoryId)?.takeIf { it.deletedAt == null }) { "That category no longer exists" }
        // Keeping a row's own (possibly archived) category is always allowed; moving to a new one needs an active category.
        require(categoryId == row.categoryId || !category.isArchived) { "That category is archived" }
        val base = row.moved().copy(categoryId = categoryId, accountId = edit.accountId?.let { keptOrLive(it, row.accountId) })
        db.txnDao().update(
            if (row.direction == "in") {
                require(category.kind == "income") { "Pick an income category" }
                base
            } else {
                require(category.kind == "expense") { "Pick an expense category" }
                val bucket = row.bucket?.takeIf { categoryId == row.categoryId }?.let(Bucket::parse)
                    ?: category.defaultBucket?.let(Bucket::parse) ?: error("Category has no bucket")
                base.copy(bucket = bucket.name, isExcluded = bucket == Bucket.EXCLUDED, why = row.why?.takeIf { bucket == Bucket.WANTS })
            },
        )
    }

    /** P7 §0.2.1: what the logger needs to open [id] in edit mode; either leg of a transfer opens the pair. Null once deleted. */
    suspend fun prefill(id: String): TxnPrefill? = db.withTransaction {
        val row = db.txnDao().get(id)?.takeIf { it.deletedAt == null } ?: return@withTransaction null
        val peer = row.transferPeerTxnId?.let { db.txnDao().get(it) }
        val fromLeg = if (row.transferRole == "to") peer else row
        val toLeg = if (row.transferRole == "to") row else peer
        TxnPrefill(
            id = fromLeg?.id ?: row.id,
            mode = when (row.direction) {
                "in" -> AddMode.INCOME
                "transfer" -> AddMode.TRANSFER
                else -> AddMode.EXPENSE
            },
            amount = Money(row.amountMinor),
            categoryId = row.categoryId,
            accountId = row.accountId.takeIf { row.direction != "transfer" },
            fromAccountId = fromLeg?.accountId.takeIf { row.direction == "transfer" },
            toAccountId = toLeg?.accountId.takeIf { row.direction == "transfer" },
            date = LocalDate.parse(row.occurredOnLocal),
            note = row.note,
        )
    }

    /** An edit may keep a row's current (even archived) account; switching to another needs a live one. */
    private suspend fun keptOrLive(id: String?, current: String?): String? = when (id) {
        null -> null
        current -> id
        else -> liveAccount(id).id
    }

    /** S-RE-10: soft delete; either leg of a transfer removes both. habit_log is never touched (S-HO-13), so the streak is unaffected. */
    suspend fun delete(id: String): Unit = db.serializedTransaction {
        val row = checkNotNull(db.txnDao().get(id)?.takeIf { it.deletedAt == null }) { "Transaction not found" }
        val stamp = Instant.now(clock).toDbTime()
        listOfNotNull(row, row.transferPeerTxnId?.let { db.txnDao().get(it) }).filter { it.deletedAt == null }.forEach {
            db.txnDao().update(it.copy(deletedAt = stamp, updatedAt = stamp, version = it.version + 1))
        }
    }

    /** The port's edge (S1-C5): a missing or already deleted row is NotFound, never an exception. */
    override suspend fun deleteTransaction(id: String): PennyResult<Unit> =
        if (db.txnDao().get(id)?.takeIf { it.deletedAt == null } == null) {
            PennyResult.Err(PennyError.NotFound)
        } else {
            adapterEdge { delete(id) }
        }

    private suspend fun singleRow(draft: TransactionDraft, base: TxnEntity): TxnEntity {
        val categoryId = requireNotNull(draft.categoryId) { "Pick a category" }
        val category = checkNotNull(db.categoryDao().get(categoryId)?.takeIf { it.deletedAt == null }) { "That category no longer exists" }
        require(!category.isArchived) { "That category is archived" }
        val account = draft.accountId?.let { liveAccount(it) }
        return when (draft.mode) {
            AddMode.INCOME -> {
                require(category.kind == "income") { "Pick an income category" }
                base.copy(direction = "in", categoryId = categoryId, accountId = account?.id)
            }
            else -> {
                require(category.kind == "expense") { "Pick an expense category" }
                // P7 §0.2.7: the bucket is the category's default; there is no override and no "why" any more.
                val bucket = category.defaultBucket?.let(Bucket::parse) ?: error("Category has no bucket")
                base.copy(direction = "out", categoryId = categoryId, accountId = account?.id, bucket = bucket.name, isExcluded = bucket == Bucket.EXCLUDED)
            }
        }
    }

    /** S-AD-9: two linked, excluded rows. Never a category, never a bucket (ADR-09). */
    private suspend fun transferRows(draft: TransactionDraft, base: TxnEntity): List<TxnEntity> {
        val from = liveAccount(requireNotNull(draft.fromAccountId) { "Pick two different accounts" })
        val to = liveAccount(requireNotNull(draft.toAccountId) { "Pick two different accounts" })
        require(from.id != to.id) { "Pick two different accounts" }
        val peerId = UUID.nameUUIDFromBytes("${draft.id}/to".toByteArray()).toString()
        val shared = base.copy(direction = "transfer", isExcluded = true, source = "transfer")
        return listOf(
            shared.copy(accountId = from.id, transferRole = "from", transferPeerTxnId = peerId),
            shared.copy(id = peerId, accountId = to.id, transferRole = "to", transferPeerTxnId = draft.id),
        )
    }

    private suspend fun liveAccount(id: String) =
        checkNotNull(db.accountDao().get(id)?.takeIf { it.deletedAt == null && !it.isArchived }) { "That account is not available" }

    private suspend fun recordHabit(localDate: String, stamp: String) {
        val log = db.habitLogDao().get(LocalUser.ID, localDate)
        if (log == null) {
            db.habitLogDao().insert(
                HabitLogEntity(
                    id = ids.newId(),
                    userId = LocalUser.ID,
                    localDate = localDate,
                    txnCount = 1,
                    logged = true,
                    firstTxnAt = stamp,
                    createdAt = stamp,
                    updatedAt = stamp,
                ),
            )
        } else {
            db.habitLogDao().update(
                log.copy(
                    zeroSpendConfirmed = false,
                    freezeUsed = false,
                    txnCount = log.txnCount + 1,
                    logged = true,
                    firstTxnAt = log.firstTxnAt ?: stamp,
                    updatedAt = stamp,
                ),
            )
        }
    }

    private suspend fun summary(draft: TransactionDraft, row: TxnEntity, duplicate: Boolean): SaveSummary {
        val remaining = if (row.direction == "out" && row.categoryId != null && row.budgetPeriodId != null) {
            db.budgetLimitDao().find(row.budgetPeriodId!!, row.categoryId!!)?.let { limit ->
                val spent = db.txnDao().spentByCategory(row.budgetPeriodId!!).firstOrNull { it.categoryId == row.categoryId }?.spentMinor ?: 0L
                Money(limit.limitMinor + limit.carriedInMinor - spent)
            }
        } else {
            null
        }
        val dates = db.txnDao().manualCreatedDates().map(LocalDate::parse).toSet()
        val streak = (StreakCalculator(clock).evaluate(dates) as? StreakEvaluation.Evaluated)?.snapshot?.current ?: 0
        return SaveSummary(
            mode = draft.mode,
            amount = Money(row.amountMinor),
            categoryName = row.categoryId?.let { db.categoryDao().get(it)?.name },
            accountName = row.accountId?.let { db.accountDao().get(it)?.name },
            toAccountName = if (draft.mode == AddMode.TRANSFER) draft.toAccountId?.let { db.accountDao().get(it)?.name } else null,
            remaining = remaining,
            streak = streak,
            duplicate = duplicate,
        )
    }

    private companion object {
        const val MAX_BACKFILL_YEARS = 2L
    }
}
