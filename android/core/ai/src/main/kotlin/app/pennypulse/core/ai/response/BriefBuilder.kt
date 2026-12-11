package app.pennypulse.core.ai.response

import app.pennypulse.domain.behaviour.Finding

/** What the brief builder is handed for one answer. All of it comes from code: the engine, the tools and the preflight. */
data class BriefInput(
    val intent: String,
    val playbookId: String?,
    val language: String,
    val headline: Headline,
    val facts: List<BriefFact> = emptyList(),
    val declaredShape: String? = null,
    val simpleRead: Boolean = false,
    val mood: MoodInput = MoodInput(),
    val goals: List<BriefGoal> = emptyList(),
    val preferences: List<String> = emptyList(),
    val context: List<String> = emptyList(),
    val followups: List<String> = emptyList(),
    val visual: BriefVisual? = null,
    val basis: String? = null,
    val mayInclude: List<String> = emptyList(),
)

/**
 * The brief builder (LLD 24 §21.3, §21.4): picks the mood and the shape, links the session thread, and keeps the lead and the facts the
 * answer must contain. One builder for every playbook and simple read; affordability's own input comes from the layered report (N29/N30).
 */
object BriefBuilder {
    fun build(
        input: BriefInput,
        thread: SessionThread? = null,
        topic: String? = null,
        settings: VoiceSettings = VoiceSettings(),
    ): AnswerBrief {
        val mood = MoodSignals.of(input.mood.copy(topicInThread = input.mood.topicInThread || (topic != null && thread?.covers(topic) == true)))
        val choice = ShapeSelector.select(input.playbookId, input.declaredShape, input.simpleRead, mood, settings.shapes)
        val facts = input.facts.mapIndexed { i, f -> f.copy(id = f.id.ifEmpty { "f${i + 1}" }) }
        return AnswerBrief(
            intent = input.intent,
            shape = choice.shape,
            headline = input.headline,
            facts = facts,
            person = BriefPerson(
                goals = input.goals,
                preferences = input.preferences,
                context = input.context,
                threadLinks = thread?.links().orEmpty(),
            ),
            moods = mood,
            mustInclude = facts.filter { it.role != null }.map { it.id },
            mayInclude = input.mayInclude,
            visual = input.visual.takeIf { choice.shape.visual },
            followups = input.followups.take(MAX_FOLLOWUPS),
            language = input.language,
            headsUpPrefix = choice.headsUpPrefix,
            basis = input.basis,
        )
    }

    /**
     * An existing playbook or simple read: the engine's sentences (findings already written by the templates, with refs) become the lead
     * and the facts, and each finding's plain meanings ride with its fact. [sentences] and [findings] are in the same order.
     */
    fun fromSentences(
        playbookId: String?,
        language: String,
        sentences: List<String>,
        findings: List<Finding> = emptyList(),
        base: BriefInput? = null,
    ): BriefInput {
        val first = sentences.firstOrNull().orEmpty()
        val rest = sentences.drop(1)
        val roles = rolesFor(playbookId, base?.declaredShape, base?.simpleRead == true)
        return (base ?: BriefInput(playbookId ?: "answer", playbookId, language, Headline("ENGINE", text = first))).copy(
            playbookId = playbookId,
            language = language,
            headline = Headline("ENGINE", text = first),
            facts = rest.mapIndexed { i, s ->
                BriefFact(
                    id = "f${i + 1}",
                    textKey = findings.getOrNull(i + 1)?.templateKey ?: "fact",
                    text = s,
                    meaning = findings.getOrNull(i + 1)?.let(FindingMeanings::of).orEmpty(),
                    role = roles.getOrElse(i) { roles.lastOrNull() },
                )
            },
        )
    }

    private fun rolesFor(
        playbookId: String?,
        declared: String?,
        simple: Boolean,
    ): List<String> = when (ShapeSelector.select(playbookId, declared, simple).shape) {
        Shape.QUICK_FACT -> listOf("context")
        Shape.VERDICT -> listOf("why", "option", "risk", "change")
        Shape.DIAGNOSIS -> listOf("cause", "meaning", "lever")
        Shape.PLAN -> listOf("change", "change", "change", "why")
        Shape.COMPARISON -> listOf("diff")
        Shape.HEADS_UP -> listOf("cause", "fix")
        Shape.PROGRESS -> listOf("number", "unlock")
        Shape.TOUGH_MOMENT -> listOf("safe", "step", "step", "support")
    }

    private const val MAX_FOLLOWUPS = 3
}
