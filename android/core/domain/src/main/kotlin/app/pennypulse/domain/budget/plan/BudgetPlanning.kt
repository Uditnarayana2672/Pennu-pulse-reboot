package app.pennypulse.domain.budget.plan

import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.math.BigInteger
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * The maths behind "set my budget for next month" (LLD 22 §14.3, P16a part D). Pure Kotlin, money in minor units as Long: no model
 * ever writes a number; the phone computes every limit here and the review form shows it.
 */

/** One expense entry that counts toward a budget: transfers and EXCLUDED entries are filtered out by the reader, not here. */
data class PlanEntry(val id: String, val categoryId: String, val date: LocalDate, val amount: Money, val note: String? = null)

/** An expense category as planning sees it. [fixed] means committed (flexibility 1 or DEBT) and is also set from recurring bills. */
data class PlanCategory(
    val id: String,
    val name: String,
    val bucket: Bucket,
    val rollover: RolloverMode,
    val currentLimit: Money?,
    val fixed: Boolean,
    /** Spent so far in the TARGET period: a limit is never set below it (LLD 22 §14.3). */
    val spentInTarget: Money = Money.ZERO,
)

enum class BasisChoice { THIS_PERIOD, LAST_PERIOD, AVG_3 }

enum class Trend { UP, DOWN, SAME }

/** An entry more than three times the category's median, set aside unless the user says to include it (BG-04). */
data class Spike(val entryId: String, val amount: Money)

data class BasisRow(
    val categoryId: String,
    val name: String,
    /** Spend in the basis, projected to a full period when the period is unfinished, with spikes left out. */
    val spent: Money,
    /** The same spend with spikes counted. */
    val spentWithSpikes: Money,
    val average3: Money,
    val currentLimit: Money?,
    val fixed: Boolean,
    val rollover: RolloverMode,
    val spikes: List<Spike>,
    val trend: Trend,
    val hasHistory: Boolean,
)

data class BasisReport(
    val basis: BasisChoice,
    val daysUsed: Int,
    val daysTotal: Int,
    val projected: Boolean,
    val rows: List<BasisRow>,
    val totalSpent: Money,
    val income: Money?,
    val savings: Money?,
    /** Distinct days with an entry, across everything read (BG-02 needs at least [BudgetBasis.MIN_DATA_DAYS]). */
    val daysOfData: Int,
    val periodsOfData: Int,
) {
    val thinData: Boolean get() = daysOfData < BudgetBasis.MIN_DATA_DAYS
}

object BudgetBasis {
    const val MIN_DATA_DAYS = 10
    private const val SPIKE_FACTOR = 3
    private const val SPIKE_MIN_ENTRIES = 3
    private const val AVERAGE_PERIODS = 3
    private const val TREND_BAND_PERCENT = 5

    /**
     * [periods] are every known period, oldest first. The basis period is the one holding [today] (THIS_PERIOD), the latest finished one
     * (LAST_PERIOD) or the mean of up to three finished ones (AVG_3). An unfinished basis period is projected to its full length from the
     * days used; spikes are not projected, they are listed apart.
     */
    fun compute(
        basis: BasisChoice,
        today: LocalDate,
        periods: List<PeriodSpan>,
        entries: List<PlanEntry>,
        categories: List<PlanCategory>,
        income: Money?,
    ): BasisReport {
        val finished = periods.filter { it.endsOn < today }
        val current = periods.firstOrNull { today in it }
        val window: List<PeriodSpan> = when (basis) {
            BasisChoice.THIS_PERIOD -> listOfNotNull(current)
            BasisChoice.LAST_PERIOD -> listOfNotNull(finished.lastOrNull())
            BasisChoice.AVG_3 -> finished.takeLast(AVERAGE_PERIODS).ifEmpty { listOfNotNull(current) }
        }
        val daysTotal = window.firstOrNull()?.let { days(it) } ?: 0
        val unfinished = window.singleOrNull()?.let { today <= it.endsOn && today >= it.startsOn } == true && basis == BasisChoice.THIS_PERIOD
        val daysUsed = if (unfinished) ChronoUnit.DAYS.between(window.single().startsOn, today).toInt() + 1 else daysTotal
        val inWindow = entries.filter { e -> window.any { e.date in it } }
        val history = finished.takeLast(AVERAGE_PERIODS)

        val rows = categories.map { category ->
            val own = inWindow.filter { it.categoryId == category.id }
            val spikes = spikesOf(own)
            val spikeIds = spikes.map { it.entryId }.toSet()
            val base = own.filterNot { it.id in spikeIds }.sumOf { it.amount.minor } / windowCount(basis, window)
            val withSpikes = own.sumOf { it.amount.minor } / windowCount(basis, window)
            val projected = if (unfinished && daysUsed > 0) mulDiv(base, daysTotal.toLong(), daysUsed.toLong()) else base
            val avg = average(entries.filter { it.categoryId == category.id }, history)
            BasisRow(
                categoryId = category.id,
                name = category.name,
                spent = Money(projected),
                spentWithSpikes = Money(if (unfinished && daysUsed > 0) mulDiv(withSpikes, daysTotal.toLong(), daysUsed.toLong()) else withSpikes),
                average3 = Money(avg),
                currentLimit = category.currentLimit,
                fixed = category.fixed,
                rollover = category.rollover,
                spikes = spikes,
                trend = trend(projected, avg),
                hasHistory = entries.any { it.categoryId == category.id },
            )
        }
        val total = rows.sumOf { it.spent.minor }
        return BasisReport(
            basis, daysUsed, daysTotal, unfinished, rows, Money(total), income, income?.let { Money(it.minor - total) },
            entries.map { it.date }.distinct().size, periods.count { p -> entries.any { it.date in p } },
        )
    }

