package app.pennypulse.domain.behaviour

import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate

/** The pace verdict by kind (LLD 23 §5.11), replacing the single Budget-screen rule inside answers. */
enum class PaceVerdict {
    /** Fixed: paid this period, within its limit. */
    PAID,

    /** Fixed: not paid yet, expected this period. */
    DUE,

    /** Fixed: not expected this period (usual date falls after it, or it isn't paid every period). */
    NOT_EXPECTED,

    /** Fixed: paid above its limit, or paid more times than usual and above the limit. */
    OVER_PLAN,

    /** Not fixed: spent more than the limit (or anything against a zero limit, DS-02). */
    OVER_LIMIT,

    /** Gradual or mixed, ahead of pace by more than the slack: on course to cross the limit. */
    OVER_PACE,

    /** Lumpy, ahead of pace: one purchase isn't a trend, so no projection. */
    AHEAD_OF_PACE,
    ON_PACE,
    UNDER_PACE,
}

/** One budgeted category's standing in a budget period. [spentPct] is null for a zero limit (DS-02); [crossing] for over pace only. */
data class CategoryVerdict(
    val categoryId: String,
    val name: String,
    val kind: SpendKind,
    val verdict: PaceVerdict,
    val spent: Money,
    val limit: Money,
    val spentPct: Percent?,
    val elapsedPct: Percent,
    val purchases: Int,
    val crossing: LocalDate?,
    val commitment: CommitmentInfo?,
    val allowance: DailyAllowance?,
) {
    val overrun: Money get() = (spent - limit).coerceAtLeast(Money.ZERO)
    val left: Money get() = limit - spent
    val over: Boolean get() = verdict == PaceVerdict.OVER_LIMIT || verdict == PaceVerdict.OVER_PLAN
    val flagged: Boolean get() = over || verdict == PaceVerdict.OVER_PACE || verdict == PaceVerdict.AHEAD_OF_PACE
}

/** One day's spend in a scope, with the entries behind it (sum of entries per day, P2). */
data class DayTotal(val date: LocalDate, val total: Money, val entries: List<SpendEntry>)

/**
 * The daily allowance check (LLD 23 §5.11) for a gradual or mixed category that is over pace: when the extra happened. Unknown days are
 * skipped, never zero. [net] = [over] − [under] = spent on observed days − their allowance (the reconciliation property).
 */
data class DailyAllowance(
    val weekdayRate: Money,
    /** Set when the user's weekends are steadily higher: the allowance is split in that ratio, so a normal Saturday isn't flagged. */
    val weekendRate: Money?,
    val observedDays: Int,
    val skippedDays: Int,
    val overDays: Int,
    val over: Money,
    val underDays: Int,
    val under: Money,
    val overWeekendDays: Int,
    val longestRun: Pair<LocalDate, LocalDate>?,
    val top: List<DayTotal>,
    val spentObserved: Money,
    val allowanceObserved: Money,
) {
    val net: Money get() = over - under
}

object KindPace {
    private const val TOP_DAYS = 3

    fun verdict(
        facts: CategoryFacts,
        profile: CategoryProfile?,
        entries: List<SpendEntry>,
        period: PeriodSpan,
        asOf: LocalDate,
        statuses: Map<LocalDate, DayStatus>,
        rules: KindRules,
    ): CategoryVerdict? {
        val limit = facts.limit ?: return null
        val inPeriod = entries.filter { it.date in period && it.date <= asOf }
        val spent = Money(inPeriod.sumOf { it.amount.minor })
        val clock = PaceCalculator.clock(period, asOf)
        val elapsed = if (asOf > period.endsOn) Percent(1000) else clock.pace
        val kind = profile?.kind ?: SpendKind.MIXED
        val pct = if (limit.minor > 0) Percent.ratio(spent.minor.coerceAtLeast(0), limit.minor) else null
        val early = asOf <= period.endsOn && clock.elapsed <= rules.earlyDays
        val verdict = verdictFor(kind, profile, spent, limit, pct, elapsed, early, rules)
        val crossing = if (verdict == PaceVerdict.OVER_PACE) crossing(spent, limit, period, asOf) else null
        val paced = kind == SpendKind.GRADUAL || kind == SpendKind.MIXED
        val allowance = if (paced && limit.minor > 0 && (verdict == PaceVerdict.OVER_PACE || verdict == PaceVerdict.OVER_LIMIT)) {
            allowance(limit, profile?.weekendRatioPct, inPeriod, period, asOf, statuses)
        } else {
            null
        }
        return CategoryVerdict(
            facts.id, facts.name, kind, verdict, spent, limit, pct, elapsed, inPeriod.size, crossing, profile?.commitment, allowance,
        )
    }

