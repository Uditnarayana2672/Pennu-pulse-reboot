package app.pennypulse.domain.affordability

import java.time.LocalDate

/**
 * N20 (AF14): for T2 requests and any plan whose lowest headroom is under 10% of the cushion, re-run the schedule under a late salary (S1:
 * every salary event moves, and so do commitments with no date, which are paid on salary day) and under dearer essentials (S2). They are
 * run on their own, so the report can say which one bites. A plan that fails stays recommended if nothing is better, labelled tight.
 */
internal class StressTester(private val e: Evaluation) {
    private val late = scenario(StressScenario.SALARY_LATE)
    private val dearer = scenario(StressScenario.ESSENTIALS_UP)

    private class Run(val scenario: StressScenario, val projection: Projection)

    private fun scenario(kind: StressScenario): Run {
        val s = e.state
        val changed =
            when (kind) {
                StressScenario.SALARY_LATE -> {
                    val days = e.rules.stressSalaryDelayDays.toLong()
                    s.copy(
                        income = s.income.map { it.copy(date = it.date.plusDays(days)) },
                        commitments = s.commitments.map {
                            if (it is Commitment.Undated &&
                                it.periodStart.isAfter(s.today)
                            ) {
                                it.copy(periodStart = it.periodStart.plusDays(days))
                            } else {
                                it
                            }
                        },
                    )
                }
                // A rate rise is tested on the loan's own schedule (AffordEngine), never as a change to the state.
                StressScenario.RATE_UP -> s
                StressScenario.ESSENTIALS_UP ->
                    s.copy(
                        spending = s.spending.copy(
                            periods = s.spending.periods.map { p ->
                                p.copy(
                                    byCategory = p.byCategory.mapValues { (id, v) ->
                                        if (id in
                                            s.spending.essentialIds
                                        ) {
                                            v + ceilDiv(v * e.rules.stressEssentialUpliftBps, 10_000L)
                                        } else {
                                            v
                                        }
                                    },
                                )
                            },
                        ),
                    )
            }
        return Run(kind, CashProjector(e.rules).project(changed, null, cushion = e.projection.cushion))
    }

    /** Whether [option] holds up. Null shortfall means it never goes under the cushion in either scenario. */
    fun test(option: PlanOption): StressResult {
        var worst = 0L
        var worstDate: LocalDate? = null
        var worstScenario: StressScenario? = null
        for (run in listOf(late, dearer)) {
            val p = run.projection
            val payments = option.payments.map { p.dayOf(it.date) to it.amount }.filter { it.first in 0..p.lastDay }.sortedBy { it.first }
            val start = payments.firstOrNull()?.first ?: continue
            var paid = 0L
            var next = 0
            for (d in start..p.lastDay) {
                while (next < payments.size && payments[next].first <= d) paid += payments[next++].second
                val short = -(p.headroom[d] - paid)
                if (short > worst) {
                    worst = short
                    worstDate = p.days[d]
                    worstScenario = run.scenario
                }
            }
        }
        return StressResult(passed = worst <= 0L, worstDate = worstDate, shortfall = worst.coerceAtLeast(0L), scenario = worstScenario)
    }
}
