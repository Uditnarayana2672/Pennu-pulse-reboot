package app.pennypulse.domain.behaviour.detectors

import app.pennypulse.domain.behaviour.DetectorContext
import app.pennypulse.domain.behaviour.EvidenceLevel
import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.LinkRejection
import app.pennypulse.domain.behaviour.NoteKey
import app.pennypulse.domain.behaviour.PatternDetector
import app.pennypulse.domain.behaviour.RepaymentRules
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.noteNames

/** An incoming entry that may be money back for an outgoing one. Read-only: nothing changes until a link is confirmed (part H). */
data class RepaymentCandidate(val outgoing: SpendEntry, val incoming: SpendEntry)

object RepaymentMatcher {
    private val SHARE_WORDS = setOf("share", "split")

    /**
     * Within the window, no bigger than the payment, and one of: a word in common between the notes ("dinner"), a share or split
     * word, or exactly the payment ÷ 2–6.
     */
    fun candidates(outgoing: SpendEntry, incoming: List<SpendEntry>, rules: RepaymentRules): List<RepaymentCandidate> {
        val last = outgoing.date.plusDays(rules.windowDays.toLong())
        return incoming.filter { it.date in outgoing.date..last && it.amount <= outgoing.amount && linked(outgoing, it, rules) }
            .map { RepaymentCandidate(outgoing, it) }
    }

    private fun linked(out: SpendEntry, back: SpendEntry, rules: RepaymentRules): Boolean {
        val words = NoteKey.of(back.note).split(' ').toSet()
        return sharedWords(out.note, back.note).isNotEmpty() ||
            words.any { it in SHARE_WORDS } ||
            (2..rules.splitMaxN).any { back.amount.minor > 0 && back.amount.minor * it == out.paid.minor }
    }
}

/**
 * Offered only when the question is about what a payment or occasion cost (§4.4): the payment the words named, else the biggest one-off.
 * One pair at a time, so each answer has one yes or no; a pair that was refused is never offered again.
 */
object RepaymentDetector : PatternDetector {
    override val asks = setOf(SpendAsk.OCCASION_COST)

    override fun detect(context: DetectorContext, nextId: () -> String): List<Finding> {
        val candidate = targets(context).firstNotNullOfOrNull { offered(it, context) } ?: return emptyList()
        return listOf(
            finding(
                nextId,
                context,
                FindingType.REPAYMENT_CANDIDATE,
                "",
                mapOf(
                    "back" to FindingValue.Amount(candidate.incoming.amount),
                    "came" to FindingValue.Day(candidate.incoming.date),
                    "main" to FindingValue.Amount(candidate.outgoing.paid),
                    "day" to FindingValue.Day(candidate.outgoing.date),
                ),
                listOf(candidate.outgoing, candidate.incoming),
                listOfNotNull(candidate.outgoing.categoryId),
                level = EvidenceLevel.INFERRED,
            ),
        )
    }

    /** The money that may have come back for [payment] and would be asked about: the earliest not refused before. */
    fun offered(payment: SpendEntry, context: DetectorContext): RepaymentCandidate? {
        val rejected = context.slice.choices.dismissals.mapTo(HashSet()) { it.signature }
        return RepaymentMatcher.candidates(payment, context.slice.incoming, context.rules.repayment)
            .filter { LinkRejection.signature(it.incoming.id, it.outgoing.id) !in rejected }
            .minByOrNull { it.incoming.date }
    }

    private fun targets(context: DetectorContext): List<SpendEntry> {
        val word = context.frame.about
        val named = if (word == null) emptyList() else context.entries.filter { it.noteNames(word) }
        if (named.isNotEmpty()) return named.sortedByDescending { it.paid }
        return context.patterns.occasions
            .filter { it.date in context.window && it.entries.any(context.inScope) }
            .sortedByDescending { it.amount }
            .take(1)
            .map { o -> o.entries.maxBy { it.amount } }
    }
}
