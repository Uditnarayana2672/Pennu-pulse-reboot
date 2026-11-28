package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.playbook.ShownPattern
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.PreferenceValue

/** Reads the replies to Penny's two questions, and whether a message is about one habit in particular. All code, no model. */
object SpendAskReply {
    const val NAME_WORDS = 4
    private const val FLEXIBLE = 4
    private const val PAISE = 100L

    private val KEEP_PERIOD = Regex(
        """^(?:keep (?:it|them) (?:for )?this (?:month|period)|is mahine (?:inhe |ise )?rehne (?:do|dein)|""" +
            """इस महीने (?:इन्हें |इसे )?रहने (?:दो|दें))$""",
    )
    private val KEEP = Regex("""^(?:keep(?: it| them)?|(?:inhe |ise )?rehne (?:do|dein)|(?:इन्हें |इसे )?रहने (?:दो|दें))$""")
    private val PERIOD = Regex("""^(?:only this (?:month|period)|(?:just )?this month(?: only)?|sirf is mahine|सिर्फ़? इस महीने)$""")
    private val USUAL = Regex("""^(?:yes|yeah|usually|usually flexible|flexible|haan|aam taur par(?: flexible)?|हाँ|हां|आम तौर पर)$""")
    private val YES = Regex("""^(?:yes|yeah|ok|okay|haan|ha|हाँ|हां)$""")
    private val NO = Regex("""^(?:no|nope|nah|nahi|nahin|नहीं|skip|never mind|not now)$""")

    /** Null when the words aren't one of the three answers: nothing is saved on a guess. */
    fun choice(text: String, periodId: String?): SpendAnswer? {
        val reply = SpendChoiceCommand.clean(text.replace('_', ' '))
        val flexible = PreferenceValue.Flexibility(FLEXIBLE)
        return when {
            text == SpendChoiceTexts.KEEP_THIS_MONTH || KEEP_PERIOD.matches(reply) -> periodId?.let { SpendAnswer(PreferenceValue.Protect, it) }
            text == SpendChoiceTexts.THIS_MONTH || PERIOD.matches(reply) -> periodId?.let { SpendAnswer(flexible, it) }
            text == SpendChoiceTexts.KEEP || KEEP.matches(reply) -> SpendAnswer(PreferenceValue.Protect, null)
            text == SpendChoiceTexts.USUALLY || USUAL.matches(reply) -> SpendAnswer(flexible, null)
            else -> null
        }
    }

    /** The name in a reply: the suggested one on yes, nothing on no, else the user's own short words. */
    fun name(text: String, pattern: ShownPattern): String? {
        val reply = SpendChoiceCommand.clean(text)
        return when {
            NO.matches(reply) -> null
            YES.matches(reply) -> pattern.suggestedName
            else -> text.trim().trim('"', '“', '”', '.').takeIf { words(it) in 1..NAME_WORDS }
        }
    }

    fun words(text: String): Int = text.trim().split(Regex("""\s+""")).count { it.isNotEmpty() }

    private val PATTERN_WORDS = listOf("payment", "payments", "habit", "spends", "aadat", "भुगतान", "आदत")
    private val QUESTION_WORDS = listOf("what", "about", "tell", "kya", "batao", "क्या", "बताओ")
    private val DAYPARTS = mapOf(
        Daypart.MORNING to listOf("morning", "subah", "सुबह"),
        Daypart.LUNCH to listOf("lunch", "lunchtime", "दोपहर के खाने"),
        Daypart.AFTERNOON to listOf("afternoon", "dopahar", "दोपहर"),
        Daypart.EVENING to listOf("evening", "shaam", "शाम"),
        Daypart.DINNER to listOf("dinner", "डिनर"),
        Daypart.NIGHT to listOf("night", "raat", "रात"),
    )

    /** The message is about this habit: it says "payments" or "habit" and names it by its amount, time of day or words. */
    fun about(text: String, pattern: ShownPattern): Boolean {
        val padded = " ${SpendChoiceCommand.clean(text.replace("₹", " "))} "
        fun has(word: String) = " $word " in padded
        if (PATTERN_WORDS.none(::has)) return false
        val rupees = pattern.amount?.let { (it.minor / PAISE).toString() }
        return rupees != null &&
            has(rupees) ||
            DAYPARTS[pattern.daypart].orEmpty().any(::has) ||
            pattern.words.any { has(it.lowercase()) }
    }

    fun asksAbout(text: String, pattern: ShownPattern): Boolean {
        val padded = " ${SpendChoiceCommand.clean(text)} "
        return QUESTION_WORDS.any { " $it " in padded } && about(text, pattern)
    }
}
