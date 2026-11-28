package app.pennypulse.domain.behaviour.detectors

import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.behaviour.DetectorContext
import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.HabitForecast
import app.pennypulse.domain.behaviour.Noun
import app.pennypulse.domain.behaviour.PatternDetector
import app.pennypulse.domain.behaviour.Routine
import app.pennypulse.domain.behaviour.RoutineKey
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.SpendNature
import app.pennypulse.domain.money.Money

/** Habits (§5.3), a habit that stopped (good news), and short bursts that are not a habit. */
object RoutineDetector : PatternDetector {
    private const val MAX_ROUTINES = 3
    private const val TIME_SAID_BELOW_PCT = 80

    override val asks = setOf(SpendAsk.PATTERNS)

    override fun detect(context: DetectorContext, nextId: () -> String): List<Finding> {
        val (dormant, active) = context.patterns.routines.filter(context::asks).partition { it.dormant }
        return active.take(MAX_ROUTINES).map { routine(it, context, nextId) } +
            dormant.take(1).map { dormant(it, context, nextId) } +
            context.patterns.bursts.filter { b -> b.entries.any(context.inScope) }.take(1).map { burst ->
                finding(
                    nextId,
                    context,
                    FindingType.BURST,
                    "",
                    mapOf(
                        "subject" to FindingValue.Subject(burst.key, context.name(burst.categoryId)),
                        "payments" to FindingValue.Counted(burst.entries.size, Noun.PAYMENT),
                        "days" to FindingValue.Counted(burst.entries.days(), Noun.DAY),
                        "amount" to amount(burst.entries.total()),
                    ),
                    burst.entries,
                    listOfNotNull(burst.categoryId),
                    claims = subjectClaims(burst.key),
                )
            }
    }

    private fun routine(r: Routine, context: DetectorContext, nextId: () -> String): Finding {
        val window = r.window
        val partial = window != null && r.timedCount * 100 < r.members.size * TIME_SAID_BELOW_PCT
        val variant = listOfNotNull("every".takeIf { r.everyDay }, "timed".takeIf { window != null && !partial }, "partial".takeIf { partial })
            .joinToString("_")
        val metrics = buildMap {
            put("subject", context.subject(r))
            put("typical", FindingValue.Amount(r.typical))
            put("matched", FindingValue.Count(r.matchedDays))
            put("observed", FindingValue.Count(r.observedDays))
            put("daykind", FindingValue.Comparable(r.dayType))
            put("sofar", amount(r.members.total()))
            if (window != null) {
                put("earliest", FindingValue.Time(window.earliest))
                put("latest", FindingValue.Time(window.latest))
                put("timed", FindingValue.Count(r.timedCount))
                put("payments", FindingValue.Counted(r.members.size, Noun.PAYMENT))
            }
        }
        var claims = subjectClaims(r.key)
        if (window != null) claims = claims + Claim.TIME
        if (r.everyDay) claims = claims + Claim.ALWAYS
        return finding(
            nextId, context, FindingType.ROUTINE, variant, metrics, r.members, listOfNotNull(r.categoryId),
            contribution = Money(r.members.total()), overlapGroup = overlap(r), nature = SpendNature.ROUTINE, claims = claims,
            pattern = r.signature,
        )
    }

    private fun dormant(r: Routine, context: DetectorContext, nextId: () -> String) = finding(
        nextId,
        context,
        FindingType.ROUTINE_DORMANT,
        "",
        mapOf(
            "subject" to context.subject(r),
            "days" to FindingValue.Counted(r.matchedDays, Noun.DAY),
            "last" to FindingValue.Day(r.members.maxOf { it.date }),
        ),
        r.members,
        listOfNotNull(r.categoryId),
        claims = subjectClaims(r.key),
        pattern = r.signature,
    )

    internal fun overlap(r: Routine) = "routine:${r.categoryId}:${r.key}:${r.amounts.first}"
}

