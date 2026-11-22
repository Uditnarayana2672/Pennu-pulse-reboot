package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.DeleteKind
import app.pennypulse.domain.ai.EditField
import app.pennypulse.domain.ai.EntryTarget
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.EntryValues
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
    private val entries: EntryDesk,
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
            is SegmentFields.Edit -> edit(task, f, trace, state)
            is SegmentFields.Delete -> delete(task, f, trace, state)
            SegmentFields.None -> if (task.intent == Intent.UNDO) undo(task, trace, state) else next.run(task, trace, state)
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

    // ------------------------------------------------------------------ edit, delete, undo (AI-U07, R16)

    /** Which saved entry a part means: the one named, the last saved, or the only search hit. Null with a reply already given when it is none or many. */
    private suspend fun target(
        t: EntryTarget,
        task: ChatTask,
        trace: RunTrace,
        state: ConversationState,
    ): String? {
        val language = task.input.language
        val id = when (t) {
            is EntryTarget.Recent -> t.id
            EntryTarget.Last -> state.lastSaved.lastOrNull() ?: task.input.recentEntries.firstOrNull()?.id
            is EntryTarget.Search -> {
                val found = entries.search(t.words.joinToString(" ") { task.input.words[it].text })
                if (found.size > 1) return null.also { trace.emit(HarnessEvent.Replied(texts.entryMany(language))) }
                found.singleOrNull()
            }
        }
        return id ?: null.also { trace.emit(HarnessEvent.Replied(texts.entryNotFound(language))) }
    }

    private suspend fun edit(
        task: ChatTask,
        f: SegmentFields.Edit,
        trace: RunTrace,
        state: ConversationState,
    ) {
        val language = task.input.language
        val id = target(f.target, task, trace, state) ?: return
        val before = entries.load(id) ?: return trace.emit(HarnessEvent.Replied(texts.entryNotFound(language)))
        val after = changed(before, f, task.input) ?: return trace.emit(HarnessEvent.Replied(texts.settingCantChange(language)))
        if (after == before) return trace.emit(HarnessEvent.Replied(texts.entrySame(language)))
        val step = trace.begin(StepName.PROPOSE, Where.PHONE, "ProposalIntake.propose(edit_transaction)")
        val into = state.openBatchId
        val row = Proposal.EditEntry(ids.newId(), id, before, after, words = task.words.joinToString(" ") { task.input.words[it].text })
        val batches = desk.propose(task.input.text, listOf(row), into)
        if (batches.isEmpty()) return step.fail("no rows")
        state.openBatchId = batches.last()
        trace.emit(HarnessEvent.Proposed(batches, 1, joined = into != null && into in batches))
        step.finish("1 edit row in the form (old → new) · nothing changed yet")
    }

    /** The entry with the one field the person named changed; a value is always a candidate or option the phone supplied (S7-C6). */
    private fun changed(
        before: EntryValues,
        f: SegmentFields.Edit,
        input: PreparedInput,
    ): EntryValues? =
        when (f.field) {
            EditField.AMOUNT -> input.amounts.firstOrNull { it.id == f.value }?.let { before.copy(amount = it.value) }
            EditField.CATEGORY -> f.value?.let { before.copy(categoryId = it) }
            EditField.ACCOUNT -> f.value?.let { before.copy(accountId = it) }
            EditField.DATE -> input.dates.firstOrNull { it.id == f.value }?.let { before.copy(date = it.value) }
            EditField.NOTE -> f.noteWords.joinToString(" ") { input.words[it].text }.ifBlank { null }?.let { before.copy(note = it) }
        }

    /** Every delete ends in a dialog (D, LLD 21 §7.1): this only raises it. */
    private suspend fun delete(
        task: ChatTask,
        f: SegmentFields.Delete,
        trace: RunTrace,
        state: ConversationState,
    ) {
        when (f.kind) {
            DeleteKind.ENTRY -> confirmDelete(task, f.target, trace, state)
            // A category, an account or a limit is not deleted from chat yet: its own screen does it, with its own confirm.
            DeleteKind.CATEGORY -> openScreen(task.input, "categories", trace)
            DeleteKind.ACCOUNT -> openScreen(task.input, "accounts", trace)
            DeleteKind.LIMIT -> openScreen(task.input, "budget", trace)
        }
    }

    private suspend fun confirmDelete(
        task: ChatTask,
        t: EntryTarget,
        trace: RunTrace,
        state: ConversationState,
    ) {
        val id = target(t, task, trace, state) ?: return
        val entry = entries.load(id) ?: return trace.emit(HarnessEvent.Replied(texts.entryNotFound(task.input.language)))
        val step = trace.begin(StepName.RUN, Where.PHONE, "delete_transaction · confirm first")
        trace.emit(HarnessEvent.ConfirmDelete(id, entry))
        step.finish("waiting for the person's yes · nothing deleted")
    }

    /** "undo that": inside five seconds of a save the batch is taken back (it was just confirmed); later it becomes a delete with a dialog (R16). */
    private suspend fun undo(
        task: ChatTask,
        trace: RunTrace,
        state: ConversationState,
    ) {
        val language = task.input.language
        val batch = state.lastSavedBatchId
        val at = state.lastSavedAt
        val fresh = batch != null && at != null && java.time.Duration.between(at, state.now()) <= ConversationState.UNDO_WINDOW
        if (batch != null && fresh) {
            val step = trace.begin(StepName.RUN, Where.PHONE, "undo_last_batch")
            when (entries.undoBatch(batch)) {
                is PennyResult.Ok -> {
                    state.lastSaved = emptyList()
                    state.lastSavedBatchId = null
                    step.finish("batch taken back")
                    trace.emit(HarnessEvent.Replied(texts.entriesUndone(language)))
                }
                is PennyResult.Err -> {
                    step.fail("could not take it back")
                    trace.emit(HarnessEvent.Replied(texts.settingCantChange(language)))
                }
            }
            return
        }
        val last = state.lastSaved.lastOrNull() ?: return trace.emit(HarnessEvent.Replied(texts.undoNothing(language)))
        confirmDelete(task, EntryTarget.Recent(last), trace, state)
    }
}
