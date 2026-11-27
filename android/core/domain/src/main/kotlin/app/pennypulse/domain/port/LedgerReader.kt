package app.pennypulse.domain.port

import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.TimeBasis
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.LocalTime

/** The row's time evidence (LLD 23 §4.1). [clock] is in the row's own zone, and only when [basis] has one. */
data class EntryTime(val basis: TimeBasis, val clock: LocalTime?, val daypart: Daypart?, val loggingSessionId: String?)

data class LedgerEntry(val txn: RecordTxn, val periodId: String?, val needsReview: Boolean, val peerAccountId: String? = null, val time: EntryTime? = null)

data class LedgerHistory(val periods: List<PeriodSpan>, val firstEntry: LocalDate?)

/** Read-only access for the agent's ledger queries. Resolving a period here never creates one. */
interface LedgerReader {
    suspend fun history(): LedgerHistory

    suspend fun entries(from: LocalDate, to: LocalDate): List<LedgerEntry>

    suspend fun entry(id: String): LedgerEntry?
}
