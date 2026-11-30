package app.pennypulse.core.actions.review

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.behaviour.ConfirmLabelAction
import app.pennypulse.core.actions.behaviour.ConfirmLinkAction
import app.pennypulse.core.actions.behaviour.DismissFindingAction
import app.pennypulse.core.actions.behaviour.SetSpendPreferenceAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.EditTransactionInput
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.settings.ChatSettings
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.ChoiceProposal
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.review.ProposalValidator
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import kotlinx.coroutines.flow.Flow

/**
 * What a confirmed batch saved: for the toast "Saved 3 · ₹1,500" with Undo. [inRecords]: an entry was added or changed, so there is
 * something new to see in Records.
 */
data class SavedBatch(val batchId: String, val count: Int, val total: Money, val undoable: Boolean = true, val inRecords: Boolean = true)

/**
 * The review list's use cases (LLD 07 §1, §4, §5): edit or remove a row, then confirm, discard or undo the whole batch. Every save
 * goes through the [ActionExecutor] with the proposal as the confirmation, so the policy, the gate and the actions' own rules all
 * apply. A batch saves in ONE transaction: new categories first, then the entries; any refusal rolls all of it back.
 */
class ProposalService(
    private val store: ProposalStore,
    private val validator: ProposalValidator,
    private val executor: ActionExecutor,
    private val atomic: AtomicWrites,
    private val marks: ReviewMarks,
    private val learned: LearnedPreferences,
    private val icons: IconCatalogRepository,
    /** Saves the confirm-card rows of settings by chat (P13 part G); without it such a row cannot be saved. */
    private val settings: ChatSettings? = null,
    /** Saves the setup rows of settings by chat (categories, limits, copy last month, accounts); without it such rows cannot be saved. */
    private val setup: ChatSetup? = null,
    /** Told each choice row after its batch has saved, for the internal build's counts. */
    private val savedChoice: (ChoiceProposal) -> Unit = {},
) {
    private val categoryMaker = CategoryMaker(executor, icons)

    /** Open batches, oldest first: what the voice result form, the chat thread and (later) the SMS inbox show. */
    fun observeOpen(): Flow<List<ProposalBatch>> = store.observeOpen()

    fun observe(batchId: String): Flow<ProposalBatch?> = store.observe(batchId)

    /**
     * Replaces one row with the user's edit; the batch is checked again. For a [Proposal.Log] the fields that changed count as edited
     * by hand (they become learned preferences on Save) and lose their flags. A row cannot change its kind.
     */
    suspend fun edit(
        batchId: String,
        proposal: Proposal,
    ): PennyResult<Unit> {
        val batch = openBatch(batchId) ?: return PennyResult.Err(PennyError.NotFound)
        val old = batch.proposals.firstOrNull { it.id == proposal.id } ?: return PennyResult.Err(PennyError.NotFound)
        if (old::class != proposal::class) return PennyResult.Err(PennyError.Conflict(KIND_CHANGED))
        val updated = if (old is Proposal.Log && proposal is Proposal.Log) handEdited(old, proposal) else proposal
        store.replaceProposals(batchId, validator.validate(batch.proposals.map { if (it.id == proposal.id) updated else it }))
        return PennyResult.Ok(Unit)
    }

    private fun handEdited(
        old: Proposal.Log,
        entry: Proposal.Log,
    ): Proposal.Log {
        val changed = buildSet {
            if (entry.amount != old.amount) add(EntryField.AMOUNT)
            if (entry.categoryId != old.categoryId || entry.newCategoryName != old.newCategoryName) add(EntryField.CATEGORY)
            if (entry.accountId != old.accountId) add(EntryField.ACCOUNT)
            if (entry.date != old.date) add(EntryField.DATE)
        }
        return entry.copy(edited = old.edited + changed, flags = old.flags - changed)
    }

    /** Removes one row; removing the last one discards the batch. */
    suspend fun remove(
        batchId: String,
        entryId: String,
    ): PennyResult<Unit> {
        val batch = openBatch(batchId) ?: return PennyResult.Err(PennyError.NotFound)
        val rest = batch.proposals.filterNot { it.id == entryId }
        if (rest.isEmpty()) store.delete(batchId) else store.replaceProposals(batchId, validator.validate(rest))
        return PennyResult.Ok(Unit)
    }

    /** Closes an unsaved form of a reopened chat (LLD 22 §10.5). The row stays so the chat can say so; the transcript is cleared. */
    suspend fun expire(batchId: String) {
        if (openBatch(batchId) != null) store.close(batchId, BatchStatus.EXPIRED)
    }

    /** Discard or close: nothing is saved and the batch, transcript included, is deleted at once (LLD 07 §1, FC-50). */
    suspend fun discard(batchId: String) = store.delete(batchId)

    /**
     * Save N (LLD 07 §4): re-validate every row (data may have changed, FC-46); if a row that was ready is no longer, the form shows
     * why and nothing is saved. Otherwise the complete rows save in one transaction; incomplete rows are left out. Confirming a
     * batch that is already saved answers with nothing saved twice. Only [Proposal.Log] rows can be saved so far: a batch with a ready
     * row of another kind is refused whole until writes by chat exist (P13 part G).
     */
    suspend fun confirm(batchId: String): PennyResult<SavedBatch> {
        val batch = store.get(batchId) ?: return PennyResult.Err(PennyError.NotFound)
        if (batch.status == BatchStatus.CONFIRMED) return PennyResult.Ok(SavedBatch(batchId, 0, Money.ZERO))
        if (batch.status != BatchStatus.OPEN) return PennyResult.Err(PennyError.Conflict(BATCH_CLOSED))
        val checked = validator.validate(batch.proposals)
        val wasReady = batch.proposals.filter { it.isComplete }.map { it.id }.toSet()
        val readyRows = checked.filter { it.isComplete }
        if (readyRows.isEmpty() || readyRows.map { it.id }.toSet() != wasReady) {
            store.replaceProposals(batchId, checked)
            return PennyResult.Err(PennyError.Validation(mapOf(FIELD to CHANGED)))
        }
        val ready = readyRows.filterIsInstance<Proposal.Log>()
        val changes = readyRows.filterIsInstance<Proposal.SettingChange>()
        val edits = readyRows.filterIsInstance<Proposal.EditEntry>()
        val choices = readyRows.filterIsInstance<ChoiceProposal>()
        val setupRows = readyRows.filter {
            it is Proposal.CreateCategory ||
                it is Proposal.SetLimit ||
                it is Proposal.CopyBudgets ||
                it is Proposal.CreateAccount
        }
        if (!canSave(
                readyRows.size,
                ready.size,
                changes.size + edits.size + choices.size,
                setupRows.size,
                changes.isNotEmpty(),
            )
        ) {
            return PennyResult.Err(PennyError.NotAllowed(KIND_NOT_SAVABLE))
        }
        val ctxFor = { id: String -> ActionContext(ProposalIntake.channelOf(batch.origin), locked = false, confirmedBy = Confirmation.Proposal(id)) }
        val saved = executor.trackWrite {
            atomic.run {
                val setupSaved = setup?.takeIf { setupRows.isNotEmpty() }?.save(setupRows, ctxFor) ?: PennyResult.Ok(Unit)
                if (setupSaved is PennyResult.Err) return@run setupSaved
                val logsSaved = saveRows(ready, ctxFor)
                if (logsSaved is PennyResult.Err) return@run logsSaved
                val chosen = saveChoices(choices, ctxFor)
                if (chosen is PennyResult.Err) return@run chosen
                val settingsSaved = saveSettings(changes)
                if (settingsSaved is PennyResult.Err) settingsSaved else saveEdits(edits, ctxFor)
            }
        }
        if (saved is PennyResult.Err) {
            store.replaceProposals(batchId, checked)
            return saved
        }
        store.replaceProposals(batchId, checked)
        store.close(batchId, BatchStatus.CONFIRMED)
        learn(ready)
        choices.forEach(savedChoice)
        return PennyResult.Ok(
            SavedBatch(
                batchId,
                ready.size + changes.size + edits.size + setupRows.size + choices.size,
                Money(ready.sumOf { it.amount!!.minor }),
                undoable =
                readyRows.size == ready.size,
                inRecords = ready.isNotEmpty() || edits.isNotEmpty(),
            ),
        )
    }

    /** Undo within the toast's 5 seconds (LLD 07 §4): the whole batch is soft-deleted in one transaction. */
    suspend fun undo(batchId: String): PennyResult<Unit> {
        val batch = store.get(batchId) ?: return PennyResult.Err(PennyError.NotFound)
        if (batch.status != BatchStatus.CONFIRMED) return PennyResult.Err(PennyError.Conflict(BATCH_CLOSED))
        // Only logged entries can be taken back: an edit, a setting or a setup row would be left as it is while the toast said it was undone.
        if (batch.proposals.any { it !is Proposal.Log }) return PennyResult.Err(PennyError.Conflict(NOT_UNDOABLE))
        val result = executor.trackWrite {
            atomic.run {
                for (entry in batch.logs.filter { it.isComplete }) {
                    val ctx = ActionContext(ProposalIntake.channelOf(batch.origin), locked = false, confirmedBy = Confirmation.Proposal(entry.id))
                    val deleted = executor.execute(DeleteTransactionAction.NAME, entry.id, ctx)
                    if (deleted is PennyResult.Err && deleted.error != PennyError.NotFound) return@run deleted
                }
                PennyResult.Ok(Unit)
            }
        }
        if (result is PennyResult.Ok) store.close(batchId, BatchStatus.UNDONE)
        return result
    }

    private suspend fun saveRows(
        rows: List<Proposal.Log>,
        ctxFor: (String) -> ActionContext,
    ): PennyResult<Unit> {
        val created = mutableMapOf<String, String>()
        val newNames = rows.mapNotNull { row -> row.newCategoryName?.let { categoryKey(row.mode, it) to (it to row) } }.toMap()
        for ((key, named) in newNames) {
            when (val id = createCategory(named.first, named.second.mode, ctxFor(named.second.id))) {
                is PennyResult.Ok -> created[key] = id.value
                is PennyResult.Err -> return id
            }
        }
        for (row in rows) {
            val categoryId = row.categoryId ?: created.getValue(categoryKey(row.mode, row.newCategoryName!!))
            val draft = TransactionDraft(
                id = row.id,
                mode = row.mode,
                amount = row.amount!!,
                categoryId = categoryId,
                accountId = row.accountId,
                date = row.date,
                note = row.note,
                editedBeforeSave = row.edited.isNotEmpty(),
                time = row.time,
                daypart = row.daypart,
            )
            val result = executor.execute(LogTransactionAction.NAME, draft, ctxFor(row.id))
            if (result is PennyResult.Err) return result
            reasonFor(row)?.let { marks.mark(row.id, it) }
        }
        return PennyResult.Ok(Unit)
    }

    /** Every ready row is of a kind this service can save, and the engine for each kind that is present exists. */
    private fun canSave(
        rows: Int,
        logs: Int,
        others: Int,
        setupRows: Int,
        hasSettings: Boolean,
    ): Boolean = rows == logs + others + setupRows && (!hasSettings || settings != null) && (setupRows == 0 || setup != null)

    /** Each edit row changes its saved entry through `edit_transaction` with the row as the confirmation (AI-U07); the first refusal stops the batch. */
    private suspend fun saveEdits(
        rows: List<Proposal.EditEntry>,
        ctxFor: (String) -> ActionContext,
    ): PennyResult<Unit> {
        for (row in rows) {
            val a = row.after
            val input = EditTransactionInput(row.txnId, TxnEdit(a.amount, a.categoryId, a.date, a.note, a.accountId))
            val saved = executor.execute(EditTransactionAction.NAME, input, ctxFor(row.id))
            if (saved is PennyResult.Err) return saved
        }
        return PennyResult.Ok(Unit)
    }

    /** Each choice row saves through its action with the row as the confirmation; the first refusal stops the batch. */
    private suspend fun saveChoices(rows: List<ChoiceProposal>, ctxFor: (String) -> ActionContext): PennyResult<Unit> {
        for (row in rows) {
            val saved = when (row) {
                is ChoiceProposal.Preference -> executor.execute(SetSpendPreferenceAction.NAME, row.preference, ctxFor(row.id))
                is ChoiceProposal.Label -> executor.execute(ConfirmLabelAction.NAME, row.label, ctxFor(row.id))
                is ChoiceProposal.Link -> executor.execute(ConfirmLinkAction.NAME, row.link, ctxFor(row.id))
                is ChoiceProposal.Dismiss -> executor.execute(DismissFindingAction.NAME, row.signature, ctxFor(row.id))
            }
            if (saved is PennyResult.Err) return saved
        }
        return PennyResult.Ok(Unit)
    }

    /** Each confirm-card setting runs through its action with the card as the confirmation; the first refusal stops the batch. */
    private suspend fun saveSettings(rows: List<Proposal.SettingChange>): PennyResult<Unit> {
        val chatSettings = settings ?: return PennyResult.Ok(Unit)
        for (row in rows) {
            val write = chatSettings.write(row.key, row.value) ?: return PennyResult.Err(PennyError.Validation(mapOf(FIELD to SETTING_UNKNOWN)))
            val saved = chatSettings.save(write, row.id)
            if (saved is PennyResult.Err) return saved
        }
        return PennyResult.Ok(Unit)
    }

    private suspend fun createCategory(
        name: String,
        mode: AddMode,
        ctx: ActionContext,
    ): PennyResult<String> = categoryMaker.make(name, mode, ctx)

    /** A guessed category the user left as it was, or a possible duplicate, still deserves a look in Records (LLD 07 §6). */
    private fun reasonFor(row: Proposal.Log): ReviewReason? =
        when {
            row.possibleDuplicate -> ReviewReason.POSSIBLE_DUPLICATE
            row.flags[EntryField.CATEGORY] == FieldFlag.GUESSED && EntryField.CATEGORY !in row.edited -> ReviewReason.CATEGORY_GUESSED
            else -> null
        }

    /** Only fields the user changed by hand become preferences (PP-D44); model guesses never do. */
    private suspend fun learn(rows: List<Proposal.Log>) {
        for (row in rows) {
            val words = words(row.words)
            if (words.isEmpty()) continue
            if (EntryField.CATEGORY in row.edited) row.categoryId?.let { id -> words.forEach { learned.record(PreferenceKind.WORD_TO_CATEGORY, it, id) } }
            if (EntryField.ACCOUNT in row.edited) row.accountId?.let { id -> words.forEach { learned.record(PreferenceKind.WORD_TO_ACCOUNT, it, id) } }
        }
    }

    private fun categoryKey(
        mode: AddMode,
        name: String,
    ) = mode.name + "|" + name.lowercase()

    private suspend fun openBatch(batchId: String): ProposalBatch? = store.get(batchId)?.takeIf { it.status == BatchStatus.OPEN }

    companion object {
        const val FIELD = "review"
        const val CHANGED = "review_changed"
        const val BATCH_CLOSED = "batch_closed"
        const val KIND_CHANGED = "review_kind_changed"
        const val NOT_UNDOABLE = "review_not_undoable"
        const val KIND_NOT_SAVABLE = "review_kind_not_savable"
        const val SETTING_UNKNOWN = "review_setting_unknown"
        private const val MIN_WORD = 3

        /** Lower-case words of any script with no digits, at least three letters: "Rapido 120" gives "rapido". */
        fun words(text: String?): Set<String> =
            text.orEmpty().lowercase().split(Regex("[^\\p{L}\\p{M}]+")).filter { it.length >= MIN_WORD }.toSet()
    }
}
