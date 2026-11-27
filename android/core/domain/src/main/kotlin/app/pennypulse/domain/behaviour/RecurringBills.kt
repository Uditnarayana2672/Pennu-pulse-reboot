package app.pennypulse.domain.behaviour

import app.pennypulse.domain.budget.plan.PlanEntry
import app.pennypulse.domain.budget.plan.RecurringDetector
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * LLD 23 §4.3 rule 3, per entry: a bill that comes back in at least two periods (the existing [RecurringDetector]: same category and
 * note wording, amounts within 10%), paid once or twice a period, at least [MIN_GAP_DAYS] days apart. Only the entries near the usual
 * amount are bills. A note is needed: unnoted entries in one category would match each other by amount alone. The gap keeps a new
 * habit that happens to start at the end of a period (two juices two days apart) from reading as a bill.
 */
object RecurringBills {
    private const val MAX_PER_PERIOD = 2
    private const val TOLERANCE_PERCENT = 10
    private const val MIN_GAP_DAYS = 10L

    /** A bill seen in the last finished period that hasn't been paid in the current one yet. */
    data class Upcoming(val categoryId: String, val amount: Money, val dueOn: LocalDate)

    /**
     * The bills still to come in [period] (§4.3): found in the finished [history], paid in the latest of those periods (a cancelled
     * subscription drops out) and not seen in [current]. Expected at the median amount on the median day of the period.
     */
    fun upcoming(history: List<PeriodSpan>, period: PeriodSpan, before: List<SpendEntry>, current: List<SpendEntry>): List<Upcoming> {
        val latest = history.lastOrNull() ?: return emptyList()
        val ids = entryIds(history, before)
        val bills = before.filter { it.id in ids }.groupBy { it.categoryId to NoteKey.of(it.note) }
        return bills.mapNotNull { (key, entries) ->
            val categoryId = key.first ?: return@mapNotNull null
            if (entries.none { it.date in latest }) return@mapNotNull null
            val typical = OccasionFinder.median(entries.map { it.amount.minor }.sorted())
            val paid = current.any { e ->
                e.categoryId == categoryId && NoteKey.of(e.note) == key.second && near(e.amount.minor, typical)
            }
            if (paid) return@mapNotNull null
            val offsets = entries.mapNotNull { e -> history.firstOrNull { e.date in it }?.let { ChronoUnit.DAYS.between(it.startsOn, e.date) } }.sorted()
            val dueOn = period.startsOn.plusDays(offsets[offsets.size / 2])
            Upcoming(categoryId, Money(typical), dueOn).takeIf { dueOn <= period.endsOn }
        }
    }

    private fun near(amount: Long, typical: Long) = kotlin.math.abs(amount - typical) * 100 <= typical * TOLERANCE_PERCENT

    fun entryIds(periods: List<PeriodSpan>, entries: List<SpendEntry>): Set<String> {
        val plan = entries.mapNotNull { e -> e.categoryId?.let { PlanEntry(e.id, it, e.date, e.amount, e.note) } }
        val groups = plan.groupBy { it.categoryId to RecurringDetector.label(it) }
        return RecurringDetector.detect(periods, plan).filter { it.label.isNotBlank() }.flatMapTo(HashSet()) { bill ->
            val group = groups.getValue(bill.categoryId to bill.label)
            val postedRarely = periods.all { span -> group.count { it.date in span } <= MAX_PER_PERIOD }
            val near = group.filter { near(it.amount.minor, bill.typical.minor) }
            val seen = periods.count { span -> near.any { it.date in span } }
            val spaced = near.map { it.date }.sorted().zipWithNext().all { (a, b) -> ChronoUnit.DAYS.between(a, b) >= MIN_GAP_DAYS }
            if (postedRarely && spaced && seen >= 2) near.map { it.id } else emptyList()
        }
    }
}
