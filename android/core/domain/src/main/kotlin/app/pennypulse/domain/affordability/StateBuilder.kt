package app.pennypulse.domain.affordability

import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.period.PeriodPlanner
import java.time.Clock
import java.time.temporal.ChronoUnit

/**
 * N5: reads everything once into a [FinancialState] stamped with a `dataVersion` (a hash of the facts, so any write that changes
 * what the engine reads changes it; no schema change needed). Pure: time comes from the injected [clock] and the facts' own `today`.
 */
class StateBuilder(private val clock: Clock, private val rules: AffordRules = AffordRules(), private val behaviour: BehaviourRules = BehaviourRules()) {
    private val planner = PeriodPlanner(clock)
    private val schedule = DebtSchedule(clock)

    fun build(
        facts: AffordFacts,
        request: AffordRequest? = null,
    ): FinancialState {
        val timeline = PeriodTimeline.build(facts, planner, rules.horizonMaxDays)
        val sources = listOf(
            DebtScheduleSource(schedule),
            BudgetCommittedSource(behaviour),
            CardDueSource(),
            UserConfirmedSource(rules, rules.horizonMaxDays),
        ).map { it.commitments(facts, timeline) }
        val assumptions = (sources.flatMap { it.assumptions }).toMutableList()
        val commitments = dropPaidByPending(sources.flatMap { it.items }, facts.pending, timeline.first(), rules.dedupToleranceBps)

        val spending = SpendingModeler(rules, behaviour).model(facts, timeline)
        val income = IncomeModeler(rules).model(facts, timeline)
        assumptions += income.assumptions
        if (spending.residualPerDay > 0L) assumptions += Assumption(AssumptionCode.CAPTURE_RESIDUAL)
        if (facts.dataDepthDays < rules.thinHistoryDays) assumptions += Assumption(AssumptionCode.THIN_HISTORY)

        val opening = OpeningPosition.of(facts)
        val monthly = CushionPlanner.monthlyCommittedAndEssential(facts, timeline, commitments, spending)
        val kept = CushionPlanner.kept(facts, rules, monthly)
        if (kept.source == CushionSource.DEFAULT) assumptions += Assumption(AssumptionCode.DEFAULT_CUSHION)

        val freshness = freshness(facts)
        if (freshness.any { it.fact == FactKind.BALANCE && it.stale }) assumptions += Assumption(AssumptionCode.STALE_BALANCE)
        if (income.events.isEmpty() && commitments.isEmpty() && spending.periods.all { it.total == 0L }) {
            assumptions += Assumption(AssumptionCode.NO_BUDGET_OR_HISTORY)
        }

        val state = FinancialState(
            today = facts.today,
            opening = opening.opening,
            openingParts = opening.parts,
            cushion = CushionPlanner.forRequest(kept, request),
            cushionKept = kept,
            income = income.events,
            commitments = commitments,
            spending = spending,
            reserved = facts.reservations,
            freshness = freshness,
            dataDepthDays = facts.dataDepthDays,
            dataVersion = facts.hashCode().toLong(),
            assumptions = assumptions.distinct(),
            needs = emptyList(),
            payCycleDays = timeline.first().lengthInDays,
            monthlyTakeHome = facts.income.profileMonthly ?: facts.periods.first().expectedIncome ?: 0L,
            monthlyDebt = monthlyDebt(commitments, timeline),
            cards = facts.accounts.filter { it.kind == AccountKind.CARD }.map { CardInfo(it.id, it.dueDay, (-it.balance).coerceAtLeast(0L)) },
            categories = facts.categories.filter { it.id in spending.periods.flatMap { p -> p.byCategory.keys } }
                .map { CutCandidate(it.id, it.name, it.flexibility) },
        )
        return state.copy(needs = NeedChecks(rules).of(facts, state, request))
    }

    /** What the Debt schedules take in the period after this one: a whole month of EMIs, not what is left of this one. */
    private fun monthlyDebt(
        commitments: List<Commitment>,
        timeline: List<app.pennypulse.domain.period.PeriodSpan>,
    ): Long {
        val span = timeline.getOrNull(1) ?: timeline.first()
        return commitments.filter { it.source == CommitmentSource.DEBT_SCHEDULE }.filter {
            when (it) {
                is Commitment.Dated -> it.date in span
                is Commitment.Undated -> it.periodStart in span
            }
        }.sumOf { it.amount }
    }

    private fun freshness(facts: AffordFacts): List<FactFreshness> {
        val anchors = facts.accounts.filter { it.kind == AccountKind.BANK || it.kind == AccountKind.CASH || it.kind == AccountKind.WALLET }
            .mapNotNull { it.latestAnchorOn }
        val balanceAge = anchors.maxOrNull()?.let { ChronoUnit.DAYS.between(it, facts.today).toInt() }
        val salaryAge = facts.income.lastConfirmedSalaryOn?.let { ChronoUnit.DAYS.between(it, facts.today).toInt() }
        return listOf(
            FactFreshness(FactKind.BALANCE, balanceAge, balanceAge == null || balanceAge > rules.balanceDays),
            FactFreshness(FactKind.SALARY, salaryAge, salaryAge == null || salaryAge > rules.salaryDays),
        )
    }
}