    private fun verdictFor(
        kind: SpendKind,
        profile: CategoryProfile?,
        spent: Money,
        limit: Money,
        pct: Percent?,
        elapsed: Percent,
        early: Boolean,
        rules: KindRules,
    ): PaceVerdict {
        val slack = Percent(rules.paceSlackTenths)
        val ahead = pct != null && pct - elapsed > slack && (!early || pct.tenths >= rules.earlyMinPct * 10)
        val behind = pct != null && elapsed - pct > slack
        return when {
            kind.fixed && spent > limit -> PaceVerdict.OVER_PLAN
            kind.fixed && spent.minor > 0 -> PaceVerdict.PAID
            kind.fixed -> if (profile?.commitment?.status == CommitmentStatus.NOT_EXPECTED) PaceVerdict.NOT_EXPECTED else PaceVerdict.DUE
            spent > limit -> PaceVerdict.OVER_LIMIT
            ahead && kind == SpendKind.LUMPY -> PaceVerdict.AHEAD_OF_PACE
            ahead -> PaceVerdict.OVER_PACE
            behind -> PaceVerdict.UNDER_PACE
            else -> PaceVerdict.ON_PACE
        }
    }

    /** Straight-line crossing date from the spend per elapsed day (part E's forecaster refines it). Null when it doesn't cross in time. */
    private fun crossing(spent: Money, limit: Money, period: PeriodSpan, asOf: LocalDate): LocalDate? {
        val elapsed = Coverage.days(period.startsOn, asOf).size.toLong()
        if (spent.minor <= 0 || elapsed <= 0) return null
        val leftMinor = limit.minor - spent.minor
        // Days until the running total passes the limit at spent/elapsed a day: ceil(left × elapsed / spent).
        val daysOut = (leftMinor * elapsed + spent.minor - 1) / spent.minor
        val date = asOf.plusDays(daysOut.coerceAtLeast(1))
        return date.takeIf { it <= period.endsOn }
    }

    fun allowance(
        limit: Money,
        weekendRatioPct: Int?,
        entries: List<SpendEntry>,
        period: PeriodSpan,
        asOf: LocalDate,
        statuses: Map<LocalDate, DayStatus>,
    ): DailyAllowance {
        val all = Coverage.days(period.startsOn, period.endsOn)
        val weekendCount = all.count { it.isWeekend() }
        val weekdayCount = all.size - weekendCount
        val weekdayRate: Long
        val weekendRate: Long?
        if (weekendRatioPct != null && weekendCount > 0) {
            weekdayRate = limit.minor * 100 / (weekdayCount * 100L + weekendCount * weekendRatioPct.toLong())
            weekendRate = weekdayRate * weekendRatioPct / 100
        } else {
            weekdayRate = limit.minor / all.size
            weekendRate = null
        }
        fun rate(day: LocalDate) = if (day.isWeekend() && weekendRate != null) weekendRate else weekdayRate
        val byDay = entries.groupBy { it.date }
        val passed = Coverage.days(period.startsOn, minOf(asOf, period.endsOn))
        val observed = passed.filter { statuses[it]?.observed == true || byDay.containsKey(it) }
        val diffs = observed.map { day -> day to (byDay[day].orEmpty().sumOf { it.amount.minor } - rate(day)) }
        val overDays = diffs.filter { it.second > 0 }
        val underDays = diffs.filter { it.second < 0 }
        val top = overDays.sortedWith(compareByDescending<Pair<LocalDate, Long>> { it.second }.thenBy { it.first }).take(TOP_DAYS).map { (day, _) ->
            val dayEntries = byDay.getValue(day)
            DayTotal(day, Money(dayEntries.sumOf { it.amount.minor }), dayEntries)
        }
        return DailyAllowance(
            weekdayRate = Money(weekdayRate),
            weekendRate = weekendRate?.let(::Money),
            observedDays = observed.size,
            skippedDays = passed.size - observed.size,
            overDays = overDays.size,
            over = Money(overDays.sumOf { it.second }),
            underDays = underDays.size,
            under = Money(-underDays.sumOf { it.second }),
            overWeekendDays = overDays.count { it.first.isWeekend() },
            longestRun = longestRun(overDays.map { it.first }),
            top = top,
            spentObserved = Money(observed.sumOf { day -> byDay[day].orEmpty().sumOf { it.amount.minor } }),
            allowanceObserved = Money(observed.sumOf(::rate)),
        )
    }

    /** The longest stretch of consecutive over days, when it is at least two days long. */
    private fun longestRun(days: List<LocalDate>): Pair<LocalDate, LocalDate>? {
        var best: Pair<LocalDate, LocalDate>? = null
        var start: LocalDate? = null
        var prev: LocalDate? = null
        for (day in days.sorted()) {
            if (prev == null || day != prev.plusDays(1)) start = day
            val run = checkNotNull(start) to day
            if (run.first != run.second && (best == null || length(run) > length(best))) best = run
            prev = day
        }
        return best
    }

    private fun length(run: Pair<LocalDate, LocalDate>) = java.time.temporal.ChronoUnit.DAYS.between(run.first, run.second)
}
