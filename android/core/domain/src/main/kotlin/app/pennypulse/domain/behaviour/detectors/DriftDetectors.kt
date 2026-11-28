package app.pennypulse.domain.behaviour.detectors

import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.behaviour.Clocks
import app.pennypulse.domain.behaviour.Coverage
import app.pennypulse.domain.behaviour.DetectorContext
import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.NoteKey
import app.pennypulse.domain.behaviour.Noun
import app.pennypulse.domain.behaviour.OccasionFinder
import app.pennypulse.domain.behaviour.PatternDetector
import app.pennypulse.domain.behaviour.RoutineKey
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.SpendNature
import app.pennypulse.domain.period.PeriodSpan
import java.time.Duration

/** Slow movements across budget periods (§5.9): a rising category, a rising price, payday and first-week spending, late nights. */
object DriftDetector : PatternDetector {
    override val asks = setOf(SpendAsk.PATTERNS)

    override fun detect(context: DetectorContext, nextId: () -> String): List<Finding> {
        val first = context.slice.counted.minOfOrNull { it.date } ?: return emptyList()
        val completed = context.slice.periods.filter { it.endsOn < context.today && it.endsOn >= first }
        return listOfNotNull(
            categoryDrift(context, completed, nextId),
            priceDrift(context, nextId),
            payday(context, completed, nextId),
            lateNight(context, nextId),
            periodStart(context, completed, nextId),
        )
    }

    private fun categoryDrift(context: DetectorContext, completed: List<PeriodSpan>, nextId: () -> String): Finding? {
        val rules = context.rules.drift
        val periods = completed.takeLast(rules.categoryPeriods).takeIf { it.size == rules.categoryPeriods } ?: return null
        return context.slice.counted.filter(context.inScope).groupBy { it.categoryId }.firstNotNullOfOrNull { (id, entries) ->
            if (context.profile?.kind(id)?.fixed == true) return@firstNotNullOfOrNull null
            val totals = periods.map { p -> entries.filter { it.date in p }.total() }
            val rising = totals.zipWithNext().all { (a, b) -> a > 0 && (b - a) * 100 >= a * rules.categoryPctPerPeriod }
            if (!rising) return@firstNotNullOfOrNull null
            finding(
                nextId,
                context,
                FindingType.CATEGORY_DRIFT,
                "",
                mapOf(
                    "names" to FindingValue.Names(listOf(context.name(id))),
                    "first" to amount(totals.first()),
                    "last" to amount(totals.last()),
                    "periods" to FindingValue.Counted(periods.size, Noun.PERIOD),
                ),
                entries.filter { e -> periods.any { e.date in it } },
                listOfNotNull(id),
            )
        }
    }

    /** "Your usual ₹160 lunch is now ₹180": the same words, the median price of this period against the one before. */
    private fun priceDrift(context: DetectorContext, nextId: () -> String): Finding? {
        val rules = context.rules.drift
        val current = context.window.budget ?: return null
        val previous = context.slice.periods.lastOrNull { it.endsOn < current.startsOn } ?: return null
        return context.slice.counted.filter(context.inScope)
            .filter { NoteKey.of(it.note).isNotEmpty() && context.profile?.natureOf(it) != SpendNature.COMMITTED }
            .groupBy { it.categoryId to NoteKey.of(it.note) }
            .firstNotNullOfOrNull { (key, entries) ->
                val before = entries.filter { it.date in previous }.map { it.amount.minor }.sorted()
                val now = entries.filter { it.date in current && it.date <= context.today }.map { it.amount.minor }.sorted()
                if (before.size < rules.priceMinEntries || now.size < rules.priceMinEntries) return@firstNotNullOfOrNull null
                val old = OccasionFinder.median(before)
                val new = OccasionFinder.median(now)
                if (old <= 0 || (new - old) * 100 < old * rules.pricePct) return@firstNotNullOfOrNull null
                finding(
                    nextId,
                    context,
                    FindingType.PRICE_DRIFT,
                    "",
                    mapOf(
                        "subject" to FindingValue.Subject(RoutineKey.Words(key.second), context.name(key.first)),
                        "before" to amount(old),
                        "now" to amount(new),
                    ),
                    entries,
                    listOfNotNull(key.first),
                )
            }
    }

