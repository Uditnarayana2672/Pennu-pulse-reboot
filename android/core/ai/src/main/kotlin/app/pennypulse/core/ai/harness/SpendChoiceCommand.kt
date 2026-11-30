package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.playbook.ShownPattern

/**
 * "Don't show this again", "keep it this month", "call that office lunch" (LLD 23 §7, §11.3), read on the phone in English, Hinglish and
 * Hindi. Only a message that is nothing but the command is read, and each one ends as a row in the review form.
 */
sealed interface SpendChoiceCommand {
    /** What it is about, as typed; null for "it", "this", "them". */
    val subject: String?

    data class Hide(override val subject: String?) : SpendChoiceCommand

    /** Leave it alone: [thisPeriod] only, or until changed. */
    data class Keep(override val subject: String?, val thisPeriod: Boolean) : SpendChoiceCommand

    data class Flexible(override val subject: String?, val thisPeriod: Boolean) : SpendChoiceCommand

    /** A name for the habit shown, or ([occasion]) for the one-off. */
    data class Name(val name: String, val occasion: Boolean) : SpendChoiceCommand {
        override val subject: String? = null
    }

    companion object {
        private val THIS_PERIOD = Regex("""(?<![\p{L}\p{M}])(?:this month|this period|for now|is mahine|इस महीने)(?: only| hi| ही)?(?![\p{L}\p{M}])""")
        private val POINTERS = setOf(
            "it", "this", "that", "these", "them", "those", "this one", "that one", "ye", "yeh", "isse", "ise", "isko", "inko", "inhe", "woh", "wo",
            "यह", "ये", "इसे", "इसको", "इन्हें", "वह", "वो",
        )

        private val HIDE = listOf(
            Regex("""^(?:please )?(?:don t|dont|do not|never) show(?: me)? (.+?)(?: again| anymore| any more)$"""),
            Regex("""^(?:please )?stop showing(?: me)? (.+?)(?: again| anymore| any more)?$"""),
            Regex("""^(.+?) (?:dobara|phir se|fir se|aage se) mat (?:dikhana|dikhao|batana|batao)$"""),
            Regex("""^(.+?) (?:दोबारा|फिर से|आगे से) मत (?:दिखाना|दिखाओ|बताना|बताओ)$"""),
        )
        private val KEEP = listOf(
            Regex("""^(?:please )?keep (.+)$"""),
            Regex("""^(.+?) (?:rehne do|rehne de|mat kaato|mat kato|mat ghatao)$"""),
            Regex("""^(.+?) (?:रहने दो|रहने दें|मत काटो|मत घटाओ)$"""),
        )
        private val FLEXIBLE = listOf(
            Regex("""^(.+?) (?:is|are) (?:usually )?(?:flexible|something i can reduce|something i can cut)$"""),
            Regex("""^i can (?:usually )?(?:reduce|cut|cut down on) (.+)$"""),
            Regex("""^(.+?) (?:kam kar sakta|kam kar sakti|kam ho sakta)(?: hoon| hu| hun| hai)?$"""),
            Regex("""^(.+?) कम (?:कर सकता|कर सकती|हो सकता) (?:हूँ|हूं|है)$"""),
        )
        private val NAME = listOf(
            Regex("""^(?:yes |yeah )?(?:call|name) (?:it|this|that|these|them) (.+)$"""),
            Regex("""^(?:haan )?(?:isko|ise|inko) (.+?) (?:bolo|bulao|naam do)$"""),
            Regex("""^(?:हाँ |हां )?(?:इसे|इसको|इन्हें) (.+?) (?:कहो|बुलाओ|नाम दो)$"""),
        )
        private val OCCASION = listOf(
            Regex("""^(?:yes |yeah )?(?:that|it) was (?:a|an|one) (.+)$"""),
            Regex("""^(?:haan )?(?:woh|wo|ye|yeh) ek (.+?) (?:tha|thi)$"""),
            Regex("""^(?:हाँ |हां )?(?:वह|वो|यह|ये) एक (.+?) (?:था|थी)$"""),
        )
        private val PUNCTUATION = Regex("""[?!.,;:'"“”‘’()।\-]""")
        private val SPACES = Regex("""\s+""")
        private const val NAME_WORDS = 4

        fun clean(text: String): String = text.lowercase().replace(PUNCTUATION, " ").replace(SPACES, " ").trim()

        fun parse(text: String): SpendChoiceCommand? {
            val whole = clean(text)
            first(HIDE, whole)?.let { return Hide(subject(it)) }
            first(NAME, whole)?.let { return name(it, occasion = false) }
            first(OCCASION, whole)?.let { return name(it, occasion = true) }
            // "This month" may sit anywhere in a keep or a flexible; it is taken out before the rest is read.
            val period = THIS_PERIOD.containsMatchIn(whole)
            val rest = whole.replace(THIS_PERIOD, " ").replace(SPACES, " ").trim()
            first(FLEXIBLE, rest)?.let { return Flexible(subject(it), period) }
            return first(KEEP, rest)?.let { Keep(subject(it), period) }
        }

        private fun first(patterns: List<Regex>, text: String): String? = patterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1)?.trim() }

        private fun subject(words: String): String? = words.takeIf { it !in POINTERS }

        private fun name(words: String, occasion: Boolean): Name? =
            words.takeIf { it.isNotEmpty() && it.split(' ').size <= NAME_WORDS && it.none(Char::isDigit) }?.let { Name(it, occasion) }

        /** The shown habit or one-off the words point at: no words means the first one the latest answer told. */
        fun find(subject: String?, shown: List<ShownPattern>): ShownPattern? {
            if (subject == null) return shown.firstOrNull()
            val wanted = subject.removePrefix("the ").removePrefix("my ").removeSuffix(" payments").removeSuffix(" habit").trim()
            return shown.firstOrNull { p -> p.words.any { it.equals(wanted, true) } || p.name.equals(subject, true) }
                ?: shown.singleOrNull { it.category.equals(wanted, true) }
        }
    }
}
