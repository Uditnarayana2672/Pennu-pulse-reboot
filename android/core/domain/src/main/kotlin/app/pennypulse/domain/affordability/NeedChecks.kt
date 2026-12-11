package app.pennypulse.domain.affordability

import app.pennypulse.domain.model.Bucket
import java.time.temporal.ChronoUnit

/**
 * N6: what the engine would like confirmed before it answers (the "need list"). Only raises needs; whether they are worth asking is the
 * value-of-information test (§7.3) and the dialogue planner. [NeedItem.required] ones cannot be skipped.
 */
class NeedChecks(private val rules: AffordRules) {
    fun of(
        facts: AffordFacts,
        state: FinancialState,
        request: AffordRequest?,
    ): List<NeedItem> {
        val needs = mutableListOf<NeedItem>()
        val income = facts.income
        val monthly = state.monthlyTakeHome
        val t2 = request != null && Tiers.of(request, state, rules) == Tier.T2

        if (monthly <= 0L && state.income.isEmpty()) needs += NeedItem(NeedKind.ASK_INCOME, required = true)
        if (staleBalance(state) || t2) needs += NeedItem(NeedKind.CONFIRM_BALANCE)
        if (noFixedCostsKnown(facts, state)) needs += NeedItem(NeedKind.ASK_FIXED_COSTS, required = true)
        if (salaryAmountChanged(facts)) needs += NeedItem(NeedKind.CONFIRM_SALARY_AMOUNT)
        if (income.salaryDayDrifted) needs += NeedItem(NeedKind.CONFIRM_SALARY_DAY)
        if (request != null && monthly > 0L && (t2 || request.amount * 10_000L > rules.commitmentsCheckIncomeShareBps.toLong() * monthly)) {
            needs += NeedItem(NeedKind.CONFIRM_COMMITMENTS)
        }
        if (untracked(facts, monthly)) needs += NeedItem(NeedKind.ASK_UNTRACKED)
        if (state.cards.any { it.dueDay == null }) needs += NeedItem(NeedKind.ASK_CARD_DUE)
        if (t2 && repeatingUnknownPayment(facts, state)) needs += NeedItem(NeedKind.ASK_IS_EMI)
        return needs.sortedBy { ORDER.indexOf(it.kind) }
    }

    private fun staleBalance(state: FinancialState): Boolean = state.freshness.any { it.fact == FactKind.BALANCE && it.stale }

    /** "No Debt categories, no flex-1 limits, no budget" (the three together, N6). */
    private fun noFixedCostsKnown(
        facts: AffordFacts,
        state: FinancialState,
    ): Boolean {
        val hasLimits = facts.periods.any { it.lines.isNotEmpty() }
        val hasFlex1 = facts.categories.any { it.flexibility == 1 && it.bucket != Bucket.EXCLUDED }
        return state.commitments.isEmpty() && !hasLimits && !hasFlex1
    }

    /** The salary logged this period differs from the profile by more than the share, or it was not confirmed for a long time. */
    private fun salaryAmountChanged(facts: AffordFacts): Boolean {
        val profile = facts.income.profileMonthly ?: return false
        val received = facts.income.receivedInCurrent
        if (profile > 0L && received > 0L && Math.abs(received - profile) * 10_000L > rules.salaryDeltaBps.toLong() * profile) return true
        val confirmed = facts.income.lastConfirmedSalaryOn ?: return false
        return ChronoUnit.DAYS.between(confirmed, facts.today) > rules.salaryDays
    }

    /** The biggest anchor gap left more out of the accounts than was logged by more than the share of the income. */
    private fun untracked(
        facts: AffordFacts,
        monthly: Long,
    ): Boolean {
        val gap = facts.capture.maxOfOrNull { it.unlogged } ?: return false
        return monthly > 0L && gap * 10_000L > rules.gapIncomeShareBps.toLong() * monthly
    }

    /** The same amount (within ±2%) near the same day of the month in two or more periods, in a category that is not a commitment already. */
    private fun repeatingUnknownPayment(
        facts: AffordFacts,
        state: FinancialState,
    ): Boolean {
        val monthly = state.monthlyTakeHome
        if (monthly <= 0L) return false
        val committed = facts.categories.filter { it.debt != null || it.bucket == Bucket.DEBT }.map { it.id }.toSet()
        val entries = facts.history.filter { it.categoryId !in committed && it.amount * 10_000L >= rules.repeatMinIncomeShareBps.toLong() * monthly }
        // An EMI comes once a month: an amount that also repeats inside its own month is everyday spending, not a payment.
        return entries.any { a ->
            entries.none { c -> c !== a && c.categoryId == a.categoryId && sameMonth(a, c) && close(a, c) } &&
                entries.any { b ->
                    a !== b &&
                        a.categoryId == b.categoryId &&
                        !sameMonth(a, b) &&
                        close(a, b) &&
                        Math.abs(a.date.dayOfMonth - b.date.dayOfMonth) <= SAME_DAY_WINDOW
                }
        }
    }

    private fun close(
        a: HistoryEntry,
        b: HistoryEntry,
    ) = Math.abs(a.amount - b.amount) * 10_000L <= rules.dedupToleranceBps.toLong() * a.amount

    private fun sameMonth(
        a: HistoryEntry,
        b: HistoryEntry,
    ) = a.date.year == b.date.year && a.date.month == b.date.month

    private companion object {
        const val SAME_DAY_WINDOW = 2

        /** N12: the order of impact on the verdict. */
        val ORDER = listOf(
            NeedKind.ASK_INCOME,
            NeedKind.CONFIRM_BALANCE,
            NeedKind.ASK_FIXED_COSTS,
            NeedKind.CONFIRM_SALARY_AMOUNT,
            NeedKind.CONFIRM_SALARY_DAY,
            NeedKind.CONFIRM_COMMITMENTS,
            NeedKind.ASK_UNTRACKED,
            NeedKind.ASK_CARD_DUE,
            NeedKind.ASK_IS_EMI,
        )
    }
}
