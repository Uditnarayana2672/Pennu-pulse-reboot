package app.pennypulse.domain.affordability

import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.SpendKind
import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.period.PeriodSpan

/**
 * N8, with the budget as the spending plan (AF-C12, AF26). Per variable category, one expected amount per period, spread evenly per day:
 *  - current period: `max(effectiveLimit, paceProjection) − spent`, never below zero; nothing spent yet means the effective limit;
 *  - later periods: `max(planLimit, 3-period average)`, where a period with no limits of its own uses the latest budget as its plan;
 *  - a category without a limit uses its 3-period average; unallocated money is never spending.
 * Entries above `spikeMultiple` times the category's median are left out of averages. Lumpy categories are not projected by pace.
 */
class SpendingModeler(private val rules: AffordRules, private val behaviour: BehaviourRules) {
    fun model(
        facts: AffordFacts,
        timeline: List<PeriodSpan>,
    ): SpendingModel {
        val plan = BudgetPlan(facts)
        val variable = facts.categories.filter { it.debt == null && it.bucket != Bucket.EXCLUDED && !BudgetCommittedSource.isCommitted(it, behaviour) }
        val averages = variable.associate { it.id to average(facts, it.id) }
        val overPace = mutableListOf<OverPace>()
        val periods = timeline.mapIndexed { index, span ->
            val amounts = variable.mapNotNull { category ->
                val avg = averages.getValue(category.id)
                val amount =
                    if (index == 0) {
                        current(facts, plan, span, category, avg, overPace)
                    } else {
                        later(plan, span, category.id, avg)
                    }
                if (amount > 0L) category.id to amount else null
            }.toMap()
            PeriodSpending(span.startsOn, span.endsOn, if (index == 0) facts.today else span.startsOn, amounts)
        }
        val fallback = timeline.drop(1).filter { plan.usesFallback(it) }.map { it.startsOn }
        val essential = variable.filter { it.bucket == Bucket.NEEDS && it.flexibility in 2..3 }.map { it.id }.toSet()
        return SpendingModel(periods, residualPerDay(facts), overPace, fallback, essential)
    }

    private fun current(
        facts: AffordFacts,
        plan: BudgetPlan,
        span: PeriodSpan,
        category: CategoryFact,
        average: Long,
        overPace: MutableList<OverPace>,
    ): Long {
        val line = plan.line(span, category.id)
        val spent = category.spentCurrent
        if (line == null) return (average - spent).coerceAtLeast(0L)
        val effective = line.effective
        if (spent <= 0L) return effective.coerceAtLeast(0L)
        val clock = PaceCalculator.clock(span, facts.today)
        if (category.kind == SpendKind.LUMPY || clock.completed == 0) return (effective - spent).coerceAtLeast(0L)
        val projected = ceilDiv(spent * clock.daysInPeriod, clock.completed.toLong())
        if (projected > effective) overPace += OverPace(category.id, projected, effective)
        return (maxOf(effective, projected) - spent).coerceAtLeast(0L)
    }

    private fun later(
        plan: BudgetPlan,
        span: PeriodSpan,
        categoryId: String,
        average: Long,
    ): Long = maxOf(plan.limitFor(span, categoryId), average)

    /** The 3-period average of a category with one-off spikes removed; rounded up, so it is never optimistic. */
    private fun average(
        facts: AffordFacts,
        categoryId: String,
    ): Long {
        if (facts.pastPeriods.isEmpty()) return 0L
        val first = facts.pastPeriods.minOf { it.startsOn }
        val last = facts.pastPeriods.maxOf { it.endsOn }
        val entries = facts.history.filter { it.categoryId == categoryId && !it.date.isBefore(first) && !it.date.isAfter(last) }
        if (entries.isEmpty()) return 0L
        val kept = if (entries.size >= MIN_FOR_MEDIAN) {
            val median = entries.map { it.amount }.sorted()[entries.size / 2]
            entries.filter { it.amount <= median * rules.spikeMultiple }
        } else {
            entries
        }
        return ceilDiv(kept.sumOf { it.amount }, facts.pastPeriods.size.toLong())
    }

    /** N8: when anchors show only part of the spending is logged, add the average unlogged amount per day. Rounded up. */
    private fun residualPerDay(facts: AffordFacts): Long {
        val samples = facts.capture.filter { it.days > 0 }
        val logged = samples.sumOf { it.logged }
        val unlogged = samples.sumOf { it.unlogged.coerceAtLeast(0L) }
        val total = logged + unlogged
        if (samples.isEmpty() || total <= 0L || unlogged <= 0L) return 0L
        val rateBps = logged * 10_000L / total
        if (rateBps >= rules.captureRateFloorBps) return 0L
        return ceilDiv(unlogged, samples.sumOf { it.days }.toLong())
    }

    private companion object {
        const val MIN_FOR_MEDIAN = 3
    }
}

internal fun ceilDiv(
    a: Long,
    b: Long,
): Long = -Math.floorDiv(-a, b)
