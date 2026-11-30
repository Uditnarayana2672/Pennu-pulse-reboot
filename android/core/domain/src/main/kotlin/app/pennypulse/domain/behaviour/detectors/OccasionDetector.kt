package app.pennypulse.domain.behaviour.detectors

import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.behaviour.Clocks
import app.pennypulse.domain.behaviour.DetectorContext
import app.pennypulse.domain.behaviour.EvidenceLevel
import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingSignatures
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.Noun
import app.pennypulse.domain.behaviour.Occasion
import app.pennypulse.domain.behaviour.OccasionFinder
import app.pennypulse.domain.behaviour.PatternDetector
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.SpendNature
import app.pennypulse.domain.behaviour.dayMatches
import app.pennypulse.domain.behaviour.noteNames
import app.pennypulse.domain.money.Money

/**
 * Spikes and outings (LLD 23 §5.6). A spike is reported with what else happened that day, worded only as far as the evidence goes:
 * the user's own words link them, then usable times give an order, otherwise "the same day". A place or purpose is never assumed.
 */
object OccasionDetector : PatternDetector {
    private const val MAX_OCCASIONS = 2

    override val asks = setOf(SpendAsk.WHY, SpendAsk.OCCASION_COST)

    override fun detect(context: DetectorContext, nextId: () -> String): List<Finding> {
        // Only what the answer counts: the asked dates and weekdays, in scope, not excluded and not waiting in To review. A one-off
        // outside that would be compared with totals that don't hold it.
        val counted = context.entries.mapTo(mutableSetOf()) { it.id }
        val found = context.patterns.occasions
            .filter { occasion -> occasion.entries.any { it.id in counted } }
            .sortedByDescending { it.amount }
        named(found, context)?.let { own -> return own.flatMap { occasion(it, counted, context, nextId) } }
        return found.take(MAX_OCCASIONS).flatMap { occasion(it, counted, context, nextId) } + clusters(context, nextId)
    }

    /**
     * "What did that dinner cost me?" is about one payment: the biggest whose note has the word. The answer tells of its one-off
     * only. When it no longer stands out but money that came back, or may have, speaks for it, no other one-off takes its place.
     * Null: the question names no payment this way, so the biggest one-offs are told as usual.
     */
    private fun named(found: List<Occasion>, context: DetectorContext): List<Occasion>? {
        val word = context.frame.about ?: return null
        val payment = context.entries.filter { it.noteNames(word) }.maxByOrNull { it.paid } ?: return null
        val own = found.filter { occasion -> occasion.entries.any { it.id == payment.id } }.take(1)
        val spokenFor = !payment.recovered.isZero || RepaymentDetector.offered(payment, context) != null
        return own.takeIf { it.isNotEmpty() || spokenFor }
    }

    private fun occasion(occasion: Occasion, counted: Set<String>, context: DetectorContext, nextId: () -> String): List<Finding> {
        val kept = occasion.entries.filter { it.id in counted }
        val spent = Money(kept.sumOf { it.amount.minor })
        val category = context.entries.filter { it.categoryId == occasion.categoryId }.total()
        val rest = category - spent.minor
        val main = kept.maxBy { it.amount }
        // The name the user confirmed for this one-off, else the single entry's own note.
        val label = context.slice.choices.label(FindingSignatures.occasion(occasion.date, occasion.categoryId), LabelKind.OCCASION)
        val note = label ?: main.note?.trim()?.takeIf { it.isNotEmpty() && kept.size == 1 }
        val name = context.name(occasion.categoryId)
        val group = "occasion:${occasion.date}:${occasion.categoryId}"
        val metrics = buildMap {
            put("day", FindingValue.Day(occasion.date))
            put("amount", FindingValue.Amount(spent))
            put("names", FindingValue.Names(listOf(name)))
            put("rest", amount(rest))
            if (category > 0) put("share", wholePercent(spent.minor, category))
            note?.let { put("note", FindingValue.Note(it)) }
        }
        val headline = finding(
            nextId, context, FindingType.OCCASION, if (note != null) "note" else "", metrics, kept, listOfNotNull(occasion.categoryId),
            contribution = spent, overlapGroup = group, nature = SpendNature.OCCASION,
        )
        return listOf(headline) + links(occasion, main, context, group, nextId) + listOfNotNull(similar(occasion, spent, context, nextId))
    }

