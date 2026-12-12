package app.pennypulse.core.ai.afford

import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnAskOption
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.tools.AffordLocal
import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.AffordEngine
import app.pennypulse.domain.affordability.AffordRulesSource
import app.pennypulse.domain.affordability.Applied
import app.pennypulse.domain.affordability.AskAnswer
import app.pennypulse.domain.affordability.AskId
import app.pennypulse.domain.affordability.AskKind
import app.pennypulse.domain.affordability.AskPlan
import app.pennypulse.domain.affordability.AskPlans
import app.pennypulse.domain.affordability.AskReason
import app.pennypulse.domain.affordability.AskSpec
import app.pennypulse.domain.affordability.AskTemplates
import app.pennypulse.domain.affordability.AskValidator
import app.pennypulse.domain.affordability.AskVerdict
import app.pennypulse.domain.affordability.CaseUpdates
import app.pennypulse.domain.affordability.ComposedAsk
import app.pennypulse.domain.affordability.DialoguePlanner
import app.pennypulse.domain.affordability.DialogueStep
import app.pennypulse.domain.affordability.FactId
import app.pennypulse.domain.affordability.Inconsistency
import app.pennypulse.domain.affordability.InputKind
import app.pennypulse.domain.ai.Language
import java.time.LocalDate

private class Words(val en: String, val hinglish: String, val hi: String) {
    fun of(language: Language) =
        when (language) {
            Language.EN -> en
            Language.HINGLISH -> hinglish
            Language.HI -> hi
        }
}

/** What the dialogue decided after the engine's latest run. */
sealed interface DialogueNext {
    /** Show this ask and wait. [plan] is what the reply is read against; [ask] is the card the chat draws. */
    data class Ask(val plan: AskPlan, val ask: TurnAction.Ask) : DialogueNext

    /** Enough asked: show the answer. [case] carries the writes to offer as Save cards and the cuts that were chosen. */
    data class Report(val case: AffordCase) : DialogueNext
}

/** What a reply did to the case. */
sealed interface Resolved {
    data class Next(val case: AffordCase) : Resolved

    /** The answer did not fit (§7.5): ask the same thing again, with what did not fit named. */
    data class Reask(val plan: AskPlan, val problems: List<Inconsistency>) : Resolved

    /** The words were not an answer to this ask; the message goes on to the usual understanding. */
    data object NotAnAnswer : Resolved
}

/**
 * The dialogue of LLD 24 stage E in the chat (N22 to N27): after every engine run it asks the planner what is next, words the ask (cloud
 * composer when it can, the fixed template when it cannot or fails the validator), and turns the reply into a change to the case. It owns
 * no state: the case lives with the waiting question, so a parked ask resumes where it was (AF-E60).
 */
class AffordDialogue(private val rulesSource: AffordRulesSource, private val composer: AskComposer = AskComposer.NONE) {
    suspend fun next(
        afford: AffordLocal,
        case: AffordCase,
        language: Language,
        requestId: String,
        trace: RunTrace,
        offline: Boolean = false,
    ): DialogueNext {
        val rules = rulesSource.rules()
        val answer = afford.answer
        return when (val step = DialoguePlanner(rules).next(case.request, answer.state, case.session)) {
            is DialogueStep.Ask -> {
                val plan = AskPlans.of(step.spec, case.request, answer.state)
                val wording = worded(plan, language, requestId, trace, topic(case), offline)
                DialogueNext.Ask(plan, turn(plan, wording, AskSheets.of(plan, wording, language)))
            }
            is DialogueStep.CutPicker -> {
                val sheet = AskSheets.cuts(step.suggestion, case.request, answer.state, AffordEngine(rules), language)
                val plan = AskPlan(AskSpec(AskId.A14, AskKind.FORM, AskReason.CUTS_OPEN, listOf(FactId.CUTS_OPEN)))
                DialogueNext.Ask(plan, TurnAction.Ask(KIND_CUTS, CUT_TITLE.of(language), emptyList(), "", emptyList(), sheet))
            }
            is DialogueStep.Wishlist, is DialogueStep.Report -> DialogueNext.Report(case)
        }
    }

    /** The reply to [plan], read and applied. [reply] is what the chat sent: a tapped id, a card string, or the person's words. */
    fun resolve(
        case: AffordCase,
        plan: AskPlan,
        reply: String,
        today: LocalDate,
        language: Language,
    ): Resolved {
        val updates = CaseUpdates(rulesSource.rules())
        // The cut picker shares A14's id with its yes/no question; it is the form kind, and "skip" there means no cuts.
        if (plan.id == AskId.A14 && plan.spec.kind == AskKind.FORM) {
            return Resolved.Next(updates.withCuts(case, AffordReplies.cuts(reply).orEmpty()))
        }
        val answer = AffordReplies.parse(plan, reply, today, language) ?: return Resolved.NotAnAnswer
        return when (val applied = updates.apply(case, plan, answer, today)) {
            is Applied.Next -> Resolved.Next(applied.case)
            // The ask is raised again: it did not count as used, so the case is not advanced.
            is Applied.Reask -> Resolved.Reask(plan, applied.problems)
        }
    }