/** A smaller purchase that repeatedly comes with an anchor one (§5.4). It is not "optional"; flexibility is asked separately. */
object AddOnDetector : PatternDetector {
    override val asks = setOf(SpendAsk.PATTERNS, SpendAsk.WHY)

    override fun detect(context: DetectorContext, nextId: () -> String): List<Finding> {
        val routines = context.patterns.routines.filter { !it.dormant && context.asks(it) }
        val used = mutableSetOf<Routine>()
        return routines.sortedByDescending { it.typical }.mapNotNull { anchor ->
            val small = routines.firstOrNull { it !in used && isSmallPartner(anchor, it, context) } ?: return@mapNotNull null
            addOn(anchor, small, context, nextId)?.also { used += small }
        }.take(1)
    }

    private fun isSmallPartner(anchor: Routine, small: Routine, context: DetectorContext) = small !== anchor &&
        small.categoryId == anchor.categoryId &&
        small.typical.minor * 100 <= anchor.typical.minor * context.rules.addOn.maxShareOfAnchorPct

    private fun addOn(anchor: Routine, small: Routine, context: DetectorContext, nextId: () -> String): Finding? {
        val bigs = context.entries.filter(anchor::matches)
        val smalls = context.entries.filter(small::matches)
        val pairs = smalls.mapNotNull { s -> bigs.firstOrNull { pairs(it, s, context) }?.let { it to s } }.distinctBy { it.second.date }
        if (pairs.size < context.rules.addOn.minDays) return null
        val after = pairs.all { (big, little) ->
            val first = context.patterns.time.clock(big)
            val second = context.patterns.time.clock(little)
            first != null && second != null && second > first
        }
        val anchorDays = bigs.days()
        val all = bigs + smalls
        return finding(
            nextId, context, FindingType.ADD_ON, if (after) "after" else "",
            mapOf(
                "subject" to context.subject(anchor),
                "payments" to FindingValue.Counted(all.size, Noun.PAYMENT),
                "days" to FindingValue.Counted(all.days(), Noun.DAY),
                "total" to amount(all.total()),
                "small" to FindingValue.Amount(small.typical),
                "anchor" to FindingValue.Amount(anchor.typical),
                "paired" to FindingValue.Count(pairs.size),
                "anchor_days" to FindingValue.Counted(anchorDays, Noun.DAY),
            ),
            all, listOfNotNull(anchor.categoryId), overlapGroup = RoutineDetector.overlap(small), nature = SpendNature.ROUTINE,
            claims = if (after) subjectClaims(anchor.key) + Claim.SEQUENCE else subjectClaims(anchor.key),
            pattern = small.signature,
        )
    }

    /** Same day, same or adjacent part of the day, and after it when both have usable times. Without either, the same words. */
    private fun pairs(big: SpendEntry, small: SpendEntry, context: DetectorContext): Boolean {
        if (big.date != small.date || big.id == small.id) return false
        val time = context.patterns.time
        val bigPart = time.daypart(big)
        val smallPart = time.daypart(small)
        val partsMatch = if (bigPart != null && smallPart != null) {
            Math.abs(bigPart.ordinal - smallPart.ordinal) <= 1
        } else {
            sameWords(big, small, context)
        }
        val bigClock = time.clock(big)
        val smallClock = time.clock(small)
        return partsMatch && (bigClock == null || smallClock == null || smallClock >= bigClock)
    }

    private fun sameWords(big: SpendEntry, small: SpendEntry, context: DetectorContext): Boolean {
        val a = context.patterns.routines.firstOrNull { it.matches(big) }?.key
        val b = context.patterns.routines.firstOrNull { it.matches(small) }?.key
        return a is RoutineKey.Words && a == b
    }
}

/** Small routines that add up (§5.5): one by one and together, with what is still ahead when the period can be projected. */
object SmallLeakDetector : PatternDetector {
    private const val MAX_LEAKS = 2

    override val asks = setOf(SpendAsk.PATTERNS)

