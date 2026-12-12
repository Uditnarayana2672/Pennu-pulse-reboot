package app.pennypulse.core.ai.afford

import app.pennypulse.core.ai.response.SentenceGuard
import app.pennypulse.domain.affordability.Method
import app.pennypulse.domain.affordability.Status

/**
 * Wording guard (LLD 24 N32): Penny says what fits the money, never what to buy. "Fits your money safely" is fine; "you should buy it",
 * "go ahead and buy", "definitely buy" are not. The sentence is rewritten once, then dropped (§21.11).
 */
object AffordWordingGuard : SentenceGuard {
    private val PUSH = Regex(
        """(?<![\p{L}])(?:you should (?:buy|get|take|go for|purchase)|go ahead and (?:buy|get|take)|i(?:'d| would) (?:buy|suggest buying|recommend buying)""" +
            """|definitely (?:buy|get|take)|must buy|just buy|buy it now|aapko (?:kharid|le) (?:lena|lo|lijiye) chahiye|kharid hi lo)(?![\p{L}])""",
        RegexOption.IGNORE_CASE,
    )

    override fun check(sentence: String): String? = if (PUSH.containsMatchIn(sentence)) "tells the person to buy; say what fits the money instead" else null
}

/**
 * Verdict guard beyond the lead (LLD 24 N32, AF-C1): a sentence may not name a way to pay other than the engine's choice as the one to
 * pick, and may not call a case that is not affordable "fine" or one that is affordable "not possible". The lead's own yes/no is checked
 * by the pipeline against the brief's polarity.
 */
class AffordVerdictGuard(private val chosen: Method?, private val status: Status) : SentenceGuard {
    override fun check(sentence: String): String? {
        val picks = PICK.containsMatchIn(sentence)
        if (picks) {
            val named = METHODS.filter { (_, rx) -> rx.containsMatchIn(sentence) }.keys
            if (named.isNotEmpty() && chosen != null && named.none { it == family(chosen) }) return "recommends a different way to pay than the engine chose"
        }
        if (status == Status.NOT_AFFORDABLE && SAFE_CLAIM.containsMatchIn(sentence) && !NEGATED.containsMatchIn(sentence)) return "calls it affordable"
        return null
    }

    private enum class Family { FULL, WAIT, EMI, PARTIAL }

    private fun family(m: Method): Family = when (m) {
        Method.FULL_NOW, Method.USE_CUSHION, Method.CUTS -> Family.FULL
        Method.WAIT_FULL -> Family.WAIT
        Method.PARTIAL -> Family.PARTIAL
        else -> Family.EMI
    }

    private companion object {
        val PICK = Regex("""(?<![\p{L}])(?:best|recommend(?:ed)?|go with|choose|pick|better|ideal|sabse achha|behtar)(?![\p{L}])""", RegexOption.IGNORE_CASE)
        val SAFE_CLAIM = Regex("""(?<![\p{L}])(?:fits (?:your money )?safely|you can afford|is affordable|safe to buy)(?![\p{L}])""", RegexOption.IGNORE_CASE)
        val NEGATED = Regex("""(?<![\p{L}])(?:not|no|can't|cannot|won't|doesn't|isn't|nahi|nahin)(?![\p{L}])""", RegexOption.IGNORE_CASE)
        val METHODS = mapOf(
            Family.EMI to Regex("""(?<![\p{L}])(?:emi|instal?ments?|monthly payments?)(?![\p{L}])""", RegexOption.IGNORE_CASE),
            Family.WAIT to Regex("""(?<![\p{L}])(?:wait(?:ing)?|later)(?![\p{L}])""", RegexOption.IGNORE_CASE),
            Family.FULL to Regex("""(?<![\p{L}])(?:in full|one payment|one go|all at once|lump)(?![\p{L}])""", RegexOption.IGNORE_CASE),
            Family.PARTIAL to Regex("""(?<![\p{L}])(?:part now|partial|in parts)(?![\p{L}])""", RegexOption.IGNORE_CASE),
        )
    }
}
