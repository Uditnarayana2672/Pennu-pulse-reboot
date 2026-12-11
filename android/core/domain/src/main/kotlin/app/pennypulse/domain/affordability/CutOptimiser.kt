package app.pennypulse.domain.affordability

import java.time.LocalDate

/**
 * What a set of spending changes does (N27): [freed] is the money the changes free before the target date, [gap] what is still missing
 * there (zero when the plan fits), [safeBy] the earliest date the full payment is safe with the changes.
 */
data class CutOutcome(val changes: List<SpendingChange>, val freed: Long, val gap: Long, val safeBy: LocalDate?) {
    val closes: Boolean get() = gap <= 0L
}

/**
 * N27, the cut optimiser and the engine behind the cut picker. Pure and deterministic (AF-C4).
 *
 * A change lowers one category's expected spending by [SpendingChange.reduceBy] in every budget period that starts on or before the
 * target date (the deadline, else today): the money freed there is what the payment can use. Expected amounts are what is still to be
 * spent (limit or pace, less what is already spent), so a change can never take a category below what has been spent (AF-E47).
 */
class CutOptimiser(private val rules: AffordRules) {
    /** The smallest set of at most `cutMaxChanges` changes that makes paying in full by the target date safe, greedy (N27 step 1..4). */
    fun suggest(
        request: AffordRequest,
        state: FinancialState,
    ): CutOutcome {
        val target = target(request, state)
        val affected = state.spending.periods.filter { !it.firstDay.isAfter(target) }
        val candidates = state.categories.filter { it.flexibility >= MIN_FLEX }
            .map { c -> c to affected.maxOfOrNull { it.byCategory[c.id] ?: 0L }.let { it ?: 0L } }
            .filter { it.second > 0L }
            .sortedWith(compareByDescending<Pair<CutCandidate, Long>> { it.first.flexibility }.thenByDescending { it.second }.thenBy { it.first.id })
        var changes = emptyList<SpendingChange>()
        var gap = gapOf(request, state, changes, target, rules.cutMaxShareBps)
        for ((category, largest) in candidates) {
            if (gap <= 0L || changes.size >= rules.cutMaxChanges) break
            val cap = EmiMath.share(largest, rules.cutMaxShareBps)
            val best = if (cap > 0L) smallestReduction(request, state, changes, category.id, cap, target) else null
            if (best != null) {
                changes = changes + SpendingChange(category.id, best)
                gap = gapOf(request, state, changes, target, rules.cutMaxShareBps)
            }
        }
        return outcome(request, state, changes, rules.cutMaxShareBps)
    }

    /**
     * The picker's live line: the same engine re-run with the user's changes (they may drag further than the cap, so no share cap here).
     * "Still ₹2,300 short" is [CutOutcome.gap]; "✓ Safe by 12 Jan" is [CutOutcome.safeBy] with [CutOutcome.closes].
     */
    fun outcome(
        request: AffordRequest,
        state: FinancialState,
        changes: List<SpendingChange>,
        capBps: Int = FULL,
    ): CutOutcome {
        val target = target(request, state)
        val cut = apply(state, changes, target, capBps)
        val projection = CashProjector(rules).project(cut)
        val solver = HeadroomSolver(projection, rules)
        val gap = (request.amount - solver.m()[projection.dayOf(target).coerceIn(0, projection.lastDay)]).coerceAtLeast(0L)
        return CutOutcome(changes, freed(state, cut), gap, solver.earliestFullDate(request.amount, state.payCycleDays))
    }

    /** Whether [changes] follow N19's rule for cuts: flexible categories only (flex ≥ 4), within the change limit, one change a category. */
    fun allowed(
        state: FinancialState,
        changes: List<SpendingChange>,
    ): Boolean =
        changes.size <= rules.cutMaxChanges &&
            changes.map { it.categoryId }.distinct().size == changes.size &&
            changes.all { c -> state.categories.any { it.id == c.categoryId && it.flexibility >= MIN_FLEX } && c.reduceBy > 0L }

    /** The state with [changes] applied to every period starting on or before [through]; each period's reduction is capped at [capBps] of its amount. */
    fun apply(
        state: FinancialState,
        changes: List<SpendingChange>,
        through: LocalDate,
        capBps: Int = FULL,
    ): FinancialState {
        if (changes.isEmpty()) return state
        val periods = state.spending.periods.map { p ->
            if (p.firstDay.isAfter(through)) {
                p
            } else {
                p.copy(
                    byCategory = p.byCategory.mapValues { (id, amount) ->
                        val change = changes.firstOrNull { it.categoryId == id } ?: return@mapValues amount
                        val cut = if (change.stop) amount else minOf(change.reduceBy, EmiMath.share(amount, capBps))
                        amount - cut
                    },
                )
            }
        }
        return state.copy(spending = state.spending.copy(periods = periods))
    }

    private fun smallestReduction(
        request: AffordRequest,
        state: FinancialState,
        chosen: List<SpendingChange>,
        categoryId: String,
        cap: Long,
        target: LocalDate,
    ): Long? {
        fun gapWith(r: Long) = gapOf(request, state, chosen + SpendingChange(categoryId, r), target, rules.cutMaxShareBps)
        val before = gapOf(request, state, chosen, target, rules.cutMaxShareBps)
        val atCap = gapWith(cap)
        if (atCap >= before) return null
        if (atCap > 0L) return cap
        // The gap only gets smaller as the cut grows: the smallest whole-rupee amount that closes it.
        var lo = 1L
        var hi = (cap + RUPEE - 1) / RUPEE
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (gapWith(mid * RUPEE) <= 0L) hi = mid else lo = mid + 1
        }
        return minOf(lo * RUPEE, cap)
    }

    private fun gapOf(
        request: AffordRequest,
        state: FinancialState,
        changes: List<SpendingChange>,
        target: LocalDate,
        capBps: Int,
    ): Long {
        val projection = CashProjector(rules).project(apply(state, changes, target, capBps))
        return (request.amount - HeadroomSolver(projection, rules).m()[projection.dayOf(target).coerceIn(0, projection.lastDay)]).coerceAtLeast(0L)
    }

    private fun freed(
        before: FinancialState,
        after: FinancialState,
    ): Long = before.spending.periods.sumOf { it.total } - after.spending.periods.sumOf { it.total }

    private fun target(
        request: AffordRequest,
        state: FinancialState,
    ): LocalDate = request.deadline?.let { maxOf(it, state.today) } ?: state.today

    companion object {
        /** N19: only categories with flexibility 4 or 5 can be cut. */
        const val MIN_FLEX = 4
        private const val FULL = 10_000
        private const val RUPEE = 100L
    }
}
