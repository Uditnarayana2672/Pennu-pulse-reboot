package app.pennypulse.domain.behaviour

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How a category's spending arrives (LLD 23 §5.11). Decided by code from the data, never by the model. */
enum class SpendKind {
    /** EMI, rent, bills: paid or due, never paced. */
    FIXED,

    /** No history yet, one payment of most of the limit: "looks like a once-a-month payment". Treated as fixed. */
    FIXED_TENTATIVE,

    /** Many purchase days a period (food, transport): paced day by day. */
    GRADUAL,

    /** A few big purchases (clothing, gifts): ahead of pace is not a trend. */
    LUMPY,

    /** In between: treated as gradual, forecast shown as a range (part E). */
    MIXED,
    ;

    val fixed: Boolean get() = this == FIXED || this == FIXED_TENTATIVE
}

/** Why a category got its kind, so an answer can say "one payment, same as the last 2 months". */
enum class KindSource { COMMITMENT, HISTORY, TENTATIVE, TEMPLATE_DEFAULT }

/** Every outgoing entry has exactly one nature per analysis (SB6). Routines and occasions are found by the part D detectors. */
enum class SpendNature { COMMITTED, ROUTINE, OCCASION, ORDINARY }

enum class CommitmentStatus { PAID, DUE, NOT_EXPECTED }

/** A fixed category in the profile's period (LLD 23 §4.3). [dueOn] is the expected date when history shows one. */
data class CommitmentInfo(
    val status: CommitmentStatus,
    val paid: Money,
    val payments: Int,
    val expected: Money?,
    val dueOn: LocalDate?,
    /** More payments this period than in any recent period (the "paid twice" case of over plan). */
    val extraPayment: Boolean,
)

data class CategoryProfile(
    val categoryId: String,
    val kind: SpendKind,
    val source: KindSource,
    /** Average distinct purchase days per period (history, or this period scaled to its length); null without history. */
    val purchaseDaysPerPeriod: Int?,
    /** Weekend days spend this many percent of weekdays, when steady over [KindRules.weekendPeriods] periods; else null. */
    val weekendRatioPct: Int?,
    val commitment: CommitmentInfo?,
)

/** The behaviour profile (LLD 23 §5.1): rebuilt after any write and at period rollover; findings are never cached. */
data class BehaviourProfile(val period: PeriodSpan, val asOf: LocalDate, val categories: Map<String, CategoryProfile>) {
    fun kind(categoryId: String?): SpendKind? = categoryId?.let { categories[it]?.kind }

    /** Committed first, else ordinary until the detectors (part D) mark routines and occasions. */
    fun natureOf(entry: SpendEntry): SpendNature = if (kind(entry.categoryId)?.fixed == true) SpendNature.COMMITTED else SpendNature.ORDINARY
}

object ProfileBuilder {
    private const val HISTORY_PERIODS = 3
    private const val MIN_FIXED_PERIODS = 2

    /** The profile for the budget period holding [asOf]. Null when no period holds it. */
    fun build(slice: LedgerSlice, asOf: LocalDate, rules: BehaviourRules, period: PeriodSpan? = slice.periodOf(asOf)): BehaviourProfile? {
        period ?: return null
        val firstEntry = slice.counted.minOfOrNull { it.date }
        val history = slice.periods
            .filter { it.endsOn < period.startsOn && firstEntry != null && it.endsOn >= firstEntry }
            .takeLast(HISTORY_PERIODS)
        val byCategory = slice.counted.groupBy { it.categoryId }
        val ids = (slice.categories.keys + byCategory.keys.filterNotNull()).toSortedSet()
        val profiles = ids.associateWith { id ->
            profile(id, slice.categories[id], byCategory[id].orEmpty(), history, period, asOf, rules)
        }
        return BehaviourProfile(period, asOf, profiles)
    }

    private fun profile(
        id: String,
        facts: CategoryFacts?,
        entries: List<SpendEntry>,
        history: List<PeriodSpan>,
        period: PeriodSpan,
        asOf: LocalDate,
        rules: BehaviourRules,
    ): CategoryProfile {
        val k = rules.kinds
        val perPeriod = history.map { span -> entries.filter { it.date in span } }
        val current = entries.filter { it.date in period && it.date <= asOf }
        val days = purchaseDays(perPeriod, current, period, asOf, rules)
        val weekend = weekendRatio(history, perPeriod, k)
        val committed = facts != null &&
            Commitments.isFixed(facts.templateKey, facts.flexibility ?: 0, hasRecurring = false, rules, alreadyCommitted = facts.fixedOnBoard)
        val (kind, source) = when {
            committed -> SpendKind.FIXED to KindSource.COMMITMENT
            steadyFixed(perPeriod, k) -> SpendKind.FIXED to KindSource.HISTORY
            perPeriod.all { it.isEmpty() } && tentative(current, entries, facts, k) -> SpendKind.FIXED_TENTATIVE to KindSource.TENTATIVE
            days == null -> templateKind(facts?.templateKey, k) to KindSource.TEMPLATE_DEFAULT
            days >= k.gradualMinDays -> SpendKind.GRADUAL to KindSource.HISTORY
            days <= k.lumpyMaxDays || topTwoHeavy(perPeriod.flatten() + current, k) -> SpendKind.LUMPY to KindSource.HISTORY
            else -> SpendKind.MIXED to KindSource.HISTORY
        }
        val commitment = if (kind.fixed) commitment(perPeriod, history, current, period) else null
        return CategoryProfile(id, kind, source, days, weekend, commitment)
    }