    private fun days(period: PeriodSpan) = ChronoUnit.DAYS.between(period.startsOn, period.endsOn).toInt() + 1

    private fun windowCount(basis: BasisChoice, window: List<PeriodSpan>): Long = if (basis == BasisChoice.AVG_3) window.size.coerceAtLeast(1).toLong() else 1L

    private fun average(own: List<PlanEntry>, history: List<PeriodSpan>): Long {
        if (history.isEmpty()) return 0
        val total = history.sumOf { p -> own.filter { it.date in p }.sumOf { it.amount.minor } }
        return total / history.size
    }

    private fun trend(current: Long, average: Long): Trend {
        if (average <= 0) return Trend.SAME
        val band = average * TREND_BAND_PERCENT / 100
        return when {
            current > average + band -> Trend.UP
            current < average - band -> Trend.DOWN
            else -> Trend.SAME
        }
    }

    /** More than three times the category's median, with at least three entries so a small sample never makes a "spike". */
    fun spikesOf(entries: List<PlanEntry>): List<Spike> {
        if (entries.size < SPIKE_MIN_ENTRIES) return emptyList()
        val sorted = entries.map { it.amount.minor }.sorted()
        val median = if (sorted.size % 2 == 1) sorted[sorted.size / 2] else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
        if (median <= 0) return emptyList()
        return entries.filter { it.amount.minor > median * SPIKE_FACTOR }.map { Spike(it.id, it.amount) }
    }
}

internal fun mulDiv(value: Long, by: Long, over: Long): Long =
    BigInteger.valueOf(value).multiply(BigInteger.valueOf(by)).divide(BigInteger.valueOf(over)).toLong()

enum class Strategy { SAME_AS_BASIS, TRIM_OVERSPEND, SAVE_MORE, AVERAGE }

/** What the user asked for beyond the strategy (LLD 22 §14.2). */
sealed interface Adjustment {
    data class SaveMore(val amount: Money) : Adjustment

    data class Cut(val categoryId: String, val percent: Int) : Adjustment

    data class Keep(val categoryId: String) : Adjustment
}

enum class Reason { BASIS, AVERAGE, TRIMMED, CUT, SAVE_MORE, KEPT, FIXED, ROLLOVER_KEPT, SCALED_TO_INCOME, SPENT_FLOOR, INCLUDES_SPIKE }

data class SuggestedLimit(
    val categoryId: String,
    val name: String,
    val limit: Money,
    /** Against the basis spend, in basis points (10,000 = 100%); null when there was no basis spend. */
    val changeBasisPoints: Long?,
    val reason: Reason,
)

data class Suggestion(
    val rows: List<SuggestedLimit>,
    val total: Money,
    /** Income minus the savings goal when income is known. */
    val ceiling: Money?,
    val scaledToIncome: Boolean,
    /** For SAVE_MORE: what the cuts really freed, and the part of the ask they could not (BG-08). */
    val freed: Money?,
    val shortfall: Money?,
    /** Categories with no history, left without a limit (BG-07). */
    val noHistory: List<String>,
)

/** One category's limit while the rules are applied in turn. [locked] limits (fixed, kept or carrying over) are never cut or scaled. */
private class Work(val row: BasisRow, var limit: Long, var reason: Reason, val locked: Boolean)

