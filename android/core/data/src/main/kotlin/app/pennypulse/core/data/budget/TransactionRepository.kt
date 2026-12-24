package app.pennypulse.core.data.budget

import androidx.room.withTransaction
import app.pennypulse.core.data.adapterEdge
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.core.database.entity.MistakeSuppressionEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.core.database.runAfterCommit
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.behaviour.TimeChange
import app.pennypulse.domain.behaviour.TimeEvidenceRules
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TransactionProblem
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.budget.TxnPrefill
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.event.TransactionDeleted
import app.pennypulse.domain.event.TransactionSaved
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.TransactionDates
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

class TransactionRepository @Inject constructor(
    private val db: PennyDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
    /** Told only after a transaction commits (S4-C3). Hilt passes the app's single bus; tests that don't listen may leave the default. */
    private val events: DomainEventBus = DomainEventBus(),
) : TransactionDeleter,
    TransactionWriter,
    TransactionLookup {
    private val periods = PeriodService(db, clock, ids)

    /**
     * D4: ONE Room transaction. Replay check -> validate -> resolve or materialise the period for the DATE -> insert row(s) with the
     * bucket frozen -> upsert habit_log -> store any "It's right" mistake-check patterns -> evaluate the streak. No account balance
     * is written: it is derived (ADR-01). [TransactionSaved] goes out after the commit; a replay writes nothing and tells nothing.
     */
    suspend fun save(draft: TransactionDraft): SaveSummary {
        val (summary, event) = db.serializedTransaction { saveInTransaction(draft) }
        event?.let { runAfterCommit { events.publish(it) } }
        return summary
    }

    private suspend fun saveInTransaction(draft: TransactionDraft): Pair<SaveSummary, TransactionSaved?> {
        val existing = db.txnDao().get(draft.id)
        if (existing != null) return summary(draft, existing, duplicate = true) to null

        require(draft.amount.minor in 1..Money.MAX_ENTRY.minor) { TransactionProblem.AMOUNT_RANGE.key }
        val now = Instant.now(clock)
        val zone = clock.zone
        val dates = TransactionDates.forNewTransaction(draft.date, now, zone)
        require(!dates.occurredOnLocal.isAfter(dates.createdOnLocal)) { TransactionProblem.FUTURE_DATE.key }
        val earliest = db.budgetPeriodDao().all().firstOrNull()?.let { LocalDate.parse(it.startsOn) }
        require(earliest == null || !dates.occurredOnLocal.isBefore(earliest.minusYears(MAX_BACKFILL_YEARS))) { TransactionProblem.TOO_OLD.key }
        val period = periods.ensureFor(dates.occurredOnLocal)
        val stamp = now.toDbTime()
        // LLD 23 §4.1: the user's time words beat the save time; a past date without a time stays unknown (no made-up 12:00).
        val time = TimeEvidenceRules.forCapture(dates.occurredOnLocal, draft.time, draft.daypart, now, zone)
        // P7: why and instrument are no longer captured; merchant is only what a bank message named.
        val base = TxnEntity(
            id = draft.id, userId = LocalUser.ID, budgetPeriodId = period.id, amountMinor = draft.amount.minor, direction = "out",
            occurredAt = stamp, occurredOnLocal = dates.occurredOnLocal.toString(), createdAt = stamp,
            createdOnLocal = dates.createdOnLocal.toString(), updatedAt = stamp, note = draft.note?.trim()?.ifEmpty { null },
            entryMethod = draft.origin?.entryMethod ?: entryMethodOf(draft.channel), merchant = draft.counterparty, externalRef = draft.externalRef,
            merchantNormalized = draft.counterparty?.lowercase()?.trim(), entryDurationMs = draft.entryDurationMs?.coerceAtLeast(0),
            editedBeforeSave = draft.editedBeforeSave, metadata = withOrigin(withZone("{}", zone), draft.origin),
            loggingSessionId = if (draft.channel.logsByHand()) loggingSession(draft.id, now) else null,
            // Streaks count the days a person logged something, so what a bank message logged is kept apart.
            source = if (draft.origin == EntryOrigin.SMS) "inbox" else "manual",
        ).withTime(time)
        val rows = when (draft.mode) {
            AddMode.TRANSFER -> transferRows(draft, base)
            else -> listOf(singleRow(draft, base))
        }
        db.txnDao().insertAll(rows)
        if (draft.mode != AddMode.TRANSFER && draft.origin != EntryOrigin.SMS) recordHabit(dates.createdOnLocal.toString(), stamp)
        suppress(draft.mistakeSuppressions, stamp)
        val first = rows.first()
        val event = TransactionSaved(
            id = first.id, direction = direction(first.direction), amountMinor = first.amountMinor, categoryId = first.categoryId,
            accountId = first.accountId, channel = draft.channel, isEdit = false,
            isBackfill = dates.occurredOnLocal.isBefore(dates.createdOnLocal), occurredOn = dates.occurredOnLocal,
        )
        return summary(draft, first, duplicate = false) to event
    }

    /**
     * C-07 / C-08 / ADR-07: changing a date recomputes the authoritative period from the NEW date, materialising it if needed, and
     * moves both legs of a transfer together. Spend in the old and new periods then re-derives by itself; nothing else is stored.
     */
    suspend fun changeDate(id: String, newDate: LocalDate) {
        val event = db.serializedTransaction { changeDateInTransaction(id, newDate) }
        runAfterCommit { events.publish(event) }
    }

    /**
     * Entries saved within [TimeEvidenceRules.LOGGING_SESSION_MINUTES] of the previous save share its session; the first row's id names
     * the session. A batch logged at 9 pm then never passes for nine purchases at 9 pm (LLD 23 §4.1, DS-15).
     */
    private suspend fun loggingSession(id: String, now: Instant): String {
        val last = db.txnDao().lastCreated() ?: return id
        val gap = java.time.Duration.between(Instant.parse(last.createdAt), now)
        val joins = !gap.isNegative && gap.toMinutes() < TimeEvidenceRules.LOGGING_SESSION_MINUTES && last.loggingSessionId != null
        return if (joins) last.loggingSessionId!! else id
    }

    private suspend fun changeDateInTransaction(id: String, newDate: LocalDate): TransactionSaved {
        val row = checkNotNull(db.txnDao().get(id)?.takeIf { it.deletedAt == null }) { TransactionProblem.NOT_FOUND.key }
        require(!newDate.isAfter(LocalDate.now(clock))) { TransactionProblem.FUTURE_DATE.key }
        val earliest = db.budgetPeriodDao().all().first().let { LocalDate.parse(it.startsOn) }
        require(!newDate.isBefore(earliest.minusYears(MAX_BACKFILL_YEARS))) { TransactionProblem.TOO_OLD.key }
        val period = periods.ensureFor(newDate)
        val now = Instant.now(clock)
        val stamp = now.toDbTime()
        val zone = row.zone(clock.zone)
        val time = TimeEvidenceRules.forEdit(row.timeEvidence(), newDate, TimeChange.Keep, now, zone)
        val legs = listOfNotNull(row, row.transferPeerTxnId?.let { db.txnDao().get(it) })
        legs.forEach {
            db.txnDao().update(it.withTime(time).copy(budgetPeriodId = period.id, updatedAt = stamp, version = it.version + 1))
        }
        return editedEvent(legs.firstOrNull { it.transferRole != "to" } ?: row, newDate)
    }

    /**
     * S-RE-8, C-07, C-25. One transaction. A changed date recomputes the authoritative period (materialising it if needed), so spend
     * in the old and the new period re-derives by itself; balances are derived, so nothing needs repairing (S-RE-11).
     * Bucket (P7 §0.2.7): the same category keeps the row's stored bucket; a new category brings its default. `why` survives only
     * while the bucket stays WANTS. Merchant and instrument are never touched.
     */
    suspend fun edit(id: String, edit: TxnEdit) {
        val event = db.serializedTransaction { editInTransaction(id, edit) }
        runAfterCommit { events.publish(event) }
    }

    private suspend fun editInTransaction(id: String, edit: TxnEdit): TransactionSaved {
        val row = checkNotNull(db.txnDao().get(id)?.takeIf { it.deletedAt == null }) { TransactionProblem.NOT_FOUND.key }
        // Editing and saving clears Records → To review (LLD 07 §6).
        db.reviewDao().clearMarks(listOfNotNull(row.id, row.transferPeerTxnId))
        require(edit.amount.minor in 1..Money.MAX_ENTRY.minor) { TransactionProblem.AMOUNT_RANGE.key }
        val today = LocalDate.now(clock)
        require(!edit.date.isAfter(today)) { TransactionProblem.FUTURE_DATE.key }
        val earliest = LocalDate.parse(db.budgetPeriodDao().all().first().startsOn)
        require(!edit.date.isBefore(earliest.minusYears(MAX_BACKFILL_YEARS))) { TransactionProblem.TOO_OLD.key }
        val now = Instant.now(clock)
        val stamp = now.toDbTime()
        val dateChanged = edit.date.toString() != row.occurredOnLocal
        val period = if (dateChanged) periods.ensureFor(edit.date) else null
        // A time the user sets is authoritative (user_exact); a moved date keeps only a time the user or the bank gave (§4.1).
        val time = TimeEvidenceRules.forEdit(row.timeEvidence(), edit.date, edit.time, now, row.zone(clock.zone))
        val note = edit.note?.trim()?.ifEmpty { null }
        fun TxnEntity.moved() = withTime(time).copy(
            amountMinor = edit.amount.minor,
            note = note,
            updatedAt = stamp,
            version = version + 1,
            budgetPeriodId = period?.id ?: budgetPeriodId,
        )
        if (row.direction == "transfer") {
            val legs = listOfNotNull(row, row.transferPeerTxnId?.let { db.txnDao().get(it) })
            val fromLeg = legs.first { it.transferRole == "from" }
            val toLeg = legs.firstOrNull { it.transferRole == "to" }
            val from = keptOrLive(edit.fromAccountId ?: fromLeg.accountId, fromLeg.accountId)
            val to = keptOrLive(edit.toAccountId ?: toLeg?.accountId, toLeg?.accountId)
            require(from != to) { TransactionProblem.TWO_ACCOUNTS.key }
            val movedFrom = fromLeg.moved().copy(accountId = from)
            db.txnDao().update(movedFrom)
            toLeg?.let { db.txnDao().update(it.moved().copy(accountId = to)) }
            return editedEvent(movedFrom, edit.date, edit.channel)
        }
        val categoryId = requireNotNull(edit.categoryId) { TransactionProblem.PICK_CATEGORY.key }
        val category = checkNotNull(db.categoryDao().get(categoryId)?.takeIf { it.deletedAt == null }) { TransactionProblem.CATEGORY_GONE.key }
        // Keeping a row's own (possibly archived) category is always allowed; moving to a new one needs an active category.
        require(categoryId == row.categoryId || !category.isArchived) { TransactionProblem.CATEGORY_ARCHIVED.key }
        val base = row.moved().copy(categoryId = categoryId, accountId = edit.accountId?.let { keptOrLive(it, row.accountId) })
        val updated = if (row.direction == "in") {
            require(category.kind == "income") { TransactionProblem.PICK_INCOME_CATEGORY.key }
            base
        } else {
            require(category.kind == "expense") { TransactionProblem.PICK_EXPENSE_CATEGORY.key }
            val bucket = row.bucket?.takeIf { categoryId == row.categoryId }?.let(Bucket::parse)
                ?: category.defaultBucket?.let(Bucket::parse) ?: error("Category has no bucket")
            base.copy(bucket = bucket.name, isExcluded = bucket == Bucket.EXCLUDED, why = row.why?.takeIf { bucket == Bucket.WANTS })
        }
        db.txnDao().update(updated)
        suppress(edit.mistakeSuppressions, stamp)
        return editedEvent(updated, edit.date, edit.channel)
    }

    /** An edit (or a date change) as an event: the row's values after the change. Backfill is judged against the day it was entered. */
    private fun editedEvent(row: TxnEntity, occurredOn: LocalDate, channel: Channel = Channel.MANUAL) = TransactionSaved(
        id = row.id, direction = direction(row.direction), amountMinor = row.amountMinor, categoryId = row.categoryId, accountId = row.accountId,
        channel = channel, isEdit = true, isBackfill = occurredOn.isBefore(LocalDate.parse(row.createdOnLocal)), occurredOn = occurredOn,
    )

    private fun direction(stored: String): TxnDirection = when (stored) {
        "in" -> TxnDirection.IN
        "transfer" -> TxnDirection.TRANSFER
        else -> TxnDirection.OUT
    }

    /** "It's right" on the mistake check: the patterns are stored with the save, in its transaction (CLAUDE.md rule 6). */
    private suspend fun suppress(patterns: List<String>, stamp: String) {
        if (patterns.isEmpty()) return
        db.ruleDao().insertSuppressions(patterns.distinct().map { MistakeSuppressionEntity(id = ids.newId(), patternKey = it, createdAt = stamp) })
    }

    /** P7 §0.2.1: what the logger needs to open [id] in edit mode; either leg of a transfer opens the pair. Null once deleted. */
    override suspend fun prefill(id: String): TxnPrefill? = db.withTransaction {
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
            time = row.storedTime(clock.zone),
        )
    }

    /** An edit may keep a row's current (even archived) account; switching to another needs a live one. */
    private suspend fun keptOrLive(id: String?, current: String?): String? = when (id) {
        null -> null
        current -> id
        else -> liveAccount(id).id
    }

    /** S-RE-10: soft delete; either leg of a transfer removes both. habit_log is never touched (S-HO-13), so the streak is unaffected. */
    suspend fun delete(id: String) {
        val event = db.serializedTransaction {
            val row = checkNotNull(db.txnDao().get(id)?.takeIf { it.deletedAt == null }) { TransactionProblem.NOT_FOUND.key }
            val stamp = Instant.now(clock).toDbTime()
            listOfNotNull(row, row.transferPeerTxnId?.let { db.txnDao().get(it) }).filter { it.deletedAt == null }.forEach {
                db.txnDao().update(it.copy(deletedAt = stamp, updatedAt = stamp, version = it.version + 1))
            }
            TransactionDeleted(id = row.id, categoryId = row.categoryId, amountMinor = row.amountMinor)
        }
        runAfterCommit { events.publish(event) }
    }

    /** The ports' edge (S1-C5): a broken rule is `Validation` with a [TransactionProblem] key, never an exception. */
    override suspend fun saveTransaction(draft: TransactionDraft): PennyResult<SaveSummary> = adapterEdge { save(draft) }

    override suspend fun editTransaction(id: String, edit: TxnEdit): PennyResult<Unit> = adapterEdge { edit(id, edit) }

    /** The port's edge (S1-C5): a missing or already deleted row is NotFound, never an exception. */
    override suspend fun deleteTransaction(id: String): PennyResult<Unit> =
        if (db.txnDao().get(id)?.takeIf { it.deletedAt == null } == null) {
            PennyResult.Err(PennyError.NotFound)
        } else {
            adapterEdge { delete(id) }
        }

    private suspend fun singleRow(draft: TransactionDraft, base: TxnEntity): TxnEntity {
        val categoryId = requireNotNull(draft.categoryId) { TransactionProblem.PICK_CATEGORY.key }
        val category = checkNotNull(db.categoryDao().get(categoryId)?.takeIf { it.deletedAt == null }) { TransactionProblem.CATEGORY_GONE.key }
        require(!category.isArchived) { TransactionProblem.CATEGORY_ARCHIVED.key }
        val account = draft.accountId?.let { liveAccount(it) }
        return when (draft.mode) {
            AddMode.INCOME -> {
                require(category.kind == "income") { TransactionProblem.PICK_INCOME_CATEGORY.key }
                base.copy(direction = "in", categoryId = categoryId, accountId = account?.id)
            }
            else -> {
                require(category.kind == "expense") { TransactionProblem.PICK_EXPENSE_CATEGORY.key }
                // P7 §0.2.7: the bucket is the category's default; there is no override and no "why" any more.
                val bucket = category.defaultBucket?.let(Bucket::parse) ?: error("Category has no bucket")
                base.copy(direction = "out", categoryId = categoryId, accountId = account?.id, bucket = bucket.name, isExcluded = bucket == Bucket.EXCLUDED)
            }
        }
    }

    /** S-AD-9: two linked, excluded rows. Never a category, never a bucket (ADR-09). */
    private suspend fun transferRows(draft: TransactionDraft, base: TxnEntity): List<TxnEntity> {
        val from = liveAccount(requireNotNull(draft.fromAccountId) { TransactionProblem.TWO_ACCOUNTS.key })
        val to = liveAccount(requireNotNull(draft.toAccountId) { TransactionProblem.TWO_ACCOUNTS.key })
        require(from.id != to.id) { TransactionProblem.TWO_ACCOUNTS.key }
        val peerId = UUID.nameUUIDFromBytes("${draft.id}/to".toByteArray()).toString()
        val shared = base.copy(direction = "transfer", isExcluded = true, source = "transfer")
        return listOf(
            shared.copy(accountId = from.id, transferRole = "from", transferPeerTxnId = peerId),
            shared.copy(id = peerId, accountId = to.id, transferRole = "to", transferPeerTxnId = draft.id),
        )
    }

    private suspend fun liveAccount(id: String) =
        checkNotNull(db.accountDao().get(id)?.takeIf { it.deletedAt == null && !it.isArchived }) { TransactionProblem.ACCOUNT_UNAVAILABLE.key }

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
