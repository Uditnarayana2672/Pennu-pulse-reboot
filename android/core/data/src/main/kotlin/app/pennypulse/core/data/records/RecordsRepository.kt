package app.pennypulse.core.data.records

import androidx.room.withTransaction
import app.pennypulse.core.data.budget.PeriodService
import app.pennypulse.core.data.budget.TransactionDraft
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.Instrument
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.category.NameNormalizer
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.records.RecordTxn
import app.pennypulse.domain.records.RecordsBuilder
import app.pennypulse.domain.records.RecordsModel
import app.pennypulse.domain.records.TxnActions
import app.pennypulse.domain.records.TxnDirection
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** One screenful of Records (S-RE-1..6). */
data class RecordsData(val periodId: String, val span: PeriodSpan, val hasPrevious: Boolean, val hasNext: Boolean, val model: RecordsModel)

/** What the transaction sheet shows (S-RE-7). Names are null when the row they name is gone. */
data class TxnDetail(
    val id: String,
    val direction: TxnDirection,
    val amount: Money,
    val occurredOn: LocalDate,
    /** Local time of day the entry was made, for "Tue 11 Aug, 6:10 pm". */
    val occurredAt: Instant,
    val createdOn: LocalDate,
    val categoryId: String?,
    val categoryName: String?,
    val categoryIcon: String?,
    val bucket: Bucket?,
    val why: String?,
    val accountId: String?,
    val accountName: String?,
    val peerAccountName: String?,
    val merchant: String?,
    val note: String?,
    val source: String,
    val version: Int,
) {
    val canDuplicate: Boolean get() = TxnActions.canDuplicate(direction)
}

/**
 * S-RE-8 (decision D-4: every field). A null field means "unchanged". For a transfer only [amount], [date] and [note] apply, and
 * they apply to both legs (C-25).
 */
data class TxnEdit(
    val amount: Money? = null,
    val categoryId: String? = null,
    val date: LocalDate? = null,
    val note: String? = null,
    val merchant: String? = null,
    val bucket: Bucket? = null,
    /** Account change; [clearAccount] removes it (C-28). */
    val accountId: String? = null,
    val clearAccount: Boolean = false,
    val why: Why? = null,
)

/** A category or account the edit form can offer. */
data class EditChoice(val id: String, val name: String, val icon: String)

data class EditChoices(val categories: List<EditChoice>, val accounts: List<EditChoice>)

