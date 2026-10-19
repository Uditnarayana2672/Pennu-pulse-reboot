package app.pennypulse.core.data.budget

import androidx.room.withTransaction
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.budget.RecordsBoard
import app.pennypulse.domain.budget.RecordsModel
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class RecordsData(val periodId: String, val span: PeriodSpan, val hasPrevious: Boolean, val hasNext: Boolean, val model: RecordsModel)

/** The Records page's read side (S-RE-1..S-RE-6). Writes go through [TransactionRepository]. */
class RecordsRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) {
    private val planner = PeriodPlanner(clock)

    fun observe(periodId: String): Flow<RecordsData?> =
        db.invalidationTracker.createFlow("budget_period", "txn", "category", "account").map { db.withTransaction { load(periodId) } }

    private suspend fun load(periodId: String): RecordsData? {
        val all = db.budgetPeriodDao().all()
        val period = all.firstOrNull { it.id == periodId } ?: return null
        val span = PeriodSpan(period.id, LocalDate.parse(period.startsOn), LocalDate.parse(period.endsOn))
        val spans = all.map { PeriodSpan(it.id, LocalDate.parse(it.startsOn), LocalDate.parse(it.endsOn)) }
        val categories = db.categoryDao().allLive().associateBy { it.id }
        val accounts = db.accountDao().allLive().associateBy { it.id }
        val rows = db.txnDao().livePeriod(periodId)
        val byId = rows.associateBy { it.id }
        val txns = rows.map { t ->
            val category = t.categoryId?.let { categories[it] }
            RecordTxn(
                id = t.id, direction = t.direction, transferRole = t.transferRole, amount = Money(t.amountMinor),
                occurredOn = LocalDate.parse(t.occurredOnLocal), occurredAt = Instant.parse(t.occurredAt),
                createdOn = LocalDate.parse(t.createdOnLocal), createdAt = Instant.parse(t.createdAt), source = t.source,
                isExcluded = t.isExcluded, categoryId = t.categoryId, categoryName = category?.name, categoryIcon = category?.icon,
                bucket = t.bucket, why = t.why, merchant = t.merchant, note = t.note, accountId = t.accountId,
                accountName = t.accountId?.let {
                    accounts[it]?.name
                },
                peerAccountName = t.transferPeerTxnId?.let { byId[it]?.accountId }?.let { accounts[it]?.name },
                version = t.version,
            )
        }
        val today = LocalDate.now(clock)
        return RecordsData(
            periodId,
            span,
            hasPrevious = all.indexOfFirst { it.id == periodId } > 0,
            hasNext = planner.canNavigateForward(span, spans, today),
            model = RecordsBoard.build(span, today, txns),
        )
    }
}
