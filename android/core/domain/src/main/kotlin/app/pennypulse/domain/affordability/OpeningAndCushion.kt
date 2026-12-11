package app.pennypulse.domain.affordability

import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.period.PeriodSpan

/** N10: what the user can actually use today. */
data class OpeningResult(val opening: Long, val parts: List<AccountPart>)

object OpeningPosition {
    /**
     * Bank + cash + wallet, an overdrawn account counting negative (AF-E21); less To-review expenses (treated as spent: safer); less money
     * reserved for goals, except the emergency fund (it is the cushion, N11) and a goal linked to this purchase (AF-E34).
     * Liability accounts are not subtracted (their dues are commitments, N7); asset accounts are unrealised and left out.
     */
    fun of(facts: AffordFacts): OpeningResult {
        val parts = facts.accounts.filter { it.kind == AccountKind.BANK || it.kind == AccountKind.CASH || it.kind == AccountKind.WALLET }
            .map { AccountPart(it.id, it.name, it.balance) }
        val reserved = facts.reservations.filter { !it.isEmergencyFund && !it.linkedToPurchase }.sumOf { it.amount }
        val pending = facts.pending.sumOf { it.amount }
        return OpeningResult(parts.sumOf { it.balance } - pending - reserved, parts)
    }
}

object CushionPlanner {
    /**
     * N11, in order: the user's saved cushion; the emergency-fund goal's money (AF-E35); else a default of
     * [AffordRules.cushionDefaultMonthsTenths] tenths of a month of [monthlyCommittedAndEssential], marked as an assumption.
     */
    fun kept(
        facts: AffordFacts,
        rules: AffordRules,
        monthlyCommittedAndEssential: Long,
    ): Cushion =
        when {
            facts.savedCushion != null -> Cushion(facts.savedCushion.coerceAtLeast(0L), CushionSource.SAVED)
            facts.emergencyFundSaved != null -> Cushion(facts.emergencyFundSaved.coerceAtLeast(0L), CushionSource.EMERGENCY_FUND)
            else -> Cushion(monthlyCommittedAndEssential * rules.cushionDefaultMonthsTenths / 10L, CushionSource.DEFAULT)
        }

    /** An emergency is evaluated with no cushion as the base case; the cushion it would use is reported from [kept]. */
    fun forRequest(
        kept: Cushion,
        request: AffordRequest?,
    ): Cushion = if (request?.type == RequestType.EMERGENCY) Cushion(0L, CushionSource.EMERGENCY_ZERO) else kept

    /** One month of what is committed plus essential (NEEDS, flexibility 2..3) in the period after the current one. */
    fun monthlyCommittedAndEssential(
        facts: AffordFacts,
        timeline: List<PeriodSpan>,
        commitments: List<Commitment>,
        spending: SpendingModel,
    ): Long {
        val span = timeline.getOrNull(1) ?: timeline.first()
        val committed = commitments.filter {
            when (it) {
                is Commitment.Dated -> it.date in span
                is Commitment.Undated -> it.periodStart in span
            }
        }.sumOf { it.amount }
        val essentialIds = facts.categories.filter { it.bucket == Bucket.NEEDS && it.flexibility in 2..3 }.map { it.id }.toSet()
        val period = spending.periods.firstOrNull { it.spanStart == span.startsOn }
        val essential = period?.byCategory?.filterKeys { it in essentialIds }?.values?.sum() ?: 0L
        return committed + essential
    }
}
