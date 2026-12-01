package app.pennypulse.core.data.debt

import androidx.room.withTransaction
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.DebtDetailEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtPosition
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtStore
import app.pennypulse.domain.debt.DebtValidator
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [DebtStore] on the main database, so the Drive backup carries it. Saving or removing a schedule re-derives the open periods' limits. */
class RoomDebtStore @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val sync: DebtLimitSync) : DebtStore {
    private val schedule = DebtSchedule(clock)

    override fun observe(): Flow<List<DebtPosition>> =
        db.invalidationTracker.createFlow("debt_detail", "txn").map { db.withTransaction { load() } }

    override suspend fun load(): List<DebtPosition> = db.debtDao().live().map { position(it) }

    override suspend fun find(categoryId: String): DebtPosition? = db.debtDao().find(categoryId)?.takeIf { it.deletedAt == null }?.let { position(it) }

    override suspend fun save(detail: DebtDetail): PennyResult<Unit> {
        val problems = DebtValidator.validate(detail, schedule)
        if (problems.isNotEmpty()) return PennyResult.Err(PennyError.Validation(problems.associate { it.field.name.lowercase() to it.code }))
        db.serializedTransaction { write(detail) }
        return PennyResult.Ok(Unit)
    }

    /** Writes the row and re-derives the limits. Callers already inside a transaction (the category form) join it. */
    suspend fun write(detail: DebtDetail) {
        val now = Instant.now(clock).toDbTime()
        val old = db.debtDao().find(detail.categoryId)?.takeIf { it.deletedAt == null }
        db.debtDao().upsert(
            DebtDetailEntity(
                categoryId = detail.categoryId, debtType = detail.type.stored, emiAmountMinor = detail.emiAmount?.minor,
                lastDueMonth = detail.lastDueMonth?.toString(), dueDay = detail.dueDay, totalOwedMinor = detail.totalOwed?.minor,
                counterpartyName = detail.counterparty?.trim()?.ifEmpty { null }, dueOn = detail.dueOn?.toString(),
                createdAt = old?.createdAt ?: now, updatedAt = now, deletedAt = null, version = (old?.version ?: 0) + 1,
            ),
        )
        sync.syncAll()
    }

    override suspend fun remove(categoryId: String) {
        db.serializedTransaction { delete(categoryId) }
    }

    suspend fun delete(categoryId: String) {
        db.debtDao().softDelete(categoryId, Instant.now(clock).toDbTime())
        sync.stop(categoryId)
    }

    private suspend fun position(row: DebtDetailEntity): DebtPosition {
        val detail = row.toDebtDetail(clock.zone)
        val spent = db.debtDao().spentBetween(row.categoryId, detail.createdOn.toString(), FAR_FUTURE)
        return DebtPosition(detail, Money(spent))
    }

    private companion object {
        const val FAR_FUTURE = "9999-12-31"
    }
}
