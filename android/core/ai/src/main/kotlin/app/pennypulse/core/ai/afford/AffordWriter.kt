package app.pennypulse.core.ai.afford

import app.pennypulse.core.actions.affordability.AffordAnswer
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.playbook.AffordParts
import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.response.AdviceSentenceGuard
import app.pennypulse.core.ai.response.AnswerBrief
import app.pennypulse.core.ai.response.BriefBuilder
import app.pennypulse.core.ai.response.BriefFact
import app.pennypulse.core.ai.response.BriefInput
import app.pennypulse.core.ai.response.BriefVisual
import app.pennypulse.core.ai.response.ClaimSentenceGuard
import app.pennypulse.core.ai.response.ComposeContext
import app.pennypulse.core.ai.response.Composer
import app.pennypulse.core.ai.response.FinalAnswer
import app.pennypulse.core.ai.response.Headline
import app.pennypulse.core.ai.response.MoodInput
import app.pennypulse.core.ai.response.NumberSentenceGuard
import app.pennypulse.core.ai.response.Polarity
import app.pennypulse.core.ai.response.ResponsePipeline
import app.pennypulse.core.ai.response.SentenceGuard
import app.pennypulse.core.ai.response.SessionThread
import app.pennypulse.core.ai.response.VoiceSettings
import app.pennypulse.domain.affordability.RequestType
import app.pennypulse.domain.affordability.Status
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Claim

/**
 * The affordability brief (LLD 24 N29, N31, §21.4): the layered report's own sentences, with their references, become the brief's lead and
 * facts. Nothing is added and nothing is worked out here, so the writer can only say what the engine already said (AF-C1). The shape is
 * VERDICT; a heads-up opens it when the stress test fails or the person is already below the cushion, and a tough-moment shape replaces it
 * for an emergency (the shape selector reads the mood).
 */
object AffordBrief {
    fun input(
        answer: AffordAnswer,
        parts: AffordParts,
        language: Language,
        withChart: Boolean,
    ): BriefInput {
        val d = answer.decision
        val polarity = when (d.status) {
            Status.AFFORDABLE_NOW, Status.AFFORDABLE_WITH_PLAN -> Polarity.POSITIVE
            Status.NOT_AFFORDABLE -> Polarity.NEGATIVE
            Status.AFFORDABLE_LATER -> Polarity.NEUTRAL
        }
        val stressHolds = d.chosen?.stress?.passed != false
        val facts = buildList {
            parts.why?.let { add(fact("why", "why", it)) }
            parts.whenInFull?.let { add(fact("why", "when_in_full", it)) }
            parts.options?.lines()?.map { it.removePrefix("• ").trim() }?.filter(String::isNotEmpty)?.forEach { add(fact("option", "option", it)) }
            parts.risks?.let { add(fact("risk", "risk", it, mapOf("stress" to if (stressHolds) "holds" else "tight"))) }
            parts.changes?.let { add(fact("change", "change", it)) }
        }
        return BriefInput(
            intent = "afford_purchase",
            playbookId = "afford_purchase",
            language = language.stored,
            headline = Headline("AFFORD_${d.status.name}", polarity = polarity, text = parts.verdict),
            facts = facts,
            mood = MoodInput(
                lowestHeadroom = answer.pack.binding?.headroom,
                belowCushion = !stressHolds || answer.state.opening < answer.state.cushion.amount,
                distressWords = answer.request.type == RequestType.EMERGENCY,
                firstOfIntent = true,
            ),
            followups = parts.chips.map { it.label },
            visual = BriefVisual("LINE", "forecast").takeIf { withChart },
            basis = parts.confidence?.takeIf { d.confidence != app.pennypulse.domain.affordability.Grade.A },
        )
    }

    private fun fact(
        role: String,
        key: String,
        text: String,
        meaning: Map<String, String> = emptyMap(),
    ) = BriefFact(id = "", textKey = "afford.$key", text = text, meaning = meaning, role = role)
}

/** What the writer made: the text (references still unfilled), where it came from, and what the brief held. */
data class Written(val text: String, val source: FinalAnswer.Source, val note: String?)

/**
 * The composer for affordability (LLD 24 N31, N32; AF20): the part E pipeline with the VERDICT brief of this answer. The model words and
 * connects the engine's sentences; it cannot change the verdict, method, number, date or ranking. Every sentence passes the number, claim,
 * advice, verdict and wording guards, the style lint and the verdict-polarity check; anything that fails is rewritten once, then dropped,
 * and when the verdict sentence itself fails, the answer is the phone's own layered report (null here). Offline, locked, out of allowance
 * or cloud down give null for the same reason. The call reuses the question's request id, so it is never counted again (N34, AF-E68).
 */
class AffordWriter(
    private val composer: Composer,
    private val settings: () -> VoiceSettings = { VoiceSettings() },
    private val thread: SessionThread = SessionThread(),
) {
    suspend fun write(
        answer: AffordAnswer,
        parts: AffordParts,
        language: Language,
        withChart: Boolean,
        requestId: String,
        trace: RunTrace?,
        mask: (String) -> String = { it },
    ): Written? {
        val s = settings()
        val named = parts.copy(
            verdict = mask(parts.verdict),
            why = parts.why?.let(mask),
            whenInFull = parts.whenInFull?.let(mask),
            options = parts.options?.let(mask),
            risks = parts.risks?.let(mask),
            changes = parts.changes?.let(mask),
            confidence = parts.confidence?.let(mask),
        )
        val brief: AnswerBrief = BriefBuilder.build(AffordBrief.input(answer, named, language, withChart), thread, topic = "afford_purchase", settings = s)
        val given = GroundedNumbers.of(texts = listOf(brief.toJson().toString()))
        val guards: List<SentenceGuard> = listOf(
            AdviceSentenceGuard,
            AffordWordingGuard,
            AffordVerdictGuard(answer.decision.chosen?.method, answer.decision.status),
            NumberSentenceGuard(given),
            ClaimSentenceGuard(language, setOf(Claim.LEDGER), emptyList()),
        )
        val context = ComposeContext(requestId, trace) { payload -> figures(payload) }
        val final = ResponsePipeline(composer) { s }.answer(brief, thread.render(), context, guards)
        trace?.begin(StepName.GUARD, Where.PHONE, "ResponsePipeline")?.finish("${final.source.name.lowercase()} ${final.note.orEmpty()}".trim())
        if (final.source == FinalAnswer.Source.TEMPLATE) return null
        return Written(final.text, final.source, final.note)
    }

    /** The brief holds references and dates only: a rupee sign, or a long number that is not an ISO date, means something that must not leave was put in. */
    private fun figures(payload: String): List<String> {
        val bare = ISO_DATE.replace(payload, "")
        return buildList {
            if ('₹' in bare) add("rupee sign")
            if (LONG_NUMBER.containsMatchIn(bare)) add("number")
        }
    }

    private companion object {
        val ISO_DATE = Regex("""\d{4}-\d{2}-\d{2}""")
        val LONG_NUMBER = Regex("""\d{4,}|\d{1,3}(?:,\d{2,3})+""")
    }
}
