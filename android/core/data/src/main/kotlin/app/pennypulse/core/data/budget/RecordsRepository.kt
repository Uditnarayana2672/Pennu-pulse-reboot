package app.pennypulse.core.data.budget

import androidx.room.withTransaction
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.budget.RecordsBoard
import app.pennypulse.domain.budget.RecordsView
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.RecordsReader
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The Records page's read side (S-RE-1..S-RE-6). Writes go through [TransactionRepository]. */
class RecordsRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : RecordsReader {
    private val planner = PeriodPlanner(clock)

    override fun observe(periodId: String): Flow<RecordsView?> =
        db.invalidationTracker.createFlow("budget_period", "txn", "category", "account").map { db.withTransaction { load(periodId) } }

    private suspend fun load(periodId: String): RecordsView? {
        val all = db.budgetPeriodDao().all()
        val period = all.firstOrNull { it.id == periodId } ?: return null
        val span = PeriodSpan(period.id, LocalDate.parse(period.startsOn), LocalDate.parse(period.endsOn))
        val spans = all.map { PeriodSpan(it.id, LocalDate.parse(it.startsOn), LocalDate.parse(it.endsOn)) }
        val categories = db.categoryDao().allLive().associateBy { it.id }
        val accounts = db.accountDao().allLive().associateBy { it.id }
        val rows = db.txnDao().livePeriod(periodId)
        val byId = rows.associateBy { it.id }
        val txns = rows.map { t ->
            t.toRecordTxn(categories[t.categoryId], accounts[t.accountId], accounts[byId[t.transferPeerTxnId]?.accountId])
        }
        val today = LocalDate.now(clock)
        return RecordsView(
            periodId,
            span,
            hasPrevious = all.indexOfFirst { it.id == periodId } > 0,
            hasNext = planner.canNavigateForward(span, spans, today),
            model = RecordsBoard.build(span, today, txns),
        )
    }
}

internal fun TxnEntity.toRecordTxn(category: CategoryEntity?, account: AccountEntity?, peer: AccountEntity?): RecordTxn =
    RecordTxn(
        id = id, direction = direction, transferRole = transferRole, amount = Money(amountMinor),
        occurredOn = LocalDate.parse(occurredOnLocal), occurredAt = Instant.parse(occurredAt),
        createdOn = LocalDate.parse(createdOnLocal), createdAt = Instant.parse(createdAt), source = source,
        isExcluded = isExcluded, categoryId = categoryId, categoryName = category?.name, categoryIcon = category?.icon,
        bucket = bucket, note = note, accountId = accountId, accountName = account?.name,
        peerAccountName = peer?.name, version = version, origin = EntryOrigin.parse(entryMethod), counterparty = merchant,
    )
