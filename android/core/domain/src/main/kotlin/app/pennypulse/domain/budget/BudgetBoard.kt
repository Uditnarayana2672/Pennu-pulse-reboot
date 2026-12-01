package app.pennypulse.domain.budget

import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/** One limit with the category facts the board needs. [bucket] is the bucket the limit is counted under (frozen once its period closes). */
data class BoardLimit(
    val categoryId: String,
    val name: String,
    val icon: String,
    val bucket: Bucket,
    val flexibility: Int,
    val limit: Money,
    val carriedIn: Money,
    val spent: Money,
    val rollover: RolloverMode,
    /** The part of [spent] that occurred on the as-of day; safe-to-spend holds its figure steady through the day with it. */
    val spentToday: Money = Money.ZERO,
    /** The category's template key, when it came from one. */
    val templateKey: String? = null,
    /** A commitment by template, flexibility 1 or a recurring row (LLD 23 §4.3); see [app.pennypulse.domain.behaviour.Commitments]. */
    val fixed: Boolean = false,
    /**
     * What is due in this period when the category has a Debt schedule (P18): the EMIs falling in it, or what is owed. Null for every
     * other row, which are only ever "paid" once anything is spent.
     */
    val dueAmount: Money? = null,
)

/** An expense category without a limit in the viewed period (S-BU-12). */
data class BoardUnbudgeted(val categoryId: String, val name: String, val icon: String, val spent: Money)

/** [fixed]: paid / due instead of a pace verdict (SB6). Every [committed] row is fixed; a fixed row may still count in safe-to-spend. */
data class BudgetedRow(val limit: BoardLimit, val figures: LimitFigures, val committed: Boolean, val fixed: Boolean = committed)

data class BucketRow(val bucket: Bucket, val pct: Int, val target: Money, val allocated: Money, val spent: Money) {
    val overTarget: Money get() = (allocated - target).coerceAtLeast(Money.ZERO)

    /** How much of the target is allocated, capped at 100% for the bar. */
    val filled: Percent get() = if (target.minor <= 0) Percent(0) else Percent.ratio(minOf(allocated.minor, target.minor), target.minor)
    val breached: Boolean get() = allocated > target
}

data class BoardHeader(
    val expectedIncome: Money,
    val allocated: Money,
    /** Negative means over-allocated (S-BU-2). */
    val unallocated: Money,
    val spent: Money,
    val effective: Money,
    val pace: Percent,
    val carriedFromPrevious: Boolean,
)

data class BoardModel(val header: BoardHeader, val buckets: List<BucketRow>, val rows: List<BudgetedRow>, val unbudgeted: List<BoardUnbudgeted>)

object BudgetBoardBuilder {
    /** Effective flexibility 1, DEBT or EXCLUDED: not part of day-to-day money (S-HO-3, comp `isCommitted`). */
    fun isCommitted(bucket: Bucket, flexibility: Int): Boolean = flexibility == 1 || bucket == Bucket.DEBT || bucket == Bucket.EXCLUDED

    /**
     * S-BU-2..S-BU-7, S-BU-12. [asOf] is only used for pace: a closed period shows pace 100 minus a day (all days completed),
     * a future period shows 0. Rows: committed first, then by name. Bucket target is floor(income x pct / 100).
     */
    fun build(
        period: PeriodSpan,
        asOf: LocalDate,
        expectedIncome: Money,
        pct: BucketPercentages,
        limits: List<BoardLimit>,
        unbudgeted: List<BoardUnbudgeted>,
        carriedFromPrevious: Boolean,
    ): BoardModel {
        val clock = PaceCalculator.clock(period, asOf)
        val pace = if (asOf.isAfter(period.endsOn)) Percent.ratio(clock.daysInPeriod.toLong(), clock.daysInPeriod.toLong()) else clock.pace
        val rows = limits.map {
            val committed = isCommitted(it.bucket, it.flexibility)
            val fixed = committed || it.fixed
            BudgetedRow(it, LimitMath.figures(it.limit, it.carriedIn, it.spent, pace, fixed, it.dueAmount), committed, fixed)
        }
            .sortedWith(compareByDescending<BudgetedRow> { it.committed }.thenBy { it.limit.name.lowercase() })
        val allocated = Money(limits.sumOf { it.limit.minor })
        val buckets = Bucket.userSelectable.map { b ->
            val inBucket = limits.filter { it.bucket == b }
            BucketRow(
                b,
                pct[b],
                Money(Math.floorDiv(expectedIncome.minor * pct[b], 100L)),
                Money(inBucket.sumOf { it.limit.minor }),
                Money(inBucket.sumOf { it.spent.minor }),
            )
        }
        val header = BoardHeader(
            expectedIncome,
            allocated,
            expectedIncome - allocated,
            Money(limits.sumOf { it.spent.minor }),
            Money(limits.sumOf { it.limit.minor + it.carriedIn.minor }),
            pace,
            carriedFromPrevious,
        )
        return BoardModel(header, buckets, rows, unbudgeted.sortedBy { it.name.lowercase() })
    }

    /** Note under a bucket row (S-BU-4, comp `noteTxt`). */
    sealed interface BucketNote {
        data class Over(val by: Money) : BucketNote

        data object NothingAllocated : BucketNote

        data class Spent(val amount: Money) : BucketNote
    }

    fun note(row: BucketRow): BucketNote = when {
        row.allocated > row.target -> BucketNote.Over(row.allocated - row.target)
        row.allocated.isZero && row.target.minor > 0 -> BucketNote.NothingAllocated
        else -> BucketNote.Spent(row.spent)
    }
}
