package app.pennypulse.domain.budget

import app.pennypulse.domain.money.Money

/** One budgeted category as the Home calculations see it. */
data class FlexInput(
    val effectiveLimit: Money,
    val spent: Money,
    /** Included in [spent]. */
    val spentToday: Money = Money.ZERO,
    /** Effective flexibility 1, bucket DEBT or bucket EXCLUDED (S-HO-3). */
    val committed: Boolean,
)

data class SafeToSpendResult(
    val displayed: Money,
    val uncapped: Money,
    val cap: Money,
    val capApplied: Boolean,
    val baseline: Money,
    val flexibleTotal: Money,
    val flexibleRemaining: Money,
    val expectedRemaining: Money,
    /** Positive when ahead of pace, negative when behind. */
    val ahead: Money,
    /** Flexible spend logged today: shown against [displayed] instead of eating into it. */
    val spentToday: Money = Money.ZERO,
    /** [displayed] minus [spentToday]; negative once today's allowance is overspent. */
    val leftToday: Money = displayed,
)

object SafeToSpend {
    /**
     * S-HO-3. [committedMinor] is reserved for goal envelopes (Phase 2, FR-87) and is 0 throughout
     * Phase 1; it is subtracted from the flexible money still to spend.
     */
    fun compute(
        inputs: List<FlexInput>,
        clock: PeriodClock,
        committedMinor: Money = Money.ZERO,
    ): SafeToSpendResult {
        val flex = inputs.filter { !it.committed }
        val flexibleTotal = Money(flex.sumOf { it.effectiveLimit.minor })
        val flexibleRemaining =
            Money(
                (flex.sumOf { maxOf(0L, it.effectiveLimit.minor - it.spent.minor) } - committedMinor.minor).coerceAtLeast(0L),
            )
        // Today's allowance is fixed at the start of the day from everything spent on earlier days, so yesterday's overspend
        // shrinks it and underspend grows it, while spending today leaves it unchanged and is shown against it.
        val remainingAtDayStart =
            Money(
                (flex.sumOf { maxOf(0L, it.effectiveLimit.minor - (it.spent.minor - it.spentToday.minor)) } - committedMinor.minor)
                    .coerceAtLeast(0L),
            )
        val spentToday = Money(flex.sumOf { it.spentToday.minor })
        val uncapped = Money(maxOf(0L, remainingAtDayStart.minor / clock.remaining))
        val baseline = Money(flexibleTotal.minor / clock.daysInPeriod)
        val cap = Money(baseline.minor * 3 / 2) // floor(1.5 × baseline)
        val expected = Money(Math.floorDiv(2 * flexibleTotal.minor * clock.remaining + clock.daysInPeriod, 2L * clock.daysInPeriod))
        return SafeToSpendResult(
            displayed = minOf(uncapped, cap),
            uncapped = uncapped,
            cap = cap,
            capApplied = uncapped > cap,
            baseline = baseline,
            flexibleTotal = flexibleTotal,
            flexibleRemaining = flexibleRemaining,
            expectedRemaining = expected,
            ahead = flexibleRemaining - expected,
            spentToday = spentToday,
            leftToday = minOf(uncapped, cap) - spentToday,
        )
    }
}
