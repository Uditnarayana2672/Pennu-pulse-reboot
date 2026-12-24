package app.pennypulse.core.actions.note

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.EditTransactionInput
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.budget.TxnPrefill
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.localmodel.NoteEntry
import app.pennypulse.domain.localmodel.NoteOpen
import app.pennypulse.domain.localmodel.NoteRead
import app.pennypulse.domain.localmodel.NoteReader
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.note.DayNotes
import app.pennypulse.domain.note.NoteItem
import app.pennypulse.domain.note.NoteLine
import app.pennypulse.domain.note.NoteLineDiff
import app.pennypulse.domain.note.NoteMatcher
import app.pennypulse.domain.note.NoteQuestion
import app.pennypulse.domain.note.NoteQuestionKind
import app.pennypulse.domain.note.NoteRecord
import app.pennypulse.domain.note.question
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.SuspiciousAmount
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What one reading of the note did. [erased] is the removed entries written out as note lines, for the toast's Undo. */
data class NoteSync(
    val logged: Int = 0,
    val changed: Int = 0,
    val removed: Int = 0,
    val erased: List<String> = emptyList(),
    val cloud: NoteCloudStop = NoteCloudStop.NONE,
    val failed: Boolean = false,
)

/** The person's answer to one question about a line. */
sealed interface NoteAnswer {
    data class Category(val categoryId: String) : NoteAnswer

    data class Amount(val amount: Money) : NoteAnswer

    data class Account(val accountId: String) : NoteAnswer

    /** Leave it: a doubted amount is right, or the line is not to be logged. */
    data object Dismiss : NoteAnswer
}

/**
 * Keeps a day's note and Records in step (Udit, 25 Dec 2026). Only the lines whose words changed are read again. What they now say is
 * matched to what they said before ([NoteMatcher]), so a correction changes the original entry and keeps its time, a new item is
 * logged, and an erased one is removed. Entries of unchanged lines are never touched, so edits made in Records stay.
 */
