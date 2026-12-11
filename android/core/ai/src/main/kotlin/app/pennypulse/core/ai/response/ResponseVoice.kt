package app.pennypulse.core.ai.response

/** A final answer of the agent loop, about to be shown: [modelWritten] says whether the model's own text passed the guards or the phone's template stands. */
data class VoiceDraft(
    val text: String,
    val modelWritten: Boolean,
    val playbookId: String?,
    val declaredShape: String?,
    val simpleRead: Boolean,
    val language: String,
)

/**
 * The last step of every loop answer (LLD 24 §21.3, AF-C13): nothing reaches the chat without going through here. A model-written text is
 * mended to the readability rules and loses any sentence with a banned phrase; a template or local answer is rendered as its shape
 * (bold lead, labelled body) from the engine's own sentences. No model call. [OFF] keeps the text as it is, for the v1 tests.
 */
fun interface ResponseVoice {
    fun finish(draft: VoiceDraft): String

    companion object {
        val OFF = ResponseVoice { it.text }
    }
}

class PipelineVoice(private val settings: () -> VoiceSettings = { VoiceSettings() }) : ResponseVoice {
    override fun finish(draft: VoiceDraft): String {
        if (draft.text.isBlank()) return draft.text
        val s = settings()
        val choice = ShapeSelector.select(draft.playbookId, draft.declaredShape, draft.simpleRead, overrides = s.shapes)
        val options = StyleLint.Options(choice.shape, draft.language, s.bannedFor(draft.language), words = s.range(choice.shape))
        val clean = withoutBanned(draft.text, options.banned)
        if (draft.modelWritten) return StyleLint.fix(clean)
        val sentences = clean.lines().flatMap { line -> StyleLint.sentences(line).ifEmpty { listOf(line.trim()).filter(String::isNotEmpty) } }
        if (sentences.size < 2) return StyleLint.fix(clean)
        val input = BriefBuilder.fromSentences(
            draft.playbookId,
            draft.language,
            sentences,
            base = null,
        ).copy(declaredShape = draft.declaredShape, simpleRead = draft.simpleRead)
        val brief = BriefBuilder.build(input, settings = s)
        return StyleLint.fix(ShapeRenderer.render(brief).text)
    }

    private fun withoutBanned(
        text: String,
        banned: List<String>,
    ): String = text.lines().joinToString("\n") { line ->
        val sentences = StyleLint.sentences(line)
        if (sentences.none { s -> banned.any { s.lowercase().contains(it.lowercase()) } }) {
            line
        } else {
            sentences.filterNot { s -> banned.any { s.lowercase().contains(it.lowercase()) } }.joinToString(" ")
        }
    }
}