    private fun payday(context: DetectorContext, completed: List<PeriodSpan>, nextId: () -> String): Finding? {
        val rules = context.rules.drift
        val spend = context.slice.counted.filter { context.profile?.natureOf(it) != SpendNature.COMMITTED }
        val matching = completed.count { period ->
            val salary = context.slice.incoming.filter { it.date in period }.maxByOrNull { it.amount } ?: return@count false
            val window = salary.date..minOf(salary.date.plusDays(rules.paydayDays - 1L), period.endsOn)
            val inPeriod = spend.filter { it.date in period }
            val near = inPeriod.filter { it.date in window }.total()
            val nearDays = Coverage.days(window.start, window.endInclusive).size
            // near/nearDays >= factor × total/periodDays, in whole paise.
            nearDays > 0 && near * period.lengthInDays * 100 >= inPeriod.total() * nearDays * rules.paydayFactorPct && near > 0
        }
        if (matching < rules.paydayPeriods) return null
        return finding(
            nextId,
            context,
            FindingType.PAYDAY,
            "",
            mapOf("periods" to FindingValue.Counted(matching, Noun.PERIOD), "days" to FindingValue.Count(rules.paydayDays)),
        )
    }

    private fun lateNight(context: DetectorContext, nextId: () -> String): Finding? {
        val rules = context.rules.drift
        val from = Clocks.minutes(rules.lateNightFrom)
        val length = Math.floorMod(Clocks.minutes(rules.lateNightTo) - from, Clocks.DAY)
        val late = context.patterns.routines.firstOrNull { r ->
            val window = r.window
            !r.dormant && context.asks(r) && window != null && Math.floorMod(window.center - from, Clocks.DAY) <= length
        } ?: return null
        return finding(
            nextId,
            context,
            FindingType.LATE_NIGHT,
            "",
            mapOf("subject" to context.subject(late)),
            late.members,
            listOfNotNull(late.categoryId),
            claims = subjectClaims(late.key) + Claim.TIME,
            pattern = late.signature,
        )
    }

    private fun periodStart(context: DetectorContext, completed: List<PeriodSpan>, nextId: () -> String): Finding? {
        val rules = context.rules.drift
        val spend = context.slice.counted.filter { context.profile?.natureOf(it) != SpendNature.COMMITTED }
        val heavy = completed.count { period ->
            val inPeriod = spend.filter { it.date in period }
            val early = inPeriod.filter { it.date < period.startsOn.plusDays(rules.periodStartDays.toLong()) }.total()
            inPeriod.isNotEmpty() && early * 100 >= inPeriod.total() * rules.periodStartSharePct
        }
        if (heavy < rules.periodStartPeriods) return null
        return finding(
            nextId,
            context,
            FindingType.PERIOD_START,
            "",
            mapOf("periods" to FindingValue.Counted(heavy, Noun.PERIOD), "days" to FindingValue.Count(rules.periodStartDays)),
        )
    }
}

/** What limits the answer (§5.9): suspected duplicates, batch logging, too little data. Said once, never acted on. */
object DataQualityDetector : PatternDetector {
    private const val BATCH_MIN_ENTRIES = 4

    override val asks = setOf(SpendAsk.PATTERNS, SpendAsk.WHY)

    override fun detect(context: DetectorContext, nextId: () -> String): List<Finding> {
        val patterns = context.patterns
        val result = mutableListOf<Finding>()
        duplicate(context)?.let { (a, b) ->
            result += finding(
                nextId,
                context,
                FindingType.DUPLICATE,
                "",
                mapOf(
                    "amount" to FindingValue.Amount(a.amount),
                    "day" to FindingValue.Day(a.date),
                    "minutes" to FindingValue.Count(context.rules.drift.duplicateMinutes),
                ),
                listOf(a, b),
                listOfNotNull(a.categoryId),
            )
        }
        val batched = context.entries.count(patterns.time::inBatch)
        if (context.entries.size >= BATCH_MIN_ENTRIES && batched * 100 > context.entries.size * context.rules.drift.batchSharePct) {
            result += finding(nextId, context, FindingType.BATCH_LOGGING)
        }
        if (patterns.discovery.thin(context.rules.coverage)) {
            result += finding(
                nextId,
                context,
                FindingType.THIN_DATA,
                "",
                mapOf("logged" to FindingValue.Counted(patterns.discovery.withEntries, Noun.DAY), "days" to FindingValue.Count(patterns.discovery.days)),
            )
        } else if (SpendAsk.PATTERNS in context.frame.asks && patterns.routines.none(context::asks)) {
            result += finding(nextId, context, FindingType.NO_PATTERNS)
        }
        return result
    }

    /** Same amount and words, saved within [app.pennypulse.domain.behaviour.DriftRules.duplicateMinutes]. Genuine twins are never merged. */
    private fun duplicate(context: DetectorContext): Pair<SpendEntry, SpendEntry>? {
        val limit = Duration.ofMinutes(context.rules.drift.duplicateMinutes.toLong())
        return context.entries.filter { it.createdAt != null }.groupBy { Triple(it.date, it.amount, NoteKey.of(it.note)) }.values
            .firstNotNullOfOrNull { group ->
                group.sortedBy { it.createdAt }.zipWithNext().firstOrNull { (a, b) ->
                    Duration.between(a.createdAt, b.createdAt) <= limit
                }
            }
    }
}
