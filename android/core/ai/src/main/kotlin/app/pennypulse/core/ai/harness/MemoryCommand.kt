package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.Language

/**
 * "What do you know about me" and "forget Ravi" (LLD 22 §11, lane L1), read by code on the phone (P16b Phase 0 Q5-h). Only a whole
 * message that is clearly one of these matches.
 */
sealed interface MemoryCommand {
    data object About : MemoryCommand

    /** Asks for a yes first (AL-33). */
    data object ForgetAll : MemoryCommand

    /** Only acts when something remembered matches [subject]; otherwise the message goes the usual way ("forget my last entry"). */
    data class Forget(val subject: String) : MemoryCommand

    companion object {
        private fun all(vararg patterns: String) = patterns.map { Regex(it, RegexOption.IGNORE_CASE) }

        private val ABOUT = all(
            """what do you (?:know|remember) about me""",
            """what have you (?:learned|learnt|remembered) about me""",
            """(?:(?:tum|aap) )?mere (?:baare|bare) (?:mein|me) kya (?:jaante|jante|jaanti|janti) (?:ho|hain|hai)""",
            """(?:(?:तुम|आप) )?मेरे बारे में क्या जानते (?:हो|हैं)""",
        )
        private val FORGET_ALL = all(
            """forget (?:everything|all)(?: you know)?(?: about me)?""",
            """(?:mere (?:baare|bare) (?:mein|me) )?sab(?: kuch)? (?:bhool|bhul) (?:jao|jaao|jaiye)""",
            """(?:मेरे बारे में )?सब(?: कुछ)? भूल (?:जाओ|जाइए)""",
        )
        private val FORGET = all(
            """(?:please )?forget (?:about )?(.+)""",
            """(.+?) ko (?:bhool|bhul) (?:jao|jaao|jaiye)""",
            """(.+?) को भूल (?:जाओ|जाइए)""",
        )
        private val NOT_A_SUBJECT = Regex("""(?:it|that|this|them|those|my\b.*|the\b.*|what\b.*)""", RegexOption.IGNORE_CASE)
        private const val MAX_WORDS = 3

        fun parse(text: String): MemoryCommand? {
            val message = text.trim().trimEnd('.', '!', '?', '।').trim().replace(Regex("""\s+"""), " ")
            if (ABOUT.any { it.matches(message) }) return About
            if (FORGET_ALL.any { it.matches(message) }) return ForgetAll
            val subject = FORGET.firstNotNullOfOrNull { it.matchEntire(message)?.groupValues?.get(1) }?.trim() ?: return null
            return Forget(subject).takeUnless { NOT_A_SUBJECT.matches(subject) || subject.split(' ').size > MAX_WORDS }
        }
    }
}

/** Penny's fixed lines for the memory commands, in each wave 1 language. */
object MemoryTexts {
    fun about(lines: List<String>, language: Language): String {
        if (lines.isEmpty()) {
            return when (language) {
                Language.HI -> "मुझे अभी आपके बारे में कुछ याद नहीं है।"
                Language.HINGLISH -> "Abhi mujhe aapke baare mein kuch yaad nahi hai."
                else -> "I don't remember anything about you yet."
            }
        }
        val head = when (language) {
            Language.HI -> "मुझे यह याद है:"
            Language.HINGLISH -> "Mujhe yeh yaad hai:"
            else -> "Here is what I remember:"
        }
        return head + lines.joinToString("") { "\n• $it" }
    }

    fun see(language: Language): String = when (language) {
        Language.HI -> "देखें"
        Language.HINGLISH -> "Dekhein"
        else -> "See"
    }

    fun forgot(items: List<String>, language: Language): String {
        val what = items.joinToString("; ")
        return when (language) {
            Language.HI -> "भूल गया: $what"
            Language.HINGLISH -> "Bhool gaya: $what"
            else -> "Forgotten: $what"
        }
    }

    fun forgotAll(language: Language): String = when (language) {
        Language.HI -> "मैं आपके बारे में सब कुछ भूल गया।"
        Language.HINGLISH -> "Maine aapke baare mein sab bhula diya."
        else -> "I've forgotten everything about you."
    }
}