object LimitSuggester {
    private const val UNDER_5000_UNIT = 10_000L
    private const val OVER_5000_UNIT = 50_000L
    private const val ROUNDING_THRESHOLD = 500_000L
    private const val BASIS_POINTS = 10_000L
    private const val MAX_ADJUST_STEPS = 10_000

    /**
     * Computes one limit per budgetable category. Rules (LLD 22 §14.3): fixed costs keep their basis; spikes are left out unless
     * [includeSpikes]; EXCLUDED categories never get a limit (ADR-05); the total never passes income minus [savingsGoal]; limits round to
     * ₹100 below ₹5,000 and ₹500 above; no limit falls below what is already spent in the target period; a category with no history is
     * listed apart and gets no limit.
     */
    fun suggest(
        strategy: Strategy,
        adjustments: List<Adjustment>,
        basis: BasisReport,
        categories: List<PlanCategory>,
        savingsGoal: Money = Money.ZERO,
        includeSpikes: Boolean = false,
    ): Suggestion {
        val byId = categories.associateBy { it.id }
        val eligible = basis.rows.filter { byId[it.categoryId]?.bucket?.isBudgetable == true }
        val keep = adjustments.filterIsInstance<Adjustment.Keep>().map { it.categoryId }.toSet()
        val work = eligible.filter { it.hasHistory }.map { start(it, strategy, includeSpikes, keep) }
        applyCuts(work, adjustments.filterIsInstance<Adjustment.Cut>().associate { it.categoryId to it.percent.coerceIn(0, 100) })
        val ask = adjustments.filterIsInstance<Adjustment.SaveMore>().sumOf { it.amount.minor }
        val (freed, shortfall) = if (ask > 0) saveMore(work, ask) else null to null
        val ceiling = basis.income?.let { Money((it.minor - savingsGoal.minor).coerceAtLeast(0)) }
        val scaled = fitToIncome(work, ceiling?.minor)
        applyFloor(work, byId)
        val rows = work.sortedBy { it.row.name.lowercase() }.map { w ->
            val base = w.row.spent.minor
            SuggestedLimit(w.row.categoryId, w.row.name, Money(w.limit), if (base > 0) (w.limit - base) * BASIS_POINTS / base else null, w.reason)
        }
        return Suggestion(rows, Money(rows.sumOf { it.limit.minor }), ceiling, scaled, freed, shortfall, eligible.filterNot { it.hasHistory }.map { it.name })
    }

    private fun start(row: BasisRow, strategy: Strategy, includeSpikes: Boolean, keep: Set<String>): Work {
        val spike = includeSpikes && row.spikes.isNotEmpty()
        val base = if (spike) row.spentWithSpikes.minor else row.spent.minor
        val current = row.currentLimit?.minor
        val average = row.average3.minor
        val (limit, reason) = when {
            row.categoryId in keep && current != null -> current to Reason.KEPT
            row.fixed -> base to Reason.FIXED
            strategy == Strategy.AVERAGE -> average to Reason.AVERAGE
            strategy == Strategy.TRIM_OVERSPEND && current != null && base > current ->
                (if (average in 1 until base) maxOf(current, average) else current) to Reason.TRIMMED
            row.rollover != RolloverMode.NONE && current != null -> current to Reason.ROLLOVER_KEPT
            else -> base to if (spike) Reason.INCLUDES_SPIKE else Reason.BASIS
        }
        return Work(row, limit, reason, locked = row.fixed || row.categoryId in keep || reason == Reason.ROLLOVER_KEPT)
    }

    private fun applyCuts(work: List<Work>, cuts: Map<String, Int>) {
        work.filter { !it.locked && it.row.categoryId in cuts }.forEach { w ->
            w.limit = w.limit * (100 - cuts.getValue(w.row.categoryId)) / 100
            w.reason = Reason.CUT
        }
    }

    /** Frees [ask] from the flexible categories in proportion to their size; returns what was freed and what could not be (BG-08). */
    private fun saveMore(work: List<Work>, ask: Long): Pair<Money, Money> {
        val flexible = work.filter { !it.locked && it.limit > 0 }
        val room = flexible.sumOf { it.limit }
        val target = ask.coerceAtMost(room)
        if (room > 0) {
            flexible.forEach { w ->
                w.limit -= mulDiv(w.limit, target, room)
                w.reason = Reason.SAVE_MORE
            }
        }
        val freed = room - flexible.sumOf { it.limit }
        return Money(freed) to Money((ask - freed).coerceAtLeast(0))
    }

