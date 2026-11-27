package app.pennypulse.domain.behaviour.detectors

import app.pennypulse.domain.behaviour.DetectorContext
import app.pennypulse.domain.behaviour.EvidenceLevel
import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.NoteKey
import app.pennypulse.domain.behaviour.PatternDetector
import app.pennypulse.domain.behaviour.RepaymentRules
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry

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
            (2..rules.splitMaxN).any { back.amount.minor > 0 && back.amount.minor * it == out.amount.minor }
    }
}

/** Offered only when the question is about what a payment or occasion cost (§4.4). */
object RepaymentDetector : PatternDetector {
    private const val MAX_CANDIDATES = 2

    override val asks = setOf(SpendAsk.OCCASION_COST)

    override fun detect(context: DetectorContext, nextId: () -> String): List<Finding> =
        context.patterns.occasions
            .filter { it.date in context.window && it.entries.any(context.inScope) }
            .sortedByDescending { it.amount }
            .take(1)
            .flatMap { o -> RepaymentMatcher.candidates(o.entries.maxBy { it.amount }, context.slice.incoming, context.rules.repayment) }
            .take(MAX_CANDIDATES)
            .map { c ->
                finding(
                    nextId,
                    context,
                    FindingType.REPAYMENT_CANDIDATE,
                    "",
                    mapOf(
                        "back" to FindingValue.Amount(c.incoming.amount),
                        "came" to FindingValue.Day(c.incoming.date),
                        "main" to FindingValue.Amount(c.outgoing.amount),
                        "day" to FindingValue.Day(c.outgoing.date),
                    ),
                    listOf(c.outgoing, c.incoming),
                    listOfNotNull(c.outgoing.categoryId),
                    level = EvidenceLevel.INFERRED,
                )
            }
}
