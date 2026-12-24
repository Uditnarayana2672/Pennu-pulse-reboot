package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.ReviewFacts
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import app.pennypulse.domain.sms.SmsLedger
import java.time.Clock
import java.time.LocalDate

/**
 * Marks an entry just saved that deserves another look: one like it is already there (same day, amount and category), or its category
 * was guessed. It stays saved and shows under Records → To review, however it was logged (Udit, 22 Dec 2026). The same thing on other
 * days ("chai 20" every morning) is normal.
 */
class SaveReview(
    private val facts: ReviewFacts,
    private val marks: ReviewMarks,
    private val writes: AtomicWrites,
    private val clock: Clock,
    private val messages: SmsLedger? = null,
) {
    /** [save] and the mark are one transaction, so a refused save never leaves a mark. */
    suspend fun saving(
        draft: TransactionDraft,
        save: suspend () -> PennyResult<SaveSummary>,
    ): PennyResult<SaveSummary> {
        if (draft.mode == AddMode.TRANSFER) return save()
        return writes.run {
            val reason = reason(draft)
            save().also { if (reason != null && it is PennyResult.Ok && !it.value.duplicate) marks.mark(draft.id, reason) }
        }
    }

    /**
     * A bank message is never its own double (its reference stops that), so it is compared only with entries made another way; those
     * are in turn compared with what messages logged, whatever the category.
     */
    private suspend fun reason(draft: TransactionDraft): ReviewReason? {
        val day = draft.date ?: LocalDate.now(clock)
        if (draft.origin == EntryOrigin.SMS) {
            if (messages?.writtenDown(draft.amount, day) == true) return ReviewReason.POSSIBLE_DUPLICATE
            return ReviewReason.SMS_AUTO_ASSIGNED.takeIf { draft.categoryGuessed }
        }
        val similar = facts.similarSince(draft.amount, draft.categoryId, day) || messages?.fromMessage(draft.amount, day) == true
        return if (similar) ReviewReason.POSSIBLE_DUPLICATE else ReviewReason.CATEGORY_GUESSED.takeIf { draft.categoryGuessed }
    }
}

/**
 * `log_transaction` (LLD 04 §5): an expense, an income or, with mode TRANSFER, a transfer. Lock-safe, because quick-add works on the
 * lock screen. The draft's id makes it idempotent (C-30). Account names are CORE; everything else in the summary is PUBLIC.
 */
class LogTransactionAction(private val writer: TransactionWriter, private val review: SaveReview? = null) : Action<TransactionDraft, SaveSummary> {
    override val spec =
        ActionSpec(
            name = NAME,
            kind = ActionKind.WRITE,
            featureKey = FeatureKey.SCREENS_ALL,
            lockSafe = true,
            outputFields =
            listOf(
                OutputField("mode", Sensitivity.PUBLIC),
                OutputField("amount", Sensitivity.PUBLIC),
                OutputField("category_name", Sensitivity.PUBLIC),
                OutputField("account_name", Sensitivity.CORE),
                OutputField("to_account_name", Sensitivity.CORE),
                OutputField("remaining", Sensitivity.PUBLIC),
                OutputField("streak", Sensitivity.PUBLIC),
                OutputField("duplicate", Sensitivity.PUBLIC),
            ),
        )

    override suspend fun run(
        input: TransactionDraft,
        ctx: ActionContext,
    ): PennyResult<SaveSummary> {
        val draft = input.copy(channel = ctx.channel)
        return review?.saving(draft) { writer.saveTransaction(draft) } ?: writer.saveTransaction(draft)
    }

    companion object {
        val NAME = ActionName("log_transaction")
    }
}

/** What `edit_transaction` takes: which transaction, and what it becomes. */
data class EditTransactionInput(val id: String, val edit: TxnEdit)

/** `edit_transaction` (LLD 04 §5): rewrites the row(s) of one transaction; a transfer's two legs change together (C-25). */
class EditTransactionAction(private val writer: TransactionWriter) : Action<EditTransactionInput, Unit> {
    override val spec =
        ActionSpec(NAME, ActionKind.WRITE, FeatureKey.SCREENS_ALL, lockSafe = false, outputFields = emptyList())

    override suspend fun run(
        input: EditTransactionInput,
        ctx: ActionContext,
    ): PennyResult<Unit> = writer.editTransaction(input.id, input.edit.copy(channel = ctx.channel))

    companion object {
        val NAME = ActionName("edit_transaction")
    }
}
