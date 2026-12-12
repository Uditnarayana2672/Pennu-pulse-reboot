package app.pennypulse.core.ai.afford

import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.EmiOffer
import app.pennypulse.domain.affordability.Tri
import app.pennypulse.domain.ai.PreparedInput

/**
 * The affordability case kept for the next few messages of the chat (LLD 24 N34, AF15): the request and what was answered, the request
 * id it was counted under (a follow-up reuses it, so it is never counted again, AF-E68), the data version it was built on, and the EMI of
 * the chosen way to pay, for "I took the EMI". It lives in the chat's own state and never leaves the phone.
 */
data class AffordSession(val case: AffordCase, val requestId: String, val dataVersion: Long, val emi: EmiOffer? = null, val turns: Int = 0) {
    companion object {
        /** A case stays open this many messages unless a new affordability answer replaces it. */
        const val TURNS = 6
    }
}

/** A message read against the open case on the phone (N34): no understanding call, no new use. */
sealed interface AffordFollow {
    /** One change to the case; the engine runs again over it. */
    data class Change(val case: AffordCase) : AffordFollow

    /** "I took the EMI": a Debt row, pre-filled from the offer, goes to the review form (N33). */
    data object TookEmi : AffordFollow

    /** "Tell me more": one or two read-only model turns with context tools; the verdict is locked (N31b). */
    data object TellMore : AffordFollow
}

object AffordFollowUps {
    /** The feature gate of "Tell me more" (AF21). Free for now with the other workflows; a plan key replaces this one value later. */
    const val TELL_MORE_FEATURE = "workflows"

    private const val START = """(?<![\p{L}\p{M}])"""
    private const val END = """(?![\p{L}\p{M}])"""

    private fun rx(pattern: String) = Regex("$START(?:$pattern)$END", RegexOption.IGNORE_CASE)

    private val WHAT_IF = rx("""what if|and if|how about|what about|if it(?:'s| is| was)|instead|agar|kya hoga agar|अगर|तो क्या""")
    private val TOOK_EMI = rx(
        """i (?:took|have taken|ve taken|got|bought it on|opted for) (?:the |that |this )?emi|(?:took|taken) the emi""" +
            """|emi le li|emi le liya|ईएमआई ले ली|ईएमआई ले लिया""",
    )
    private val TELL_MORE = rx("""tell me more|more (?:detail|details|about this)|explain (?:more|further)|go deeper|aur batao|aur detail|और बताओ|और बताइए""")
    private val NO_CUTS = rx("""(?:without|no|skip|show without) (?:the )?cuts?|cuts? (?:nahi|hata)|बिना कटौती""")

    /** The follow-up this message is, or null when it is a new question (it then goes the usual way). */
    fun parse(
        text: String,
        input: PreparedInput,
        session: AffordSession,
    ): AffordFollow? {
        val case = session.case
        return when {
            TOOK_EMI.containsMatchIn(text) -> AffordFollow.TookEmi.takeIf { session.emi != null }
            TELL_MORE.containsMatchIn(text) -> AffordFollow.TellMore
            NO_CUTS.containsMatchIn(text) ->
                case.session.cuts?.let { AffordFollow.Change(case.copy(session = case.session.copy(cuts = null, cutsOpen = Tri.NO))) }
            WHAT_IF.containsMatchIn(text) -> {
                val amount = input.amounts.singleOrNull()?.value?.minor?.takeIf { it > 0 && it != case.request.amount } ?: return null
                // The quoted offers were for the old price, so they are left out; the engine's own options are re-worked for the new one.
                AffordFollow.Change(case.copy(request = case.request.copy(amount = amount, offers = emptyList())))
            }
            else -> null
        }
    }
}

object AffordSessions {
    /** The EMI of the chosen way to pay, when it is an offer the person could have taken; a missing monthly payment is read from the schedule. */
    fun emiOf(answer: app.pennypulse.core.actions.affordability.AffordAnswer): EmiOffer? {
        val chosen = answer.decision.chosen ?: return null
        if (chosen.method != app.pennypulse.domain.affordability.Method.EMI_OFFER) return null
        val offer = answer.request.offers.firstOrNull { it.id == chosen.offerId } ?: return null
        val scheduled = chosen.payments.filter { it.date >= (offer.firstEmiOn ?: it.date) }.map { it.amount }.maxOrNull()
        return offer.copy(monthlyMinor = offer.monthlyMinor ?: scheduled, firstEmiOn = offer.firstEmiOn ?: chosen.payments.minOfOrNull { it.date })
    }
}

/** Chip words for the follow-ups (en, hi-Latn, hi). The text is also what a tap sends, so [AffordFollowUps] reads it back. */
object AffordWords {
    fun tellMore(language: app.pennypulse.domain.ai.Language) = when (language) {
        app.pennypulse.domain.ai.Language.EN -> "Tell me more"
        app.pennypulse.domain.ai.Language.HINGLISH -> "Aur batao"
        app.pennypulse.domain.ai.Language.HI -> "और बताओ"
    }

    fun tookEmi(language: app.pennypulse.domain.ai.Language) = when (language) {
        app.pennypulse.domain.ai.Language.EN -> "I took the EMI"
        app.pennypulse.domain.ai.Language.HINGLISH -> "EMI le li"
        app.pennypulse.domain.ai.Language.HI -> "ईएमआई ले ली"
    }
}
