package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal

/**
 * Part G of the chat (LLD 21 §7.4, §8.8, §8.9, rule H9): what a setting, navigation or help part of a message does. Nothing here
 * reaches the database on its own: a setting that only quiets or restyles the app goes through the action layer with Undo, a setting
 * that touches the financial core becomes a confirm card in the review form, and anything that needs the system, a sign-in or is
 * account-level only opens its screen. Parts it does not know yet go to [next].
 */
class ChatTaskRunner(
    private val settings: SettingsDesk,
    private val desk: ProposalDesk,
    private val ids: IdGenerator,
    private val texts: Texts,
    private val next: ChatTasks = ChatTasks.NOT_YET,
) : ChatTasks {
    override suspend fun run(
        task: ChatTask,
        trace: RunTrace,
        state: ConversationState,
    ) {
        when (val f = task.fields) {
            is SegmentFields.Setting -> setting(task, f, trace, state)
            is SegmentFields.Navigate -> navigate(task, f, trace)
            is SegmentFields.Help -> help(task, f, trace)
            else -> next.run(task, trace, state)
        }
    }

    private suspend fun setting(
        task: ChatTask,
        f: SegmentFields.Setting,
        trace: RunTrace,
        state: ConversationState,
    ) {
        val language = task.input.language
        val def = RouteCatalog.setting(f.key) ?: return trace.emit(HarnessEvent.Replied(texts.settingCantChange(language)))
        when (def.how) {
            RouteCatalog.How.OPEN_SCREEN -> openScreen(task.input, def.key, trace)
            RouteCatalog.How.APPLY_WITH_UNDO -> {
                val value = valueOf(def, f, task.input) ?: return trace.emit(HarnessEvent.Replied(texts.settingCantChange(language)))
                val step = trace.begin(StepName.RUN, Where.PHONE, "set_preference(${f.key}=$value)")
                when (val r = settings.apply(f.key, value)) {
                    is PennyResult.Ok -> {
                        step.finish("applied · Undo is offered")
                        trace.emit(
                            HarnessEvent.Replied(
                                texts.settingApplied(language, f.key, value),
                                listOf(Chip(texts.undoLabel(language), ChipAction.UndoSetting(r.value))),
                            ),
                        )
                    }
                    is PennyResult.Err -> {
                        step.fail("not applied")
                        trace.emit(HarnessEvent.Replied(texts.settingCantChange(language)))
                    }
                }
            }
            RouteCatalog.How.CONFIRM_CARD -> {
                val value = valueOf(def, f, task.input)
                if (value == null || !settings.canWrite(f.key, value)) return trace.emit(HarnessEvent.Replied(texts.settingCantChange(language)))
                val step = trace.begin(StepName.PROPOSE, Where.PHONE, "ProposalIntake.propose(${f.key})")
                val into = state.openBatchId
                val row = Proposal.SettingChange(ids.newId(), f.key, value, words = task.words.joinToString(" ") { task.input.words[it].text })
                val batches = desk.propose(task.input.text, listOf(row), into)
                if (batches.isEmpty()) return step.fail("no rows")
                state.openBatchId = batches.last()
                trace.emit(HarnessEvent.Replied(texts.settingConfirm(language)))
                trace.emit(HarnessEvent.Proposed(batches, 1, joined = into != null && into in batches))
                step.finish("1 card in the form · nothing changed yet")
            }
        }
    }

    /** The value to write: a value id, a time as HH:mm, or an amount in minor units; null when it is none of the candidates. */
    private fun valueOf(
        def: RouteCatalog.Setting,
        f: SegmentFields.Setting,
        input: PreparedInput,
    ): String? =
        when {
            f.valueId in def.values -> f.valueId
            def.takes == RouteCatalog.Takes.TIME -> input.times.firstOrNull { it.id == f.valueId }?.value?.toString()
            def.takes == RouteCatalog.Takes.AMOUNT -> input.amounts.firstOrNull { it.id == f.valueId }?.value?.minor?.toString()
            else -> null
        }

    private suspend fun navigate(
        task: ChatTask,
        f: SegmentFields.Navigate,
        trace: RunTrace,
    ) = openScreen(task.input, f.screenId, trace, f.periodId, f.categoryId)

    private suspend fun openScreen(
        input: PreparedInput,
        screenId: String,
        trace: RunTrace,
        periodId: String? = null,
        categoryId: String? = null,
    ) {
        val step = trace.begin(StepName.RUN, Where.PHONE, "open_screen($screenId)")
        trace.emit(HarnessEvent.OpenScreen(screenId, periodId, categoryId))
        trace.emit(HarnessEvent.Replied(texts.opened(input.language, screenId)))
        step.finish("opened")
    }

    private suspend fun help(
        task: ChatTask,
        f: SegmentFields.Help,
        trace: RunTrace,
    ) {
        val language = task.input.language
        val text = texts.help(language, f.topicId) ?: return trace.emit(HarnessEvent.Replied(texts.settingCantChange(language)))
        val screen = ChatTexts.HELP_SCREEN[f.topicId]
        val chips = screen?.let { listOf(Chip(texts.openLabel(language, it), ChipAction.Open(it))) }.orEmpty()
        val step = trace.begin(StepName.RUN, Where.PHONE, "help_topic(${f.topicId})")
        trace.emit(HarnessEvent.Replied(text, chips))
        step.finish("help card")
    }
}