    private data class Leak(val routine: Routine, val entries: List<SpendEntry>, val ahead: HabitForecast?) {
        val soFar: Long get() = ahead?.soFar?.minor ?: entries.total()
    }

    override fun detect(context: DetectorContext, nextId: () -> String): List<Finding> {
        val budget = context.window.budget ?: return emptyList()
        val leaks = context.patterns.routines.filter { !it.dormant && context.asks(it) && isSmall(it, context) }
            .map { r ->
                val entries = context.slice.counted.filter { it.date in budget && it.date <= context.today && r.matches(it) }
                Leak(r, entries, context.forecast?.habits?.firstOrNull { it.routine === r })
            }
            .filter { it.soFar > 0 }
            .sortedByDescending { it.soFar }
        val single = leaks.take(MAX_LEAKS).map { single(it, context, nextId) }
        return if (leaks.size < 2) single else single + together(leaks, context, nextId)
    }

    private fun single(leak: Leak, context: DetectorContext, nextId: () -> String): Finding {
        val r = leak.routine
        val metrics = mapOf(
            "subject" to context.subject(r),
            "sofar" to amount(leak.soFar),
            "typical" to FindingValue.Amount(r.typical),
            "matched" to FindingValue.Count(r.matchedDays),
            "observed" to FindingValue.Count(r.observedDays),
            "daykind" to FindingValue.Comparable(r.dayType),
        )
        return finding(
            nextId, context, FindingType.SMALL_LEAK, if (leak.ahead != null) "forecast" else "",
            metrics + ahead(listOfNotNull(leak.ahead), context),
            leak.entries, listOfNotNull(r.categoryId), contribution = Money(leak.soFar), overlapGroup = RoutineDetector.overlap(r),
            nature = SpendNature.ROUTINE, claims = subjectClaims(r.key), pattern = r.signature,
        )
    }

    /** The share is always of a named budget: only when every leak is in one category that has a limit. */
    private fun together(leaks: List<Leak>, context: DetectorContext, nextId: () -> String): Finding {
        val categories = leaks.mapNotNull { it.routine.categoryId }.distinct()
        val forecast = leaks.mapNotNull { it.ahead }.takeIf { it.size == leaks.size }.orEmpty()
        val facts = categories.singleOrNull()?.let { context.slice.categories[it] }
        val limit = facts?.limit?.minor?.takeIf { it > 0 }
        val metrics = mutableMapOf<String, FindingValue>(
            "count" to FindingValue.Count(leaks.size),
            "sofar" to amount(leaks.sumOf { it.soFar }),
        )
        metrics += ahead(forecast, context)
        val variant = when {
            forecast.isEmpty() -> ""
            limit == null -> "forecast"
            else -> {
                metrics["share"] = wholePercent(forecast.sumOf { it.monthEnd.minor }, limit)
                metrics["names"] = FindingValue.Names(listOf(facts.name))
                "budget"
            }
        }
        return finding(nextId, context, FindingType.SMALL_LEAKS_TOGETHER, variant, metrics, leaks.flatMap { it.entries }, categories)
    }

    private fun ahead(habits: List<HabitForecast>, context: DetectorContext): Map<String, FindingValue> {
        val period = context.forecast?.period
        if (habits.isEmpty() || period == null) return emptyMap()
        return mapOf(
            "remaining" to amount(habits.sumOf { it.remaining.minor }),
            "monthend" to amount(habits.sumOf { it.monthEnd.minor }),
            "end" to FindingValue.Day(period.endsOn),
        )
    }

    private fun isSmall(r: Routine, context: DetectorContext): Boolean {
        val rules = context.rules.smallLeak
        val limit = r.categoryId?.let { context.slice.categories[it]?.limit?.minor }?.takeIf { it > 0 }
        val threshold = limit?.let { minOf(rules.maxMinor, it * rules.maxBudgetSharePct / 100) } ?: rules.maxMinor
        return r.typical.minor <= threshold
    }
}
