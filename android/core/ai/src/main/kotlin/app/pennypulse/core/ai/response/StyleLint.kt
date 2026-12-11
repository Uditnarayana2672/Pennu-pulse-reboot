package app.pennypulse.core.ai.response

/**
 * StyleLint (LLD 24 §21.8, AF-C13). Reads an answer in the light-Markdown the chat renders (`**bold**`, `*italic*`, `- ` bullets,
 * `## ` headings) and reports every rule it breaks. [fix] repairs what is only formatting (a missing bold lead, an exclamation after a
 * number, too many bullets in a group are not touched: that is content). Every answer passes through here, model-written or template.
 */
object StyleLint {
    enum class Rule { BOLD_LEAD, FILLER, PARAGRAPH, BULLETS, MONEY_FORMAT, HEADING, BANNED, LENGTH, EXCLAMATION, BASIS }

    data class Violation(val rule: Rule, val detail: String)

    data class Options(
        val shape: Shape,
        val language: String = "en",
        val banned: List<String> = Banned.defaults(language),
        /** True when estimates or defaults were used; the italic basis line is then allowed (and only then). */
        val basisAllowed: Boolean = false,
        val lengthSlack: Double = 0.15,
        val words: IntRange = shape.min..shape.max,
    )

    private val SENTENCE_END = Regex("""(?<=[.!?।])\s+""")
    private val WORDS = Regex("""[\p{L}\p{N}₹][\p{L}\p{N}₹.,'’%-]*""")
    private val PLAIN_RUPEE = Regex("""(?:₹|Rs\.?\s?)\s?(\d+)(?![\d,])""")
    private val BAD_GROUPING = Regex("""₹\s?(?:\d{3},\d{3}(?!\d)|\d{1,3}(?:,\d{3}){2,}|\d{1,3}(?:,\d{2})*,\d{4,})""")
    private val EXCLAIM_AFTER_NUMBER = Regex("""[\d₹%]\s*!""")
    private val BULLET = Regex("""^\s*[-•]\s+""")
    private val HEADING = Regex("""^#{1,3}\s+""")
    private val LEAD = Regex("""^\s*\*\*(.+?)\*\*""")
    private val FILLER = listOf("sure", "great question", "let me check", "let me look", "of course", "certainly", "absolutely", "ज़रूर", "zaroor")
    private const val MAX_BULLETS = 3
    private const val MAX_SENTENCES = 3
    private const val HEADING_FROM = 150
    private const val PLAIN_RUPEE_FROM = 1000

    fun words(text: String): Int = WORDS.findAll(strip(text)).count()

    fun strip(text: String): String = text.replace("**", "").replace(Regex("""(?<!\*)\*(?!\*)"""), "").replace(HEADING, "")

    /** The text of the first sentence, without Markdown. */
    fun lead(text: String): String = sentences(text.trim().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()).firstOrNull().orEmpty()

    fun sentences(text: String): List<String> = strip(text).trim().split(SENTENCE_END).map { it.trim() }.filter { it.isNotEmpty() }

