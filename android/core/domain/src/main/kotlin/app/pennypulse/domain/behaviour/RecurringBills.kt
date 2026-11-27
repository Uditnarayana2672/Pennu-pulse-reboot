package app.pennypulse.domain.behaviour

import app.pennypulse.domain.budget.plan.PlanEntry
import app.pennypulse.domain.budget.plan.RecurringDetector
import app.pennypulse.domain.period.PeriodSpan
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

    fun entryIds(periods: List<PeriodSpan>, entries: List<SpendEntry>): Set<String> {
        val plan = entries.mapNotNull { e -> e.categoryId?.let { PlanEntry(e.id, it, e.date, e.amount, e.note) } }
        val groups = plan.groupBy { it.categoryId to RecurringDetector.label(it) }
        return RecurringDetector.detect(periods, plan).filter { it.label.isNotBlank() }.flatMapTo(HashSet()) { bill ->
            val group = groups.getValue(bill.categoryId to bill.label)
            val postedRarely = periods.all { span -> group.count { it.date in span } <= MAX_PER_PERIOD }
            val near = group.filter { kotlin.math.abs(it.amount.minor - bill.typical.minor) * 100 <= bill.typical.minor * TOLERANCE_PERCENT }
            val seen = periods.count { span -> near.any { it.date in span } }
            val spaced = near.map { it.date }.sorted().zipWithNext().all { (a, b) -> ChronoUnit.DAYS.between(a, b) >= MIN_GAP_DAYS }
            if (postedRarely && spaced && seen >= 2) near.map { it.id } else emptyList()
        }
    }
}
