package app.pennypulse.core.ai.response

/**
 * The template version of every shape (LLD 24 §21.12): built from the brief's code-written lead and fact sentences, in the shape's own
 * order, with the same skeleton as a composed answer (bold lead, bold labels, at most three bullets, an italic basis line, chips). Used
 * offline, locked, out of allowance and whenever the guards give up on a composed answer. It is never empty while the brief has a lead.
 */
object ShapeRenderer {
    data class Rendered(val text: String, val chips: List<String>)

    private data class Part(val role: String, val label: Map<String, String>, val bullets: Boolean = false)

    private fun label(
        en: String,
        hinglish: String,
        hi: String,
    ) = mapOf("en" to en, "hinglish" to hinglish, "hi" to hi)

    private val NONE = emptyMap<String, String>()

    private val PARTS: Map<Shape, List<Part>> = mapOf(
        Shape.QUICK_FACT to listOf(Part("context", NONE)),
        Shape.VERDICT to listOf(
            Part("why", label("Why:", "Kyun:", "क्यों:")),
            Part("option", label("Options", "Options", "विकल्प"), bullets = true),
            Part("goal", label("Goal impact:", "Goal par asar:", "लक्ष्य पर असर:")),
            Part("risk", label("One risk:", "Ek risk:", "एक जोखिम:")),
            Part("change", label("What changes it:", "Kya badlega:", "क्या बदलेगा:")),
        ),
        Shape.DIAGNOSIS to listOf(
            Part("cause", NONE),
            Part("meaning", NONE),
            Part("lever", label("Fastest lever:", "Sabse tez tareeka:", "सबसे तेज़ तरीका:")),
        ),
        Shape.PLAN to listOf(
            Part("change", label("Proposed", "Prastaav", "प्रस्ताव"), bullets = true),
            Part("why", label("Why:", "Kyun:", "क्यों:")),
        ),
        Shape.COMPARISON to listOf(Part("diff", label("What differs", "Kya alag hai", "क्या अलग है"), bullets = true)),
        Shape.HEADS_UP to listOf(
            Part("cause", NONE),
            Part("fix", label("Simple fix:", "Aasaan upay:", "आसान उपाय:")),
        ),
        Shape.PROGRESS to listOf(Part("number", NONE), Part("unlock", NONE)),
        Shape.TOUGH_MOMENT to listOf(
            Part("safe", NONE),
            Part("step", label("First steps", "Pehle ke kadam", "पहले कदम"), bullets = true),
            Part("support", NONE),
        ),
    )

    private const val MAX_BULLETS = 3

    fun render(brief: AnswerBrief): Rendered {
        val lang = if (brief.language == "hi-Latn") "hinglish" else brief.language
        val byRole = brief.facts.filter { !it.text.isNullOrBlank() }.groupBy { it.role ?: "context" }
        val blocks = ArrayList<String>()
        val prefix = byRole["heads_up"]?.firstOrNull()?.text.takeIf { brief.headsUpPrefix }
        val lead = brief.headline.text.orEmpty().trim()
        when {
            prefix != null -> {
                blocks += bold(prefix)
                if (lead.isNotEmpty()) blocks += lead
            }
            lead.isNotEmpty() -> blocks += bold(lead)
            else -> byRole.values.firstOrNull()?.firstOrNull()?.text?.let { blocks += bold(it) }
        }
        val used = HashSet<String>()
        PARTS.getValue(brief.shape).forEach { part ->
            val facts = byRole[part.role].orEmpty().also { if (it.isNotEmpty()) used += part.role }
            if (facts.isEmpty()) return@forEach
            val label = part.label[lang] ?: part.label["en"]
            if (part.bullets) {
                val bullets = facts.take(MAX_BULLETS).joinToString("\n") { "- ${it.text}" }
                blocks += if (label != null) "**$label**\n$bullets" else bullets
            } else {
                val body = facts.joinToString(" ") { it.text.orEmpty() }
                blocks += if (label != null) "**$label** $body" else body
            }
        }
        // A fact whose role the shape has no place for still has to be said, before the basis line.
        byRole.filterKeys { it !in used && it != "heads_up" && it != "context" }.values.flatten().take(MAX_BULLETS).forEach { blocks += it.text.orEmpty() }
        if (brief.shape != Shape.QUICK_FACT) byRole["context"]?.takeIf { "context" !in used }?.let { blocks += it.joinToString(" ") { f -> f.text.orEmpty() } }
        brief.basis?.takeIf { it.isNotBlank() }?.let { blocks += "*$it*" }
        return Rendered(blocks.filter { it.isNotBlank() }.joinToString("\n\n"), brief.followups.take(MAX_CHIPS))
    }

    private fun bold(text: String): String = if (text.trim().startsWith("**")) text.trim() else "**${text.trim().trimEnd()}**"

    private const val MAX_CHIPS = 3
}
