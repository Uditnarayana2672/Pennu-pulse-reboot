package app.pennypulse.domain.affordability

import app.pennypulse.domain.period.PeriodSpan

/** What N9 found: the salary events, and what it had to assume. */
data class IncomeResult(val events: List<IncomeEvent>, val assumptions: List<Assumption>)

/**
 * N9: confirmed income only. A salary event on each period's first day; this period's budget income while the salary has not
 * arrived, the profile income for later ones. Pending credits, refunds and freelance money are never counted; user-stated future
 * income is a [ScenarioEvent] and never part of the base case.
 */
class IncomeModeler(private val rules: AffordRules) {
    fun model(
        facts: AffordFacts,
        timeline: List<PeriodSpan>,
    ): IncomeResult {
        val events = mutableListOf<IncomeEvent>()
        val assumptions = mutableListOf<Assumption>()
        val current = facts.periods.first()
        val expectedNow = current.expectedIncome ?: facts.income.profileMonthly
        val receivedThreshold = expectedNow?.let { it * rules.salaryReceivedShareBps / 10_000L }
        val alreadyReceived = receivedThreshold != null && facts.income.receivedInCurrent >= receivedThreshold && facts.income.receivedInCurrent > 0L

        timeline.forEachIndexed { index, span ->
            if (index == 0) {
                if (alreadyReceived || expectedNow == null) return@forEachIndexed
                // The salary lands on the period's first day. If that day has passed and nothing arrived, it is not counted.
                if (span.startsOn >= facts.today) {
                    events += IncomeEvent(span.startsOn, expectedNow, "salary:${span.startsOn}")
                } else {
                    assumptions += Assumption(AssumptionCode.SALARY_NOT_RECEIVED)
                }
            } else {
                val amount = facts.income.profileMonthly ?: facts.periods.firstOrNull { it.span.id == span.id }?.expectedIncome ?: expectedNow
                if (amount != null && amount > 0L) events += IncomeEvent(span.startsOn, amount, "salary:${span.startsOn}")
            }
        }
        if (events.isEmpty() && !alreadyReceived) assumptions += Assumption(AssumptionCode.NO_INCOME)
        return IncomeResult(events, assumptions)
    }
}