    /** Scales the flexible limits down so the total fits [ceiling], then rounds; true when anything was scaled (BG-05). */
    private fun fitToIncome(work: List<Work>, ceiling: Long?): Boolean {
        var scaled = false
        if (ceiling != null && work.sumOf { it.limit } > ceiling) {
            val flexible = work.filter { !it.locked }
            val room = flexible.sumOf { it.limit }
            if (room > 0) {
                val allowed = (ceiling - (work.sumOf { it.limit } - room)).coerceAtLeast(0)
                flexible.forEach { w ->
                    w.limit = mulDiv(w.limit, allowed, room)
                    w.reason = Reason.SCALED_TO_INCOME
                }
                scaled = true
            }
        }
        for (w in work) w.limit = if (scaled && !w.locked) w.limit / unitFor(w.limit) * unitFor(w.limit) else roundNearest(w.limit, unitFor(w.limit))
        // Rounding to the nearest unit can push the total over the ceiling; step the largest flexible limits down by one unit.
        var guard = 0
        while (ceiling != null && work.sumOf { it.limit } > ceiling && guard++ < MAX_ADJUST_STEPS) {
            val victim = work.filter { !it.locked && it.limit > 0 }.maxByOrNull { it.limit } ?: break
            victim.limit = (victim.limit - unitFor(victim.limit)).coerceAtLeast(0)
            victim.reason = Reason.SCALED_TO_INCOME
            scaled = true
        }
        return scaled
    }

    /** Never below what is already spent in the period, even when that passes the ceiling: the spending has happened. */
    private fun applyFloor(work: List<Work>, byId: Map<String, PlanCategory>) {
        for (w in work) {
            val spent = byId.getValue(w.row.categoryId).spentInTarget.minor
            if (w.limit < spent) {
                w.limit = ceilTo(spent, unitFor(spent))
                w.reason = Reason.SPENT_FLOOR
            }
        }
    }

    private fun unitFor(minor: Long): Long = if (minor < ROUNDING_THRESHOLD) UNDER_5000_UNIT else OVER_5000_UNIT

    private fun roundNearest(value: Long, unit: Long): Long = (value + unit / 2) / unit * unit

    private fun ceilTo(value: Long, unit: Long): Long = (value + unit - 1) / unit * unit
}

/** A bill that comes back every period: the same category and wording, a similar amount, in at least two periods (LLD 22 §8.4). */
data class RecurringItem(val categoryId: String, val label: String, val typical: Money, val periodsSeen: Int)

object RecurringDetector {
    private const val MIN_PERIODS = 2
    private const val TOLERANCE_PERCENT = 10
    private const val FIXED_SHARE_PERCENT = 50
    private val DIGITS = Regex("""[\d\s.,:/-]+""")

    fun detect(periods: List<PeriodSpan>, entries: List<PlanEntry>): List<RecurringItem> =
        entries.groupBy { it.categoryId to label(it) }.mapNotNull { (key, group) ->
            val seen = periods.filter { p -> group.any { it.date in p } }
            if (seen.size < MIN_PERIODS) return@mapNotNull null
            val amounts = group.map { it.amount.minor }.sorted()
            val median = amounts[amounts.size / 2]
            val similar = amounts.count { kotlin.math.abs(it - median) * 100 <= median * TOLERANCE_PERCENT }
            if (median <= 0 || similar * 2 < amounts.size) return@mapNotNull null
            RecurringItem(key.first, key.second, Money(median), seen.size)
        }.sortedWith(compareBy({ it.categoryId }, { it.label }))

    /** A category is fixed when recurring bills make up at least half of what it spends. */
    fun fixedCategories(periods: List<PeriodSpan>, entries: List<PlanEntry>): Set<String> {
        val recurring = detect(periods, entries)
        return recurring.map { it.categoryId }.distinct().filter { id ->
            val total = entries.filter { it.categoryId == id }.sumOf { it.amount.minor }
            val bills = recurring.filter { it.categoryId == id }.sumOf { r ->
                entries.filter { it.categoryId == id && label(it) == r.label }.sumOf { it.amount.minor }
            }
            total > 0 && bills * 100 >= total * FIXED_SHARE_PERCENT
        }.toSet()
    }

    /** A bill's wording with amounts and dates taken out, so "Netflix 649" and "netflix" match. */
    fun label(entry: PlanEntry): String = entry.note.orEmpty().lowercase().replace(DIGITS, " ").trim().ifEmpty { "" }
}