    /** Average distinct purchase days per history period; with no history, this period's days scaled to its length once 10 days passed. */
    private fun purchaseDays(perPeriod: List<List<SpendEntry>>, current: List<SpendEntry>, period: PeriodSpan, asOf: LocalDate, rules: BehaviourRules): Int? {
        if (perPeriod.isNotEmpty() && perPeriod.any { it.isNotEmpty() }) {
            return perPeriod.sumOf { p -> p.map { it.date }.distinct().size } / perPeriod.size
        }
        val elapsed = (ChronoUnit.DAYS.between(period.startsOn, minOf(asOf, period.endsOn)) + 1).toInt()
        if (elapsed < rules.coverage.minObservedDays || current.isEmpty()) return null
        return current.map { it.date }.distinct().size * period.lengthInDays / elapsed
    }

    /** §5.11 rule 2: 1–2 payments in each of the last 2–3 periods, with period totals within the band of their median. */
    private fun steadyFixed(perPeriod: List<List<SpendEntry>>, k: KindRules): Boolean {
        if (perPeriod.size < MIN_FIXED_PERIODS || perPeriod.any { it.size !in 1..k.fixedMaxPayments }) return false
        val totals = perPeriod.map { p -> p.sumOf { it.amount.minor } }.sorted()
        val median = totals[totals.size / 2]
        return totals.all { Math.abs(it - median) * 100 <= median * k.fixedAmountBandPct }
    }

    /** §5.11 rule 2a: no history, one payment this period of at least 70% of the limit, nothing else in the category. */
    private fun tentative(current: List<SpendEntry>, all: List<SpendEntry>, facts: CategoryFacts?, k: KindRules): Boolean {
        val limit = facts?.limit?.minor ?: return false
        if (limit <= 0 || current.size != 1 || all.size != 1) return false
        return current.single().amount.minor * 100 >= limit * k.tentativeFixedPct
    }

    private fun topTwoHeavy(entries: List<SpendEntry>, k: KindRules): Boolean {
        val total = entries.sumOf { it.amount.minor }
        if (total <= 0 || entries.size < 2) return false
        val top = entries.map { it.amount.minor }.sortedDescending().take(2).sum()
        return top * 100 >= total * k.lumpyTopTwoPct
    }

    private fun templateKind(templateKey: String?, k: KindRules): SpendKind = when (templateKey) {
        in k.gradualTemplates -> SpendKind.GRADUAL
        in k.lumpyTemplates -> SpendKind.LUMPY
        else -> SpendKind.MIXED
    }

    /** Weekend spend per weekend day against weekday spend per weekday, per history period; the median when steady in enough periods. */
    private fun weekendRatio(history: List<PeriodSpan>, perPeriod: List<List<SpendEntry>>, k: KindRules): Int? {
        val ratios = history.zip(perPeriod).mapNotNull { (span, entries) ->
            val days = Coverage.days(span.startsOn, span.endsOn)
            val weekendDays = days.count { it.isWeekend() }
            val weekdays = days.size - weekendDays
            if (weekendDays == 0 || weekdays == 0) return@mapNotNull null
            val weekendSpend = entries.filter { it.date.isWeekend() }.sumOf { it.amount.minor }
            val weekdaySpend = entries.filter { !it.date.isWeekend() }.sumOf { it.amount.minor }
            if (weekdaySpend <= 0) return@mapNotNull null
            (weekendSpend * weekdays * 100 / (weekdaySpend * weekendDays)).toInt()
        }
        val steady = ratios.filter { it >= k.weekendRatioPct }
        return if (steady.size >= k.weekendPeriods) steady.sorted()[steady.size / 2] else null
    }

    private fun commitment(perPeriod: List<List<SpendEntry>>, history: List<PeriodSpan>, current: List<SpendEntry>, period: PeriodSpan): CommitmentInfo {
        val paid = Money(current.sumOf { it.amount.minor })
        val paidPeriods = perPeriod.filter { it.isNotEmpty() }
        val expected = paidPeriods.map { p -> p.sumOf { it.amount.minor } }.sorted().takeIf { it.isNotEmpty() }?.let { Money(it[it.size / 2]) }
        val offsets = history.zip(perPeriod).mapNotNull { (span, entries) ->
            entries.minOfOrNull { it.date }?.let { ChronoUnit.DAYS.between(span.startsOn, it) }
        }.sorted()
        val dueOn = offsets.takeIf { it.isNotEmpty() }?.let { period.startsOn.plusDays(it[it.size / 2]) }
        val maxBefore = perPeriod.maxOfOrNull { it.size } ?: 0
        val status = when {
            paid.minor > 0 -> CommitmentStatus.PAID
            // Paid in fewer than half of the recent periods, or the usual date falls after this period ends ("rent due 1 Dec").
            history.isNotEmpty() && paidPeriods.size * 2 < history.size -> CommitmentStatus.NOT_EXPECTED
            dueOn != null && dueOn > period.endsOn -> CommitmentStatus.NOT_EXPECTED
            else -> CommitmentStatus.DUE
        }
        return CommitmentInfo(status, paid, current.size, expected, dueOn?.takeIf { it in period }, maxBefore > 0 && current.size > maxBefore)
    }
}

internal fun LocalDate.isWeekend(): Boolean = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY
