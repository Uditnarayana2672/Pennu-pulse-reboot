package app.pennypulse.domain.port

import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

data class LedgerEntry(val txn: RecordTxn, val periodId: String?, val needsReview: Boolean, val peerAccountId: String? = null)

data class LedgerHistory(val periods: List<PeriodSpan>, val firstEntry: LocalDate?)

/** Read-only access for the agent's ledger queries. Resolving a period here never creates one. */
interface LedgerReader {
    suspend fun history(): LedgerHistory

    suspend fun entries(from: LocalDate, to: LocalDate): List<LedgerEntry>

    suspend fun entry(id: String): LedgerEntry?
}