    /**
     * The one best-evidenced other-category entry of the day that isn't a routine, a bill or part of another spike: the user's own
     * words first, then a usable earlier time, else the biggest. Only one, so unrelated small payments don't pad the answer.
     */
    private fun links(occasion: Occasion, main: SpendEntry, context: DetectorContext, group: String, nextId: () -> String): List<Finding> =
        listOfNotNull(
            context.slice.counted
                .filter { it.date == occasion.date && it.categoryId != occasion.categoryId && context.patterns.natureOf(it) == SpendNature.ORDINARY }
                .maxWithOrNull(
                    compareBy<SpendEntry> { sharedWords(main.note, it.note).isNotEmpty() }
                        .thenBy { precedes(it, main, context) }
                        .thenBy { it.amount },
                )
                ?.let { link(main, it, context, group, nextId) },
        )

    /** Both times usable, [first] at most the sequence window before [second]. */
    private fun precedes(first: SpendEntry, second: SpendEntry, context: DetectorContext): Boolean {
        val a = context.patterns.time.clock(first) ?: return false
        val b = context.patterns.time.clock(second) ?: return false
        return Clocks.offset(Clocks.minutes(b), Clocks.minutes(a)) in 0..context.rules.occasion.sequenceHours * 60
    }

    private fun link(main: SpendEntry, other: SpendEntry, context: DetectorContext, group: String, nextId: () -> String): Finding {
        val ordered = precedes(other, main, context)
        val note = other.note?.trim()?.takeIf { it.isNotEmpty() }
        val named = sharedWords(main.note, other.note).isNotEmpty()
        val metrics = buildMap {
            put("amount", amount(other.amount.minor))
            put("names", FindingValue.Names(listOf(context.name(other.categoryId))))
            put("day", FindingValue.Day(main.date))
            put("main", amount(main.amount.minor))
            note?.let { put("note", FindingValue.Note(it)) }
        }
        val type = when {
            named -> FindingType.NOTE_LINK
            ordered -> FindingType.SEQUENCE
            else -> FindingType.SAME_DAY
        }
        return finding(
            nextId, context, type, if (note != null) "note" else "", metrics, listOf(other),
            listOfNotNull(other.categoryId),
            level = if (named) EvidenceLevel.USER_CONFIRMED else EvidenceLevel.OBSERVED,
            overlapGroup = group,
            claims = if (type == FindingType.SEQUENCE) LEDGER_CLAIMS + Claim.SEQUENCE else LEDGER_CLAIMS,
        )
    }

    /** Earlier occasions of the same kind: the same category with the same words, or the same part of the day (§5.6). */
    private fun similar(occasion: Occasion, spent: Money, context: DetectorContext, nextId: () -> String): Finding? {
        val parts = occasion.entries.mapNotNull { context.patterns.time.daypart(it) }.toSet()
        val earlier = context.patterns.occasions.filter { o ->
            o.date < occasion.date &&
                o.categoryId == occasion.categoryId &&
                (o.keys.intersect(occasion.keys).isNotEmpty() || o.entries.any { context.patterns.time.daypart(it) in parts })
        }
        if (earlier.size < context.rules.occasion.minComparable) return null
        val low = earlier.minOf { it.amount.minor }
        val high = earlier.maxOf { it.amount.minor }
        val above = spent.minor - high
        val metrics = buildMap {
            put("periods", FindingValue.Counted(earlier.size, Noun.DAY))
            put("low", amount(low))
            put("high", amount(high))
            if (above > 0) put("above", amount(above))
        }
        return finding(
            nextId,
            context,
            FindingType.SIMILAR_OCCASIONS,
            if (above > 0) "above" else "",
            metrics,
            earlier.flatMap { it.entries },
            listOfNotNull(occasion.categoryId),
            level = EvidenceLevel.INFERRED,
        )
    }

    private fun clusters(context: DetectorContext, nextId: () -> String): List<Finding> {
        val open = context.slice.counted.filter { context.patterns.natureOf(it) != SpendNature.COMMITTED && context.inScope(it) }
        val asked = OccasionFinder.clusters(open, context.window, context.rules.occasion)
            .filter { cluster -> cluster.entries.all { context.frame.dayMatches(it.date) } }
        return asked.take(1).map { cluster ->
            finding(
                nextId, context, FindingType.CLUSTER, "",
                mapOf(
                    "from" to FindingValue.Day(cluster.from),
                    "to" to FindingValue.Day(cluster.to),
                    "names" to FindingValue.Names(cluster.categoryIds.map(context::name)),
                    "amount" to FindingValue.Amount(cluster.aboveUsual),
                ),
                cluster.entries, cluster.categoryIds.filterNotNull(), contribution = cluster.aboveUsual,
                overlapGroup = "cluster:${cluster.from}", nature = SpendNature.OCCASION,
            )
        }
    }
}