    /** "Skip" on a card: the safer value, an assumption, one grade lower (§7.5). */
    fun skip(
        case: AffordCase,
        plan: AskPlan,
        today: LocalDate,
    ): AffordCase = (CaseUpdates(rulesSource.rules()).apply(case, plan, AskAnswer.Skipped, today) as Applied.Next).case

    /** The same ask again with a line saying what did not fit (the likely fix is the form's own prefill). */
    suspend fun reask(
        plan: AskPlan,
        problems: List<Inconsistency>,
        language: Language,
    ): TurnAction.Ask {
        val wording = AskTemplates.of(plan, language)
        val note = REASK.of(language)
        return turn(plan, wording.copy(question = "$note ${wording.question}"), AskSheets.of(plan, wording, language), problems)
    }

    private fun turn(
        plan: AskPlan,
        ask: ComposedAsk,
        sheet: AskSheet,
        problems: List<Inconsistency> = emptyList(),
    ): TurnAction.Ask {
        val kind = kindOf(plan)
        return TurnAction.Ask(
            kind = kind,
            text = ask.question,
            options = ask.options.map { TurnAskOption(it.label, it.id, null) },
            whyUserOnly = ask.reason,
            lookedAt = problems.map { it::class.simpleName.orEmpty() },
            sheet = sheet,
        )
    }

    private fun kindOf(plan: AskPlan): String =
        when {
            plan.fields.isNotEmpty() -> KIND_FORM
            plan.rows.isNotEmpty() -> KIND_FACTS
            plan.candidates.isNotEmpty() -> if (plan.multiAllowed) KIND_MULTI else KIND_CHOICE
            else ->
                when (plan.other) {
                    InputKind.AMOUNT -> "afford_amount"
                    InputKind.DATE -> "afford_date"
                    InputKind.DAY -> "afford_day"
                    InputKind.PERCENT -> "afford_percent"
                    InputKind.NUMBER -> "afford_number"
                    else -> KIND_CHOICE
                }
        }

    /** The composed wording when it passes the validator (one retry), else the fixed template (§7.4). */
    private suspend fun worded(
        plan: AskPlan,
        language: Language,
        requestId: String,
        trace: RunTrace,
        topic: String,
        offline: Boolean,
    ): ComposedAsk {
        val template = AskTemplates.of(plan, language)
        // The manual sheet is zero cloud (AF17): the fixed template, no composer call.
        if (offline) return template
        // Typed-only asks and cards of values carry nothing a model can improve beyond their question line; they still go through the same call.
        repeat(ATTEMPTS) {
            when (val result = composer.compose(listOf(plan), AskComposeContext(requestId, language, trace), topic)) {
                is AskComposed.Unavailable -> return template
                is AskComposed.Asks -> {
                    val ask = result.asks.firstOrNull()
                    if (ask != null && AskValidator.check(plan, ask) == AskVerdict.Valid) return ask
                }
            }
        }
        trace.begin(StepName.CHECK, Where.PHONE, "AskValidator.check").finish("fixed template used")
        return template
    }

    /** The request in words with no figures and no names of the user's: only the kind of thing and the way of paying (§9). */
    private fun topic(case: AffordCase): String {
        val r = case.request
        val kind = r.itemKind.name.lowercase().replace('_', ' ')
        val emi = if (r.offers.isNotEmpty()) " on EMI" else ""
        return "user asked whether they can afford ${if (kind == "unknown") r.type.name.lowercase().replace('_', ' ') else kind}$emi"
    }

    private companion object {
        const val ATTEMPTS = 2
        const val KIND_CHOICE = "afford_choice"
        const val KIND_MULTI = "afford_multi"
        const val KIND_FACTS = "afford_facts"
        const val KIND_FORM = "afford_form"
        const val KIND_CUTS = "afford_cuts"
        val REASK = Words("That doesn't fit together.", "Ye aapas mein mel nahi khaata.", "ये आपस में मेल नहीं खाता।")
        val CUT_TITLE = Words("Which spending can you cut?", "Kaun sa kharcha kam kar sakte hain?", "कौन सा खर्च कम कर सकते हैं?")
    }
}
