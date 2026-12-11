package app.pennypulse.core.ai.response

import app.pennypulse.core.ai.privacy.ClaimGuard
import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.privacy.NumberGuard
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Claim

/** The sentence-level guards of LLD 24 §21.11. Each wraps an existing whole-answer guard so the rules stay in one place. */

/** Digits that the model was not given (LLD 21 §11.2). Run on the text BEFORE references are filled. */
class NumberSentenceGuard(private val grounded: GroundedNumbers) : SentenceGuard {
    override fun check(sentence: String): String? =
        NumberGuard.check(sentence, grounded).takeIf { !it.passed }?.let { "invented number ${it.invented.joinToString()}" }
}

/** LLD 23 §5.10: a place, purpose, item, order, time, "always", cause or judgment the findings do not allow. */
class ClaimSentenceGuard(
    private val language: Language,
    private val granted: Set<Claim>,
    private val userWords: List<String>,
    private val extra: Map<String, Map<String, Set<String>>> = emptyMap(),
) : SentenceGuard {
    override fun check(sentence: String): String? =
        ClaimGuard.violations(sentence, language, granted, userWords, extra).takeIf { it.isNotEmpty() }?.let { "unsupported claim ${it.joinToString()}" }
}

/** A sentence that names a product and tells the person to buy or invest (LLD 21 §11.2). Dropped, never rewritten. */
object AdviceSentenceGuard : SentenceGuard {
    override val repairable: Boolean = false

    private val PRODUCT = Regex(
        """\b(fund|funds|stock|stocks|share|shares|sip|etf|bond|bonds|crypto|bitcoin|gold|nifty|sensex|ppf|nps|fd|fds|fixed deposit|""" +
            """fixed deposits|real estate|property|insurance|policy|policies|mutual fund|mutual funds)\b|फंड|शेयर|स्टॉक|सोना|सोने|बीमा|पॉलिसी|एफडी|क्रिप्टो""",
        RegexOption.IGNORE_CASE,
    )
    private val RECOMMEND = Regex(
        """\b(buy|buying|invest in|investing in|invest more|put money|park|consider|considering|recommend|recommended|suggest|should|""" +
            """better to|good time to|go for|switch to|opt for|worth buying|worth investing|kharid|kharido|kharidna|lelo|le lo|""" +
            """lena chahiye|invest karo|invest karein|karna chahiye)\b|खरीद|निवेश करें|निवेश करो|लेना चाहिए|करना चाहिए""",
        RegexOption.IGNORE_CASE,
    )

    override fun check(sentence: String): String? =
        if (PRODUCT.containsMatchIn(sentence) && RECOMMEND.containsMatchIn(sentence)) "advice on a product" else null
}

/** The lead sentence must not say the opposite of the engine's verdict (§21.11). Polarity comes from the brief's headline. */
object VerdictGuard {
    private val YES =
        Regex("""(?<![\p{L}])(yes|you can|can afford|safe|haan|ho sakta|kar sakte|हाँ|हां|कर सकते|सुरक्षित)(?![\p{L}])""", RegexOption.IGNORE_CASE)
    private val NO = Regex(
        """(?<![\p{L}])(not|no|can't|cannot|can’t|won't|nahi|nahin|mat|नहीं|नही)(?![\p{L}])""",
        RegexOption.IGNORE_CASE,
    )

    /** True when the lead is consistent with [polarity]. A NEUTRAL headline accepts anything. */
    fun accepts(
        lead: String,
        polarity: Polarity,
    ): Boolean {
        val yes = YES.containsMatchIn(lead)
        val no = NO.containsMatchIn(lead)
        return when (polarity) {
            Polarity.NEUTRAL -> true
            Polarity.POSITIVE -> !(no && !yes)
            Polarity.NEGATIVE -> !(yes && !no)
        }
    }
}