@Suppress("LongParameterList", "TooManyFunctions")
class SyncDayNote(
    private val notes: DayNotes,
    private val reader: NoteReader,
    private val actions: ActionExecutor,
    private val lookup: TransactionLookup,
    private val suspicious: SuspiciousAmount,
    private val writes: AtomicWrites,
    private val clock: Clock,
    private val newId: () -> String,
) {
    private val lock = Mutex()

    suspend fun sync(day: LocalDate): NoteSync = lock.withLock {
        if (day.isBefore(LocalDate.now(clock).minusDays(DayNotes.DAYS_KEPT))) return NoteSync()
        val note = notes.get(day)
        val diff = NoteLineDiff.of(note.lines, note.text)
        val changed = diff.changed
        if (changed.isEmpty() && diff.gone.isEmpty()) return NoteSync()
        val read = if (changed.isEmpty()) {
            NoteRead(emptyList(), emptyList())
        } else {
            (reader.read(changed.joinToString("\n"), day) as? PennyResult.Ok)?.value ?: return NoteSync(failed = true)
        }
        var result = NoteSync(cloud = read.cloud)
        val written = writes.run {
            broken = null
            result = apply(day, diff, read, result)
            broken ?: PennyResult.Ok(Unit)
        }
        if (written is PennyResult.Ok) result else NoteSync(failed = true)
    }

    /**
     * A write that broke part way (not one refused up front) has already spoiled the surrounding transaction, so nothing of this
     * reading is kept: the lines are read again next time.
     */
    private var broken: PennyResult.Err? = null

    private suspend fun <T> run(
        name: ActionName,
        input: Any,
        context: ActionContext = ActionContext.MANUAL,
    ): PennyResult<T> {
        val result = actions.run<T>(name, input, context)
        if (result is PennyResult.Err && result.error is PennyError.Unexpected) broken = result
        return result
    }

    private suspend fun apply(
        day: LocalDate,
        diff: NoteLineDiff,
        read: NoteRead,
        start: NoteSync,
    ): NoteSync {
        // The same words twice ("chai 10" on two lines) share the reader's answers between them.
        val times = diff.changed.groupingBy { it }.eachCount()
        val entries = read.entries.groupBy { it.line }.mapValues { (line, all) -> ArrayDeque(all.shares(times[line] ?: 1)) }
        val open = read.open.groupBy { it.line }.mapValues { (line, all) -> ArrayDeque(all.shares(times[line] ?: 1)) }

        data class Fresh(val line: Int, val entry: NoteEntry?, val open: NoteOpen?)

        val fresh = mutableListOf<Fresh>()
        diff.current.forEachIndexed { i, (text, kept) ->
            if (kept != null) return@forEachIndexed
            entries[text]?.removeFirstOrNull().orEmpty().forEach { fresh += Fresh(i, it, null) }
            open[text]?.removeFirstOrNull().orEmpty().forEach { fresh += Fresh(i, null, it) }
        }
        val old = diff.gone.flatMap { it.records }
        val matches = NoteMatcher.match(
            old,
            fresh.map {
                NoteItem(
                    it.entry?.note.orEmpty().ifEmpty { it.open?.item.orEmpty() },
                    it.entry?.amount ?: it.open?.amount,
                )
            },
        )

        val records = mutableMapOf<Int, MutableList<NoteRecord>>()
        val questions = mutableMapOf<Int, MutableList<NoteQuestion>>()
        var result = start
        fresh.forEachIndexed { i, f ->
            val before = matches.matched[i]
            val mine = records.getOrPut(f.line) { mutableListOf() }
            val asked = questions.getOrPut(f.line) { mutableListOf() }
            val entry = f.entry
            when {
                before != null -> {
                    // A half-retyped item keeps its entry as it was; a complete one brings its new words and amount.
                    val item = entry?.note ?: f.open?.item.orEmpty()
                    val amount = entry?.amount ?: f.open?.amount ?: before.amount
                    if (amount == before.amount && item == before.item && entry?.accountSaid != true) {
                        mine += before
                    } else if (change(before, amount, item, entry)) {
                        mine += NoteRecord(before.txnId, item, amount)
                        result = result.copy(changed = result.changed + 1)
                        if (amount != before.amount) doubt(before.txnId, item, amount, entry?.categoryId)?.let { asked += it }
                    }
                }
                entry != null -> {
                    val id = log(entry)
                    if (id != null) {
                        mine += NoteRecord(id, entry.note.orEmpty(), entry.amount)
                        result = result.copy(logged = result.logged + 1)
                        doubt(id, entry.note.orEmpty(), entry.amount, entry.categoryId)?.let { asked += it }
                    } else {
                        asked += NoteQuestion(NoteQuestionKind.UNREAD, entry.note.orEmpty(), entry.amount)
                    }
                }
                else -> f.open?.let { asked += NoteQuestion(it.gap.question(), it.item, it.amount, it.categoryId, it.mode) }
            }
        }
        val removed = remove(matches.removed)
        val lines = diff.current.mapIndexed { i, (text, kept) ->
            kept ?: NoteLine(
                text,
                records[i].orEmpty(),
                questions[i].orEmpty(),
                retry = read.cloud != NoteCloudStop.NONE && !questions[i].isNullOrEmpty(),
            )
        }
        notes.saveLines(day, lines)
        return result.copy(removed = removed, erased = matches.removed.map { asLine(it.item, it.amount) })
    }

    /** The entries of words that are gone. Returns how many went. */
    private suspend fun remove(records: List<NoteRecord>): Int =
        records.count { run<Unit>(DeleteTransactionAction.NAME, it.txnId, CONFIRMED) is PennyResult.Ok }

    /** One question answered: [question] on [line]. Returns false when it is no longer there. */
    suspend fun answer(
        day: LocalDate,
        line: String,
        question: NoteQuestion,
        answer: NoteAnswer,
    ): Boolean = lock.withLock {
        val note = notes.get(day)
        val at = note.lines.indexOfFirst { it.text == line && question in it.questions }
        if (at < 0) return false
        var done = false
        writes.run {
            val before = note.lines[at]
            val rest = before.questions - question
            val after = when (answer) {
                NoteAnswer.Dismiss -> before.copy(questions = rest)
                is NoteAnswer.Amount -> withAmount(day, before, rest, question, answer.amount)
                is NoteAnswer.Category -> logged(day, before, rest, question, categoryId = answer.categoryId, accountId = null)
                is NoteAnswer.Account -> logged(day, before, rest, question, categoryId = question.categoryId, accountId = answer.accountId)
            }
            if (after != null) {
                notes.saveLines(day, note.lines.mapIndexed { i, l -> if (i == at) after else l })
                done = true
            }
            PennyResult.Ok(Unit)
        }
        done
    }

    /** A price for a saved entry is a correction; for an unsaved one, the line is read again with it to find the category. */
    private suspend fun withAmount(
        day: LocalDate,
        line: NoteLine,
        rest: List<NoteQuestion>,
        question: NoteQuestion,
        amount: Money,
    ): NoteLine? {
        val id = question.txnId
        if (id != null) {
            val record = line.records.firstOrNull { it.txnId == id } ?: return line.copy(questions = rest)
            if (!change(record, amount, record.item, null)) return null
            return line.copy(records = line.records.map { if (it.txnId == id) it.copy(amount = amount) else it }, questions = rest)
        }
        val words = asLine(question.item, amount)
        val read = (reader.read(words, day) as? PennyResult.Ok)?.value
        val entry = read?.entries?.singleOrNull()?.copy(amount = amount)
        if (entry == null) {
            val categoryId = read?.open?.firstOrNull()?.categoryId
            return line.copy(questions = rest + NoteQuestion(NoteQuestionKind.CATEGORY, question.item, amount, categoryId, question.mode))
        }
        val logged = log(entry) ?: return null
        return line.copy(records = line.records + NoteRecord(logged, question.item, amount), questions = rest)
    }

    private suspend fun logged(
        day: LocalDate,
        line: NoteLine,
        rest: List<NoteQuestion>,
        question: NoteQuestion,
        categoryId: String?,
        accountId: String?,
    ): NoteLine? {
        val amount = question.amount
        // The price is still unknown: keep the category and ask for the price next.
        if (amount == null) return line.copy(questions = rest + question.copy(kind = NoteQuestionKind.AMOUNT, categoryId = categoryId))
        val draft = TransactionDraft(
            newId(),
            question.mode,
            amount,
            categoryId,
            accountId,
            date = day,
            note = question.item.ifEmpty { null },
            origin = EntryOrigin.NOTE,
        )
        if (run<SaveSummary>(LogTransactionAction.NAME, draft) !is PennyResult.Ok) return null
        return line.copy(records = line.records + NoteRecord(draft.id, question.item, amount), questions = rest)
    }

    private suspend fun log(entry: NoteEntry): String? {
        val draft = TransactionDraft(
            newId(), entry.mode, entry.amount, entry.categoryId, entry.accountId, date = entry.date, note = entry.note, time = entry.time,
            daypart = entry.daypart, categoryGuessed = entry.guessed, origin = EntryOrigin.NOTE,
        )
        return draft.id.takeIf { run<SaveSummary>(LogTransactionAction.NAME, draft) is PennyResult.Ok }
    }

    /** Only what the line changed is written: a category or account the person picked in Records stays. False when the entry is gone. */
    private suspend fun change(
        record: NoteRecord,
        amount: Money,
        item: String,
        entry: NoteEntry?,
    ): Boolean {
        val now = lookup.prefill(record.txnId) ?: return false
        val note = if (item != record.item) item.ifEmpty { null } else now.note
        val account = entry?.takeIf { it.accountSaid }?.accountId ?: now.accountId
        val edit = now.edit().copy(amount = amount, note = note, accountId = account)
        return run<Unit>(EditTransactionAction.NAME, EditTransactionInput(record.txnId, edit)) is PennyResult.Ok
    }

    private fun TxnPrefill.edit() = TxnEdit(amount, categoryId, date, note, accountId, fromAccountId, toAccountId)

    private suspend fun doubt(
        id: String,
        item: String,
        amount: Money,
        categoryId: String?,
    ): NoteQuestion? {
        if (categoryId == null || !suspicious.isSuspicious(amount, categoryId, item)) return null
        return NoteQuestion(NoteQuestionKind.DOUBTFUL_AMOUNT, item, amount, categoryId, AddMode.EXPENSE, txnId = id)
    }

    private fun asLine(item: String, amount: Money) = "$item ${BigDecimal.valueOf(amount.minor, PAISE_DIGITS).stripTrailingZeros().toPlainString()}".trim()

    /** [all] dealt into [shares] equal parts, in order. */
    private fun <T> List<T>.shares(shares: Int): List<List<T>> =
        if (shares <= 1) listOf(this) else chunked((size + shares - 1) / shares)

    private companion object {
        val CONFIRMED = ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)
        const val PAISE_DIGITS = 2
    }
}