class RecordsRepository @Inject constructor(
    private val db: PennyDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val transactions: TransactionRepository,
) {
    private val periods = PeriodService(db, clock, ids)
    private val planner = PeriodPlanner(clock)

    fun observe(periodId: String): Flow<RecordsData?> =
        db.invalidationTracker.createFlow("txn", "category", "account", "budget_period").map { db.withTransaction { load(periodId) } }

    private suspend fun load(periodId: String): RecordsData? {
        val all = db.budgetPeriodDao().all()
        val index = all.indexOfFirst { it.id == periodId }
        if (index < 0) return null
        val spans = all.map { with(periods) { it.span() } }
        val span = spans[index]
        val categories = db.categoryDao().all().associateBy { it.id }
        val accounts = db.accountDao().all().associateBy { it.id }
        val rows = db.txnDao().forPeriod(periodId)
        val byId = rows.associateBy { it.id }
        val txns = rows.map { t ->
            val category = t.categoryId?.let(categories::get)
            val peer = t.transferPeerTxnId?.let { byId[it] ?: db.txnDao().get(it) }
            RecordTxn(
                id = t.id, direction = TxnDirection.parse(t.direction), amount = Money(t.amountMinor),
                occurredOn = LocalDate.parse(t.occurredOnLocal), createdOn = LocalDate.parse(t.createdOnLocal), createdAt = t.createdAt,
                source = t.source, isExcluded = t.isExcluded, categoryId = t.categoryId, categoryName = category?.name,
                categoryIcon = category?.icon, merchant = t.merchant, why = t.why, note = t.note,
                accountName = t.accountId?.let(accounts::get)?.name, transferRole = t.transferRole,
                peerAccountName = peer?.accountId?.let(accounts::get)?.name,
            )
        }
        val today = LocalDate.now(clock)
        return RecordsData(
            periodId = periodId,
            span = span,
            hasPrevious = index > 0,
            hasNext = planner.canNavigateForward(span, spans, today),
            model = RecordsBuilder.build(span, today, txns),
        )
    }

    suspend fun detail(id: String): TxnDetail? = db.withTransaction {
        val t = db.txnDao().get(id)?.takeIf { it.deletedAt == null } ?: return@withTransaction null
        val category = t.categoryId?.let { db.categoryDao().get(it) }
        val peer = t.transferPeerTxnId?.let { db.txnDao().get(it) }
        // A transfer opens on its outgoing leg, whichever leg was tapped.
        val from = if (t.transferRole == "to" && peer != null) peer else t
        val to = if (from === t) peer else t
        TxnDetail(
            id = from.id, direction = TxnDirection.parse(from.direction), amount = Money(from.amountMinor),
            occurredOn = LocalDate.parse(from.occurredOnLocal), occurredAt = Instant.parse(from.occurredAt),
            createdOn = LocalDate.parse(from.createdOnLocal), categoryId = from.categoryId, categoryName = category?.name,
            categoryIcon = category?.icon, bucket = from.bucket?.let(Bucket::parse), why = from.why, accountId = from.accountId,
            accountName = from.accountId?.let { db.accountDao().get(it)?.name },
            peerAccountName = to?.accountId?.let { db.accountDao().get(it)?.name },
            merchant = from.merchant, note = from.note, source = from.source, version = from.version,
        )
    }

    /** Live, unarchived categories of the row's kind and live accounts, for the edit form (S-RE-8). */
    suspend fun editChoices(direction: TxnDirection): EditChoices = db.withTransaction {
        val kind = if (direction == TxnDirection.IN) "income" else "expense"
        EditChoices(
            categories = db.categoryDao().allLive()
                .filter { it.kind == kind && !it.isArchived && it.mergedIntoCategoryId == null && !(it.templateKey ?: "").startsWith("unaccounted_") }
                .sortedBy { it.sortOrder }
                .map { EditChoice(it.id, it.name, it.icon) },
            accounts = db.accountDao().allLive().filter { !it.isArchived }.map { EditChoice(it.id, it.name, it.icon.orEmpty()) },
        )
    }

    /**
     * S-RE-8, C-07, C-25. ONE Room transaction. A date change recomputes `budget_period_id` from the new date (materialising the
     * period if needed, ADR-07); both periods' figures re-derive from the rows. No balance is repaired: balances are derived (S-RE-11).
     */
    suspend fun update(id: String, edit: TxnEdit): Unit = db.serializedTransaction {
        val row = checkNotNull(db.txnDao().get(id)?.takeIf { it.deletedAt == null }) { "Transaction not found" }
        edit.amount?.let { require(it.minor in 1..Money.MAX_ENTRY.minor) { "Enter an amount between ₹0.01 and ₹99,99,99,999" } }
        val stamp = Instant.now(clock).toDbTime()
        val dated = edit.date?.takeIf { it.toString() != row.occurredOnLocal }?.let { date ->
            require(!date.isAfter(LocalDate.now(clock))) { "Future dates can't be logged yet" }
            val earliest = LocalDate.parse(db.budgetPeriodDao().all().first().startsOn)
            require(!date.isBefore(earliest.minusYears(MAX_BACKFILL_YEARS))) { "That date is too far in the past" }
            date to periods.ensureFor(date).id
        }
        val newNote = edit.note?.trim()?.ifEmpty { null }
        fun TxnEntity.common() = copy(
            amountMinor = edit.amount?.minor ?: amountMinor,
            occurredOnLocal = dated?.first?.toString() ?: occurredOnLocal,
            occurredAt = dated?.first?.atTime(LocalTime.NOON)?.atZone(clock.zone)?.toInstant()?.toDbTime() ?: occurredAt,
            budgetPeriodId = dated?.second ?: budgetPeriodId,
            note = if (edit.note != null) newNote else note,
            updatedAt = stamp,
            version = version + 1,
        )
        if (row.direction == "transfer") {
            val legs = listOfNotNull(row, row.transferPeerTxnId?.let { db.txnDao().get(it) })
            legs.forEach { db.txnDao().update(it.common()) }
            return@serializedTransaction
        }
        db.txnDao().update(applyEntryEdit(row, row.common(), edit))
    }

    /** The fields only an expense or income row has: category (with its default bucket), bucket, why, merchant, account. */
    private suspend fun applyEntryEdit(row: TxnEntity, start: TxnEntity, edit: TxnEdit): TxnEntity {
        var next = start
        if (edit.categoryId != null && edit.categoryId != row.categoryId) {
            val category = checkNotNull(db.categoryDao().get(edit.categoryId)?.takeIf { it.deletedAt == null }) { "That category no longer exists" }
            require(!category.isArchived) { "That category is archived" }
            require(category.kind == if (row.direction == "in") "income" else "expense") { "Pick a category of the same kind" }
            next = next.copy(categoryId = category.id)
            // A new category brings its own default bucket unless the user picked one (S-G-4: the row owns its bucket).
            if (row.direction == "out" && edit.bucket == null) next = next.withBucket(category.defaultBucket?.let(Bucket::parse) ?: Bucket.NEEDS)
        }
        if (row.direction == "out" && edit.bucket != null) next = next.withBucket(edit.bucket)
        if (row.direction == "out" && edit.why != null) next = next.copy(why = edit.why.stored)
        if (row.direction == "out") next = next.copy(why = next.why?.takeIf { AddRules.showWhy(next.bucket?.let(Bucket::parse)) })
        if (edit.merchant != null) {
            val merchant = edit.merchant.trim().ifEmpty { null }
            next = next.copy(merchant = merchant, merchantNormalized = merchant?.let(NameNormalizer::normalize))
        }
        if (edit.clearAccount) {
            next = next.copy(accountId = null)
        } else if (edit.accountId != null && edit.accountId != row.accountId) {
            checkNotNull(db.accountDao().get(edit.accountId)?.takeIf { it.deletedAt == null && !it.isArchived }) { "That account is not available" }
            next = next.copy(accountId = edit.accountId)
        }
        return next
    }

    private fun TxnEntity.withBucket(bucket: Bucket) = copy(bucket = bucket.name, isExcluded = bucket == Bucket.EXCLUDED)

    /**
     * S-RE-9. A fresh copy dated today, through the ordinary save path (so it is idempotent on [newId] and earns today's streak day
     * like any manual entry). Transfers are refused: copying one leg corrupts the pair (C-24).
     */
    suspend fun duplicate(id: String, newId: String = ids.newId()) = run {
        val row = checkNotNull(db.txnDao().get(id)?.takeIf { it.deletedAt == null }) { "Transaction not found" }
        require(TxnActions.canDuplicate(TxnDirection.parse(row.direction))) { "A transfer can't be duplicated" }
        transactions.save(
            TransactionDraft(
                id = newId,
                mode = if (row.direction == "in") AddMode.INCOME else AddMode.EXPENSE,
                amount = Money(row.amountMinor),
                categoryId = row.categoryId,
                accountId = row.accountId?.takeIf { a -> db.accountDao().get(a)?.let { it.deletedAt == null && !it.isArchived } == true },
                merchant = row.merchant,
                note = row.note,
                bucketOverride = row.bucket?.let(Bucket::parse),
                why = Why.entries.firstOrNull { it.stored == row.why },
                instrument = Instrument.entries.firstOrNull { it.stored == row.instrument },
            ),
        )
    }

    /** S-RE-10 / C-24: a soft delete; either leg of a transfer removes both, in one transaction. habit_log is never touched (S-HO-13). */
    suspend fun delete(id: String): Int = db.serializedTransaction {
        val row = db.txnDao().get(id) ?: return@serializedTransaction 0
        db.txnDao().softDelete(listOfNotNull(row.id, row.transferPeerTxnId), Instant.now(clock).toDbTime())
    }

    private companion object {
        const val MAX_BACKFILL_YEARS = 2L
    }
}
