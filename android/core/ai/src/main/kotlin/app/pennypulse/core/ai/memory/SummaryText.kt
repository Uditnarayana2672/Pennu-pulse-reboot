package app.pennypulse.core.ai.memory

/**
 * The shape of a chat summary (LLD 22 §9.5): lines under TOPICS, DECISIONS, STATED, OPEN and REFS USED. Everything here is masked
 * text, and cutting it never leaves half a placeholder.
 */
internal object SummaryText {
    private const val TOPICS = "TOPICS"
    private const val REFS = "REFS USED"
    private val HEADINGS = listOf(TOPICS, "DECISIONS", "STATED", "OPEN", REFS)
    private val HEADING = Regex("""^(TOPICS|DECISIONS|STATED|OPEN|REFS USED)\b[ :]*""")
    private val HALF_PLACEHOLDER = Regex("""\{[^\}]*$""")
    private val SPACES = Regex("""\s+""")
    private const val ITEM = "; "
    private const val ASKED_MAX = 80
    private const val REF_MAX = 160

    /** [text] by heading. Without [strict], text under no heading counts as a topic. */
    fun sections(text: String, strict: Boolean = false): Map<String, String> {
        val found = linkedMapOf<String, MutableList<String>>()
        var heading: String? = TOPICS.takeUnless { strict }
        for (line in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            val hit = HEADING.find(line)
            if (hit != null) heading = hit.groupValues[1]
            val rest = if (hit != null) line.substring(hit.range.last + 1).trim() else line
            val under = heading ?: continue
            found.getOrPut(under) { mutableListOf() }.apply { if (rest.isNotEmpty()) add(rest) }
        }
        return found.mapValues { it.value.joinToString(ITEM) }.filterValues { it.isNotEmpty() }
    }

    /**
     * The phone's own summary when the model gives none (AL-63): the summary so far, with what the user asked in the folded
     * messages added to the topics, and the start of Penny's last folded answer. It states nothing code can't know.
     */
    fun fromCode(previous: String?, asked: List<String>, lastAnswer: String?): String {
        val kept = LinkedHashMap(previous?.let { sections(it) }.orEmpty())
        val topics = kept[TOPICS]?.split(ITEM).orEmpty() + asked.map { clip(it, ASKED_MAX) }.filter { it.isNotEmpty() }
        lastAnswer?.let { kept[REFS] = "last answer: " + clip(it.lineSequence().first(), REF_MAX) }
        // The oldest topics go first when the summary is full.
        for (from in 0..topics.size) {
            kept[TOPICS] = topics.drop(from).joinToString(ITEM)
            val text = render(kept)
            if (text.length <= MAX_SUMMARY) return text
        }
        kept.remove(TOPICS)
        return within(render(kept), MAX_SUMMARY)
    }

    /** At most [max] characters, ending at a whole line when one fits. */
    fun within(text: String, max: Int): String {
        if (text.length <= max) return text
        val cut = text.take(max)
        val whole = cut.substringBeforeLast('\n', cut)
        return whole.replace(HALF_PLACEHOLDER, "").trimEnd()
    }

    private fun render(sections: Map<String, String>): String =
        HEADINGS.mapNotNull { name -> sections[name]?.takeIf { it.isNotEmpty() }?.let { "$name $it" } }.joinToString("\n")

    private fun clip(text: String, max: Int): String {
        val line = text.replace(SPACES, " ").replace(";", ",").trim()
        return if (line.length <= max) line else line.take(max).replace(HALF_PLACEHOLDER, "").trimEnd() + "…"
    }
}
