package app.pennypulse.core.ai.response

import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.privacy.GroundedNumbers

/** What the compose call carries besides the brief (LLD 24 §21.12). */
data class ComposeRequest(
    val brief: AnswerBrief,
    /** The rendered session thread (C12), already masked. */
    val thread: String,
    val exemplars: List<ExemplarLibrary.Exemplar>,
    /** Set on the one repair call: the sentences that failed, and why. The same request id is used, so it is not counted again. */
    val repair: List<SentenceRepair.Failure>? = null,
    /** Set on a style rewrite: what the lint found. */
    val rewrite: List<StyleLint.Violation>? = null,
    /** The answer being repaired or rewritten. */
    val previous: String? = null,
)

/** The call context: the question's request id and the trace the privacy and cloud steps are written to. */
data class ComposeContext(
    val requestId: String,
    val trace: RunTrace? = null,
    /** The exact outbound payload goes through this before it is sent; any leak it names stops the call (LLD 09, AF-C9). */
    val leakCheck: (String) -> List<String> = { emptyList() },
)

sealed interface Composed {
    data class Text(val text: String, val grounded: GroundedNumbers) : Composed

    /** Offline, locked, out of allowance, cloud down or refused by the privacy check: the template version is used. */
    data class Unavailable(val reason: String, val stop: Stop? = null) : Composed
}

/** Port: the cloud composer (purpose `compose`), implemented in :core:aicloud. */
fun interface Composer {
    suspend fun compose(
        request: ComposeRequest,
        context: ComposeContext,
    ): Composed

    companion object {
        val NONE = Composer { _, _ -> Composed.Unavailable("no_cloud") }
    }
}

/** The finished answer: the Markdown text, its chips and how it came about (for the trace and the tests). */
data class FinalAnswer(val text: String, val chips: List<String>, val source: Source, val note: String? = null) {
    enum class Source { COMPOSED, REPAIRED, TEMPLATE }
}

/**
 * The response pipeline (LLD 24 §21.3, AF-C13): brief → shape → compose → guards → StyleLint → answer, with the template version of the
 * same shape whenever the model is unavailable, the verdict is contradicted, over 30% of sentences are dropped or the style cannot be
 * mended. The answer that leaves here always passes StyleLint. No answer bypasses it.
 */
class ResponsePipeline(private val composer: Composer = Composer.NONE, private val settings: () -> VoiceSettings = { VoiceSettings() }) {
    private fun options(brief: AnswerBrief): StyleLint.Options {
        val s = settings()
        return StyleLint.Options(brief.shape, brief.language, s.bannedFor(brief.language), basisAllowed = brief.basis != null, words = s.range(brief.shape))
    }

    /**
     * Composes [brief] and returns the checked answer. [guards] are the number, claim and advice guards of this request (the number guard
     * is built from the references the brief carried). [thread] is the session thread, rendered.
     */
    suspend fun answer(
        brief: AnswerBrief,
        thread: String,
        context: ComposeContext,
        guards: List<SentenceGuard>,
    ): FinalAnswer {
        val options = options(brief)
        val request = ComposeRequest(brief, thread, settings().library().forShape(brief.shape, brief.language))
        val first = composer.compose(request, context)
        if (first !is Composed.Text) return template(brief, (first as Composed.Unavailable).reason)

        val repair = SentenceRepair(guards) { lead -> VerdictGuard.accepts(lead, brief.headline.polarity) }
        val repaired = repair.repair(first.text) { failures ->
            when (val again = composer.compose(request.copy(repair = failures, previous = first.text), context)) {
                is Composed.Text -> StyleLint.sentences(again.text).take(failures.size).takeIf { it.size == failures.size }
                is Composed.Unavailable -> null
            }
        }
        val kept = when (repaired) {
            is SentenceRepair.Result.Template -> return template(brief, repaired.reason)
            is SentenceRepair.Result.Text -> repaired
        }
        var text = StyleLint.fix(kept.text)
        var violations = StyleLint.lint(text, options)
        if (violations.isNotEmpty()) {
            // One rewrite of the offending text; whatever still fails goes to the template.
            val again = composer.compose(request.copy(rewrite = violations, previous = text), context)
            if (again is Composed.Text) {
                text = StyleLint.fix(again.text)
                violations = StyleLint.lint(text, options)
            }
            if (violations.isNotEmpty()) return template(brief, "style:${violations.first().rule}")
        }
        val source = if (kept.dropped > 0 || kept.regenerated > 0) FinalAnswer.Source.REPAIRED else FinalAnswer.Source.COMPOSED
        return FinalAnswer(text, brief.followups.take(MAX_CHIPS), source, "${kept.dropped} dropped, ${kept.regenerated} rewritten")
    }

    /** The template version of the shape: offline, locked, out of allowance and every fallback. It is mended to pass the lint too. */
    fun offline(
        brief: AnswerBrief,
        reason: String = "offline",
    ): FinalAnswer = template(brief, reason)

    private fun template(
        brief: AnswerBrief,
        reason: String,
    ): FinalAnswer {
        val rendered = ShapeRenderer.render(brief)
        return FinalAnswer(StyleLint.fix(rendered.text), rendered.chips, FinalAnswer.Source.TEMPLATE, reason)
    }

    private companion object {
        const val MAX_CHIPS = 3
    }
}
