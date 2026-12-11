package app.pennypulse.core.ai.harness

import app.pennypulse.domain.affordability.PaymentStrength

/*
 * Routing and preflight for affordability questions (LLD 24 §3, N0, N4, N1; P19 part D). Pure and deterministic: the harness hands in what
 * it knows (the Home safe-to-spend figure, whether this build can run the new playbook) and gets back where the question goes.
 */

/** What the router knows about the phone: today's safe-to-spend in minor units (null when there is no budget) and whether `afford_purchase` runs. */
data class AffordRoute(val safeToday: Long?, val available: Boolean)

object AffordRouting {
    const val PLAYBOOK = "afford_purchase"
    const val T0_PLAYBOOK = "can_i_spend"

    /**
     * T0 micro goes to the v1 `can_i_spend` template through `safe_to_spend`: the amount fits today's figure, and the message has no
     * deadline and no payment hint (N4). Everything else is T1 or T2 and goes to `afford_purchase`; the engine tells those two
     * apart. A phone that cannot run the new playbook (an old config) keeps `can_i_spend` for everything, as before.
     */
    fun target(
        route: AffordRoute?,
        amountMinor: Long?,
        hasDeadline: Boolean,
        strength: PaymentStrength,
    ): String {
        if (route == null || !route.available) return T0_PLAYBOOK
        val micro = amountMinor != null && route.safeToday != null && amountMinor <= route.safeToday && !hasDeadline && strength == PaymentStrength.NONE
        return if (micro) T0_PLAYBOOK else PLAYBOOK
    }
}

/** How firmly the message talks about EMI (AF22), read from the words in English, Hinglish and Hindi. The broader reading wins when unclear. */
object PaymentHints {
    private const val START = """(?<![\p{L}\p{M}])"""
    private const val END = """(?![\p{L}\p{M}])"""

    private fun rx(pattern: String) = Regex("$START(?:$pattern)$END", RegexOption.IGNORE_CASE)

    private val EXCLUDED = rx(
        """no[ -]emi|without emi|not on emi|no instal?lments?|(?:i'?ll|i will) pay (?:in )?(?:cash|full)|pay (?:in )?cash|full payment""" +
            """|emi nahi+n?|bina emi|emi nahi chahiye|cash (?:me|mein)|ईएमआई नहीं|ईएमआई नही|बिना ईएमआई|कैश (?:में|मे)""",
    )
    private val ONLY = rx(
        """only (?:on )?emi|emi only|only on instal?lments?|(?:take|buy|get|taking|buying) (?:it |this |that )?on emi|on emi only""" +
            """|(?:don'?t|do not|dont) want to pay (?:at once|in one go|all at once|in full|full)|can'?t pay (?:at once|in one go|in full)""" +
            """|(?:sirf|sirph|keval) emi|emi (?:pe|par|mein|me) hi|emi (?:pe|par|mein|me) (?:lunga|lungi|loonga|loongi|lena)""" +
            """|एक साथ नहीं|सिर्फ़? ईएमआई|केवल ईएमआई|ईएमआई (?:पर|में|मे) ही|ईएमआई (?:पर|में|मे) (?:लूँगा|लूंगा|लूँगी|लूंगी|लेना)""",
    )
    private val CONSIDERING = rx("""emi|emis|instal?lments?|no[ -]cost|zero[ -]cost|ईएमआई|किस्त|किश्त|क़िस्त""")

    fun strength(text: String): PaymentStrength = when {
        EXCLUDED.containsMatchIn(text) -> PaymentStrength.EMI_EXCLUDED
        ONLY.containsMatchIn(text) -> PaymentStrength.EMI_ONLY
        CONSIDERING.containsMatchIn(text) -> PaymentStrength.EMI_CONSIDERING
        else -> PaymentStrength.NONE
    }

    /** The slot value the playbook reads: considering, only or excluded; null when the message says nothing about EMI. */
    fun slot(text: String): String? = when (strength(text)) {
        PaymentStrength.EMI_CONSIDERING -> "considering"
        PaymentStrength.EMI_ONLY -> "only"
        PaymentStrength.EMI_EXCLUDED -> "excluded"
        PaymentStrength.NONE -> null
    }
}

/** N0: the checks before anything leaves the phone. A locked app is the harness's existing stop; these two are the affordability ones. */
object AffordPreflight {
    sealed interface Verdict {
        data object Proceed : Verdict

        /** Calm template and no buy-or-wait verdict. */
        data object Distress : Verdict

        /** The "which fund" is refused; with an amount, a contribution check is offered. */
        data class Security(val hasAmount: Boolean) : Verdict
    }

    private const val START = """(?<![\p{L}\p{M}])"""
    private const val END = """(?![\p{L}\p{M}])"""

    private val DISTRESS = Regex(
        """$START(?:(?:can'?t|cannot|unable to|can not) (?:pay|afford|manage) (?:my |the |this month'?s? )?(?:rent|food|bills?|groceries)""" +
            """|i'?m done|i am done|(?:kiraya|rent) (?:nahi|nahin) (?:de|dena)|kiraya nahi de (?:pa|sak)""" +
            """|किराया नहीं दे|मैं थक गया|मैं थक गई)$END""",
        RegexOption.IGNORE_CASE,
    )
    private const val PRODUCT = """nifty|sensex|etfs?|mutual funds?|index funds?|stocks?|shares?|crypto|bitcoin|gold ?bees|sgb|elss|nps|bonds?"""
    private val SECURITY = Regex(
        """$START(?:(?:should i |can i |kya main )?(?:buy|invest in|purchase|put money in|lu|lun|kharidun) (?:the |some |a )?(?:$PRODUCT)""" +
            """|which (?:fund|stock|share|etf|mutual fund)s?(?: (?:to|should i) (?:buy|invest))?|konsa (?:fund|stock|share))$END""",
        RegexOption.IGNORE_CASE,
    )

    fun check(
        text: String,
        hasAmount: Boolean,
    ): Verdict = when {
        DISTRESS.containsMatchIn(text) -> Verdict.Distress
        SECURITY.containsMatchIn(text) -> Verdict.Security(hasAmount)
        else -> Verdict.Proceed
    }
}

/** English lines for the affordability replies that are not in the content library yet; the library's `tmpl.afford.*` lines win. */
object AffordTexts {
    const val DISTRESS =
        "That sounds heavy, and I won't give a buy-or-wait verdict on it. If it helps, I can show what is due and what can move. " +
            "Talking to someone you trust, or a local helpline, can help too."
    const val SECURITY = "I can't say which one to buy. I can check whether a monthly amount fits your budget, if you tell me how much."

    fun contribution(amount: String) = "Check $amount a month"

    fun contributionQuestion(amount: String) = "can I afford $amount a month"
}
