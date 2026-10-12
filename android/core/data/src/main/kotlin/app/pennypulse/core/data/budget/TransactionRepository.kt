package app.pennypulse.core.data.budget

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.Instrument
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.category.NameNormalizer
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.TransactionDates
import app.pennypulse.domain.repo.IdGenerator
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
    val merchant: String? = null,
    val note: String? = null,
    val bucketOverride: Bucket? = null,
    val why: Why? = null,
    val instrument: Instrument? = null,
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

class TransactionRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) {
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
        val merchant = draft.merchant?.trim()?.ifEmpty { null }
        val base = TxnEntity(
            id = draft.id, userId = LocalUser.ID, budgetPeriodId = period.id, amountMinor = draft.amount.minor, direction = "out",
            occurredAt = occurredAt, occurredOnLocal = dates.occurredOnLocal.toString(), createdAt = stamp,
            createdOnLocal = dates.createdOnLocal.toString(), updatedAt = stamp, merchant = merchant,
            merchantNormalized = merchant?.let(NameNormalizer::normalize), note = draft.note?.trim()?.ifEmpty { null },
            instrument = draft.instrument?.stored, entryMethod = "keypad", entryDurationMs = draft.entryDurationMs?.coerceAtLeast(0),
            editedBeforeSave = draft.editedBeforeSave,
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
                val bucket = AddRules.effectiveBucket(AddMode.EXPENSE, category.defaultBucket?.let(Bucket::parse), draft.bucketOverride)
                    ?: error("Category has no bucket")
                base.copy(
                    direction = "out",
                    categoryId = categoryId,
                    accountId = account?.id,
                    bucket = bucket.name,
                    isExcluded = bucket == Bucket.EXCLUDED,
                    why = draft.why?.stored?.takeIf { AddRules.showWhy(bucket) },
                )
            }
        }
    }

    /** S-AD-9: two linked, excluded rows. Never a category, never a bucket (ADR-09). */
    private suspend fun transferRows(draft: TransactionDraft, base: TxnEntity): List<TxnEntity> {
        val from = liveAccount(requireNotNull(draft.fromAccountId) { "Pick two different accounts" })
        val to = liveAccount(requireNotNull(draft.toAccountId) { "Pick two different accounts" })
        require(from.id != to.id) { "Pick two different accounts" }
        val peerId = UUID.nameUUIDFromBytes("${draft.id}/to".toByteArray()).toString()
        val shared = base.copy(direction = "transfer", isExcluded = true, source = "transfer", merchant = null, merchantNormalized = null)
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
