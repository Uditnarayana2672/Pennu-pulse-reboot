package app.pennypulse.core.ai.harness

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.behaviour.DismissFindingAction
import app.pennypulse.core.actions.behaviour.SetSpendPreferenceAction
import app.pennypulse.core.ai.afford.AffordSession
import app.pennypulse.core.ai.afford.FactProposals
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.playbook.ShownPattern
import app.pennypulse.core.ai.playbook.SpendSession
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.LinkRejection
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.behaviour.SpendChoiceData
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.SpendPreference
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ChoiceProposal
import app.pennypulse.domain.review.Proposal

/** An answer to "should I treat them as something you could reduce?": [periodId] null carries into later periods. */
data class SpendAnswer(val value: PreferenceValue, val periodId: String?)

/**
 * The chat's side of the user's spending choices (P17 part G). A tapped answer to Penny's question saves at once, through the action
 * with that tap as the confirmation; everything typed becomes a review row the user saves.
 */
class SpendChoiceDesk(
    private val executor: ActionExecutor,
    private val store: SpendChoiceStore,
    private val desk: ProposalDesk,
    private val newId: () -> String,
) {
    suspend fun save(signature: String, answer: SpendAnswer, questionId: String): Boolean {
        val preference = SpendPreference(PreferenceTarget.PATTERN, signature, answer.value, answer.periodId)
        val context = ActionContext(Channel.CHAT, locked = false, confirmedBy = Confirmation.Proposal(questionId))
        return executor.execute(SetSpendPreferenceAction.NAME, preference, context) is PennyResult.Ok
    }

    /** "I took the EMI" (LLD 24 N33): the Debt form, pre-filled from the offer the answer chose, as a row to check and save. */
    suspend fun proposeEmi(session: AffordSession, language: Language, said: String, into: String?, trace: RunTrace): String? =
        FactProposals.tookEmi(session, language) { newId() }?.let { propose(it, said, into, trace) }

    /** Remembers only that the name was asked, so it is asked once per habit. */
    suspend fun askedName(signature: String) = store.dismiss(SpendChoiceData.LABEL_ASKED + signature)

    suspend fun proposeLink(chip: ChipAction.ConfirmLink, said: String, into: String?, trace: RunTrace): String? =
        propose(ChoiceProposal.Link(newId(), chip.link, chip.title, said), said, into, trace)

    /** A "no" saves at once (part H answer 3), with the tap as the confirmation. */
    suspend fun reject(chip: ChipAction.RejectLink): Boolean {
        val context = ActionContext(Channel.CHAT, locked = false, confirmedBy = Confirmation.Dialog)
        val signature = LinkRejection.signature(chip.fromId, chip.toId)
        val saved = executor.execute(DismissFindingAction.NAME, signature, context) is PennyResult.Ok
        if (saved) AgentMetrics.record("dismissed.repayment_candidate")
        return saved
    }

    suspend fun proposeName(pattern: ShownPattern, label: String, transcript: String, language: Language, trace: RunTrace) {
        propose(nameRow(pattern, label, language, transcript), transcript, null, trace)
    }

    /** The review row for [command], or null when the last answer showed nothing it could mean. */
    fun row(command: SpendChoiceCommand, session: SpendSession, categories: List<CategoryOption>, language: Language, words: String): Proposal? =
        when (command) {
            is SpendChoiceCommand.Hide -> SpendChoiceCommand.find(command.subject, session.shown)?.let {
                ChoiceProposal.Dismiss(newId(), it.signature, SpendChoiceTexts.hideRow(it.name, language), words, it.detector)
            }
            is SpendChoiceCommand.Keep -> preference(command.subject, PreferenceValue.Protect, command.thisPeriod, session, categories, language, words)
            is SpendChoiceCommand.Flexible ->
                preference(command.subject, PreferenceValue.Flexibility(FLEXIBLE), command.thisPeriod, session, categories, language, words)
            is SpendChoiceCommand.Name -> {
                val kind = if (command.occasion) LabelKind.OCCASION else LabelKind.PATTERN
                session.shown.firstOrNull { it.kind == kind }?.let { nameRow(it, command.name, language, words) }
            }
        }

    /** The row goes into the same review form as every other write by chat. Returns the batch it joined. */
    suspend fun propose(row: Proposal, transcript: String, into: String?, trace: RunTrace): String? {
        val step = trace.begin(StepName.PROPOSE, Where.PHONE, "ProposalIntake.propose(choice)")
        val ids = desk.propose(transcript, listOf(row), into)
        if (ids.isEmpty()) {
            step.fail("no rows")
            return null
        }
        trace.emit(HarnessEvent.Proposed(ids, 1, joined = into != null && into in ids))
        step.finish("1 row in the form · nothing saved yet")
        return ids.last()
    }

    private fun nameRow(pattern: ShownPattern, label: String, language: Language, words: String) = ChoiceProposal.Label(
        newId(),
        BehaviourLabel(pattern.signature, pattern.kind, label),
        SpendChoiceTexts.nameRow(pattern.name, label, language),
        words,
    )

    /** A category named outright is about the category; "it" or a habit's own words are about the habit. */
    private fun preference(
        subject: String?,
        value: PreferenceValue,
        thisPeriod: Boolean,
        session: SpendSession,
        categories: List<CategoryOption>,
        language: Language,
        words: String,
    ): Proposal? {
        val periodId = if (thisPeriod) session.periodId ?: return null else null
        val habits = session.shown.filter { it.kind == LabelKind.PATTERN }
        val category = subject?.let { named -> categories.firstOrNull { !it.income && !it.archived && it.name.equals(named, true) } }
        val habit = if (category == null) SpendChoiceCommand.find(subject, habits) else null
        val only = session.frame.categoryIds.singleOrNull()?.takeIf { subject == null }?.let { id -> categories.firstOrNull { it.id == id } }
        val target = when {
            category != null -> Triple(PreferenceTarget.CATEGORY, category.id, category.name)
            habit != null -> Triple(PreferenceTarget.PATTERN, habit.signature, habit.name)
            only != null -> Triple(PreferenceTarget.CATEGORY, only.id, only.name)
            else -> return null
        }
        return ChoiceProposal.Preference(
            newId(),
            SpendPreference(target.first, target.second, value, periodId),
            SpendChoiceTexts.preferenceRow(target.third, value, thisPeriod, language),
            words,
        )
    }

    private companion object {
        /** "Usually flexible" (part G answer 1). */
        const val FLEXIBLE = 4
    }
}
