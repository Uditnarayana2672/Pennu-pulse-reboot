package app.pennypulse.domain.behaviour

import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * One outgoing entry as the engine sees it (LLD 23 §5.1). Only real spending: transfers, excluded entries and the EXCLUDED bucket
 * (investments, "Unaccounted") never get here (DS-10). [needsReview] entries are kept so they can be counted, never summed (DS-09).
 */
data class SpendEntry(
    val id: String,
    val date: LocalDate,
    val amount: Money,
    val categoryId: String?,
    val categoryName: String?,
    val note: String?,
    /** When the row was saved. The user's logging record (coverage, §4.5) is made of these days. */
    val createdOn: LocalDate,
    val needsReview: Boolean = false,
    val basis: TimeBasis = TimeBasis.UNKNOWN,
    val clock: LocalTime? = null,
    val daypart: Daypart? = null,
    val loggingSessionId: String? = null,
    val createdAt: Instant? = null,
    /** Confirmed money back for this payment; [amount] is then the personal cost (LLD 23 §4.4). */
    val recovered: Money = Money.ZERO,
) {
    /** The payment as recorded. */
    val paid: Money get() = amount + recovered
}

/** What the engine knows about a category. [limit] is the effective limit (limit + carried in) of the analysed period, null without one. */
data class CategoryFacts(
    val id: String,
    val name: String,
    val templateKey: String? = null,
    val flexibility: Int? = null,
    val limit: Money? = null,
    /** The Budget board's fixed flag (template, flexibility 1, a recurring row, DEBT/EXCLUDED: part A). */
    val fixedOnBoard: Boolean = false,
    /** `budget_limit.flexibility_override` of the analysed period, when it differs from the category's own. */
    val limitOverride: Int? = null,
)

/**
 * The ledger slice (LLD 23 §5.1): the last few budget periods and the current one, plus anything the question's own window needs.
 * [periods] are oldest first. [zeroConfirmed] and [smsHealthy] are coverage inputs with no writer yet (P17 Phase 0 Q4): empty today.
 */
data class LedgerSlice(
    val periods: List<PeriodSpan>,
    val entries: List<SpendEntry>,
    val categories: Map<String, CategoryFacts>,
    val zeroConfirmed: Set<LocalDate> = emptySet(),
    val smsHealthy: Set<LocalDate> = emptySet(),
    /** Money that came in: only for repayment candidates and the payday pattern. Never part of any spending total. */
    val incoming: List<SpendEntry> = emptyList(),
    /** What the user chose, named and hid (LLD 23 §7, §10). */
    val choices: SpendChoiceData = SpendChoiceData(),
) {
    /** Entries that count in totals: everything but rows waiting in To review. */
    val counted: List<SpendEntry> by lazy { entries.filter { !it.needsReview } }

    fun periodOf(date: LocalDate): PeriodSpan? = periods.firstOrNull { date in it }

    fun name(categoryId: String?): String? = categoryId?.let { categories[it]?.name } ?: entries.firstOrNull { it.categoryId == categoryId }?.categoryName

    companion object {
        /** The engine's view of saved entries: outgoing spending only (DS-10). */
        fun spending(entries: List<LedgerEntry>): List<SpendEntry> = entries.filter { e ->
            val txn = e.txn
            txn.direction == "out" && !txn.isExcluded && txn.transferRole == null && bucketOf(txn.bucket) != Bucket.EXCLUDED
        }.map(::entryOf)

        /** Income received: not transfers, not excluded rows, not To-review rows. */
        fun income(entries: List<LedgerEntry>): List<SpendEntry> =
            entries.filter { it.txn.direction == "in" && !it.txn.isExcluded && it.txn.transferRole == null && !it.needsReview }.map(::entryOf)

        private fun entryOf(e: LedgerEntry): SpendEntry {
            val txn = e.txn
            return SpendEntry(
                txn.id, txn.occurredOn, txn.amount, txn.categoryId, txn.categoryName, txn.note, txn.createdOn, e.needsReview,
                e.time?.basis ?: TimeBasis.UNKNOWN, e.time?.clock, e.time?.daypart, e.time?.loggingSessionId, txn.createdAt,
            )
        }

        private fun bucketOf(stored: String?): Bucket? = stored?.let { runCatching { Bucket.parse(it) }.getOrNull() }
    }
}