    fun lint(
        text: String,
        o: Options,
    ): List<Violation> {
        val out = ArrayList<Violation>()
        val lines = text.lines()
        val first = lines.firstOrNull { it.isNotBlank() }.orEmpty()
        if (!LEAD.containsMatchIn(first)) out += Violation(Rule.BOLD_LEAD, "the first sentence is not bold")
        val lead = lead(text).lowercase()
        FILLER.firstOrNull { lead.startsWith(it) }?.let { out += Violation(Rule.FILLER, "opens with \"$it\"") }
        val words = words(text)
        if (words > HEADING_FROM) {
            // Headings only above 150 words; that is allowed, never required.
        } else if (lines.any { HEADING.containsMatchIn(it) }) {
            out += Violation(Rule.HEADING, "a heading in an answer of $words words")
        }
        paragraphs(text).forEach { p ->
            val prose = p.filterNot { BULLET.containsMatchIn(it) }
            if (prose.isNotEmpty() && sentences(prose.joinToString(" ")).size > MAX_SENTENCES) {
                out += Violation(Rule.PARAGRAPH, "a paragraph of more than $MAX_SENTENCES sentences")
            }
            if (p.count { BULLET.containsMatchIn(it) } > MAX_BULLETS) out += Violation(Rule.BULLETS, "more than $MAX_BULLETS bullets in a group")
        }
        if (BAD_GROUPING.containsMatchIn(text) || PLAIN_RUPEE.findAll(text).any { it.groupValues[1].toLong() >= PLAIN_RUPEE_FROM }) {
            out += Violation(Rule.MONEY_FORMAT, "money is not written as ₹45,000 (Indian grouping)")
        }
        if (EXCLAIM_AFTER_NUMBER.containsMatchIn(text)) out += Violation(Rule.EXCLAMATION, "an exclamation mark after a number")
        val lower = strip(text).lowercase()
        o.banned.firstOrNull { lower.contains(it.lowercase()) }?.let { out += Violation(Rule.BANNED, "uses \"$it\"") }
        val min = (o.words.first * (1 - o.lengthSlack)).toInt()
        val max = (o.words.last * (1 + o.lengthSlack)).toInt()
        if (words < min || words > max) out += Violation(Rule.LENGTH, "$words words; ${o.shape.name} runs ${o.words.first} to ${o.words.last}")
        val basis = lines.count { it.trim().let { l -> l.startsWith("*") && !l.startsWith("**") && l.endsWith("*") } }
        if (basis > 1 || basis == 1 && !o.basisAllowed) out += Violation(Rule.BASIS, "a basis line without estimates, or more than one")
        return out
    }

    /** Fixes the formatting violations only: bold lead, exclamation marks after numbers, filler openings, stray headings. */
    fun fix(text: String): String {
        var t = text.trim()
        t = EXCLAIM_AFTER_NUMBER.replace(t) { it.value.replace("!", ".").replace(" .", ".") }
        val lines = t.lines().toMutableList()
        val at = lines.indexOfFirst { it.isNotBlank() }
        if (at >= 0) {
            var line = lines[at]
            FILLER.firstOrNull { line.trimStart('*', ' ').lowercase().startsWith(it) }?.let {
                line = line.trimStart('*', ' ').drop(it.length).trimStart(' ', ',', '.', '!', ':', '-').replaceFirstChar { c -> c.uppercase() }
            }
            if (!LEAD.containsMatchIn(line)) {
                val parts = line.trim().split(SENTENCE_END, limit = 2)
                line = "**${parts[0].trim()}**" + parts.getOrNull(1)?.let { " $it" }.orEmpty()
            }
            lines[at] = line
        }
        t = lines.joinToString("\n")
        if (words(t) <= HEADING_FROM) t = t.lines().joinToString("\n") { HEADING.replace(it, "") }
        return t.trim()
    }

    private fun paragraphs(text: String): List<List<String>> = text.split(Regex("""\n\s*\n""")).map { block ->
        block.lines().filter { it.isNotBlank() }
    }.filter { it.isNotEmpty() }
}

/** The banned phrases (§21.8 rule 9), per language. Signed config `voice.banned.<lang>` replaces these; these are the shipped defaults. */
object Banned {
    private val EN =
        listOf("great question", "as an ai", "i hope this helps", "you should", "it's important to", "it’s important to", "don't worry", "don’t worry")
    private val HINGLISH =
        listOf(
            "great question",
            "as an ai",
            "i hope this helps",
            "aapko chahiye",
            "aapko karna chahiye",
            "zaroori hai ki",
            "chinta mat kijiye",
            "tension mat lo",
        )
    private val HI = listOf("बहुत अच्छा सवाल", "एक एआई के रूप में", "आपको चाहिए", "आपको करना चाहिए", "ज़रूरी है कि", "चिंता मत कीजिए", "चिंता न करें")

    fun defaults(language: String): List<String> = when (language) {
        "hi" -> HI
        "hinglish", "hi-Latn" -> HINGLISH
        else -> EN
    }
}
