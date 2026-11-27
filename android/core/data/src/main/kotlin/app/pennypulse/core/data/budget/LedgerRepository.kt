package app.pennypulse.core.data.budget

import androidx.room.withTransaction
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.EntryTime
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class LedgerRepository @Inject constructor(private val db: PennyDatabase, private val zone: ZoneId) : LedgerReader {
    override suspend fun history(): LedgerHistory = db.withTransaction {
        val periods = db.budgetPeriodDao().all().map { PeriodSpan(it.id, LocalDate.parse(it.startsOn), LocalDate.parse(it.endsOn)) }
        LedgerHistory(periods, db.txnDao().firstLiveDate()?.let(LocalDate::parse))
    }

    override suspend fun entries(from: LocalDate, to: LocalDate): List<LedgerEntry> = db.withTransaction {
        val rows = db.txnDao().between(from.toString(), to.toString())
        project(rows.filterNot { it.direction == "transfer" && it.transferRole == "to" }, rows)
    }

    override suspend fun entry(id: String): LedgerEntry? = db.withTransaction {
        val row = db.txnDao().get(id)?.takeIf { it.deletedAt == null } ?: return@withTransaction null
        project(listOf(row), listOf(row)).single()
    }

    private suspend fun project(rows: List<TxnEntity>, peers: List<TxnEntity>): List<LedgerEntry> {
        if (rows.isEmpty()) return emptyList()
        val categories = db.categoryDao().allLive().associateBy { it.id }
        val accounts = db.accountDao().allLive().associateBy { it.id }
        val marked = db.reviewDao().markedIds().toHashSet()
        val byId = peers.associateBy { it.id }
        return rows.map { row ->
            val peerId = row.transferPeerTxnId?.let { byId[it] ?: db.txnDao().get(it) }?.takeIf { it.deletedAt == null }?.accountId
            LedgerEntry(
                row.toRecordTxn(categories[row.categoryId], accounts[row.accountId], accounts[peerId]),
                row.budgetPeriodId,
                row.id in marked || row.transferPeerTxnId in marked,
                peerId,
                row.storedTime(zone).let { EntryTime(it.basis, it.clock, it.daypart, row.loggingSessionId) },
            )
        }
    }
}
