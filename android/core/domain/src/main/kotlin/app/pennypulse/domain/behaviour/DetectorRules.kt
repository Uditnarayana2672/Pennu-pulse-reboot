package app.pennypulse.domain.behaviour

import java.time.LocalTime

/** `behaviour.routine` (LLD 23 §5.3, SB7). */
data class RoutineRules(
    val windowDays: Int = 28,
    val minDays: Int = 4,
    val minSpanDays: Int = 7,
    val minWeeks: Int = 2,
    /** Several payments packed into this many days are a burst: described, never a habit. */
    val burstMaxDays: Int = 4,
    val burstMinEntries: Int = 4,
    val describeMinDays: Int = 3,
    val timeMinDays: Int = 4,
    val timeHalfWindowMin: Int = 45,
    /** Two amount clusters whose medians differ by at least this many times, each on [bimodalMinDays] days, are two routines. */
    val bimodalRatio: Int = 2,
    val bimodalMinDays: Int = 4,
    val amountBandPct: Int = 35,
    val weekdaySharePct: Int = 80,
    val minWeekendObserved: Int = 2,
    val dormantWeeks: Int = 2,
)

/** `behaviour.addOn` (LLD 23 §5.4). */
data class AddOnRules(val maxShareOfAnchorPct: Int = 40, val minDays: Int = 4)

/** `behaviour.smallLeak` (LLD 23 §5.5): a routine at most this big, or this share of the category's budget when that is smaller. */
data class SmallLeakRules(val maxMinor: Long = 15_000, val maxBudgetSharePct: Int = 5)

/** `behaviour.occasion` (LLD 23 §5.6). */
data class OccasionRules(
    val spikeFactor: Int = 3,
    val spikePercentile: Int = 90,
    /** A category needs this many entries before any of its days can be a spike (as budget planning does). */
    val minCategoryEntries: Int = 3,
    val clusterDays: Int = 3,
    /** A day is above its category's usual level when above this many percent of the median day. */
    val clusterElevatedPct: Int = 200,
    val sequenceHours: Int = 3,
    val minComparable: Int = 2,
)

/** `behaviour.repayment` (LLD 23 §5.8): candidates only. */
data class RepaymentRules(val windowDays: Int = 21, val splitMaxN: Int = 6)

/** `behaviour.drift` (LLD 23 §5.9). */
data class DriftRules(
    val categoryPctPerPeriod: Int = 10,
    val categoryPeriods: Int = 3,
    val pricePct: Int = 15,
    val priceMinEntries: Int = 3,
    val paydayDays: Int = 5,
    val paydayFactorPct: Int = 150,
    val paydayPeriods: Int = 2,
    val lateNightFrom: LocalTime = LocalTime.of(22, 0),
    val lateNightTo: LocalTime = LocalTime.of(2, 0),
    val duplicateMinutes: Int = 2,
    val periodStartDays: Int = 7,
    /** The first week holding at least this share of a period's non-fixed spending (an even month is about 23%). */
    val periodStartSharePct: Int = 40,
    val periodStartPeriods: Int = 2,
    val batchSharePct: Int = 50,
)
