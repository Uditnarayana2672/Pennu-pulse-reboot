package app.pennypulse.core.actions.note

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.budget.TxnPrefill
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.localmodel.NoteEntry
import app.pennypulse.domain.localmodel.NoteGap
import app.pennypulse.domain.localmodel.NoteLeftover
import app.pennypulse.domain.localmodel.NoteOpen
import app.pennypulse.domain.localmodel.NoteRead
import app.pennypulse.domain.localmodel.NoteReader
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.note.DayNote
import app.pennypulse.domain.note.DayNotes
import app.pennypulse.domain.note.NoteLine
import app.pennypulse.domain.note.NoteQuestionKind
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.AtomicWrites
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SyncDayNoteTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val saved = linkedMapOf<String, TransactionDraft>()
    private val readTexts = mutableListOf<String>()

    private val notes = object : DayNotes {
        var note = DayNote(LocalDate.of(2026, 12, 25))

        override fun observe(day: LocalDate): Flow<DayNote> = flowOf(note)

        override suspend fun get(day: LocalDate) = note

        override suspend fun saveText(day: LocalDate, text: String) {
            note = note.copy(text = text)
        }

        override suspend fun saveLines(day: LocalDate, lines: List<NoteLine>) {
            note = note.copy(lines = lines)
        }

        override suspend fun setReviewed(day: LocalDate) = Unit

        override suspend fun deleteBefore(day: LocalDate) = Unit
    }

    /** Reads "name amount" pairs; a name without a number lacks its amount, "epto 80" its category. */
    private val reader = NoteReader { text, day ->
        readTexts += text
        val entries = mutableListOf<NoteEntry>()
        val open = mutableListOf<NoteOpen>()
        text.lines().forEach { line ->
            val words = line.split(" ")
            var name = mutableListOf<String>()
            words.forEach { w ->
                val n = w.toLongOrNull()
                if (n == null) {
                    name += w
                } else {
                    val item = name.joinToString(" ")
                    if (item == "epto") {
                        open += NoteOpen(line, NoteGap.CATEGORY, item, amount = Money(n * 100))
                    } else {
                        entries += NoteEntry(line, AddMode.EXPENSE, Money(n * 100), "food", "cash", day ?: today, item)
                    }
                    name = mutableListOf()
                }
            }
            if (name.isNotEmpty()) open += NoteOpen(line, NoteGap.AMOUNT, name.joinToString(" "))
        }
        PennyResult.Ok(NoteRead(entries, open.map { NoteLeftover(it.line, it.gap) }, open = open))
    }

    private val store = object : TransactionWriter, TransactionDeleter, TransactionLookup {
        override suspend fun saveTransaction(draft: TransactionDraft): PennyResult<SaveSummary> {
            saved[draft.id] = draft
            return PennyResult.Ok(SaveSummary(draft.mode, draft.amount, null, null, null, null, 0, duplicate = false))
        }

        override suspend fun editTransaction(id: String, edit: TxnEdit): PennyResult<Unit> {
            saved[id] = saved.getValue(id).copy(amount = edit.amount, note = edit.note, categoryId = edit.categoryId)
            return PennyResult.Ok(Unit)
        }

        override suspend fun deleteTransaction(id: String): PennyResult<Unit> {
            saved.remove(id)
            return PennyResult.Ok(Unit)
        }

        override suspend fun prefill(id: String) = saved[id]?.let {
            TxnPrefill(id, it.mode, it.amount, it.categoryId, it.accountId, null, null, it.date ?: today, it.note)
        }
    }

    private var ids = 0
    private val sync = SyncDayNote(
        notes,
        reader,
        ActionExecutor(
            SetActionCatalog(setOf(LogTransactionAction(store), EditTransactionAction(store), DeleteTransactionAction(store))),
            PolicyEngine { GateDecision.Allowed },
            NoReviewSink,
        ),
        store,
        { amount, _, _ -> amount.minor >= 200_000 },
        object : AtomicWrites {
            override suspend fun <T> run(block: suspend () -> PennyResult<T>) = block()
        },
        Clock.fixed(Instant.parse("2026-12-25T10:00:00Z"), ZoneOffset.UTC),
        { "t${++ids}" },
    )

    private suspend fun type(text: String): NoteSync {
        notes.saveText(today, text)
        return sync.sync(today)
    }

    private fun entries() = saved.values.map { "${it.note} ${it.amount.minor / 100}" }

    @Test fun editingALineCorrectsTheSameRecordAndAddsOnlyTheNewItem() = runTest {
        type("eggs 25 maggie 150 soup 2000")
        val soup = saved.entries.first { it.value.note == "soup" }.key
        val done = type("eggs 25 maggie 150 soup 200 biryani 200")
        assertEquals(listOf("eggs 25", "maggie 150", "soup 200", "biryani 200"), entries())
        assertEquals(200_00L, saved.getValue(soup).amount.minor)
        assertEquals(1, done.logged)
        assertEquals(1, done.changed)
    }

    @Test fun unchangedLinesAreNotReadAgain() = runTest {
        type("eggs 25")
        type("eggs 25\nauto 60")
        assertEquals(listOf("eggs 25", "auto 60"), readTexts)
        assertEquals(listOf("eggs 25", "auto 60"), entries())
        assertEquals(NoteSync(), sync.sync(today))
    }

    @Test fun anErasedLineRemovesItsEntry() = runTest {
        type("eggs 25\nauto 60")
        val done = type("eggs 25")
        assertEquals(listOf("eggs 25"), entries())
        assertEquals(1, done.removed)
        assertEquals(listOf("auto 60"), done.erased)
    }

    @Test fun whatIsClearIsLoggedAndTheRestIsAsked() = runTest {
        type("eggs 25 epto 80")
        assertEquals(listOf("eggs 25"), entries())
        val line = notes.note.lines.single()
        val question = line.questions.single()
        assertEquals(NoteQuestionKind.CATEGORY, question.kind)
        sync.answer(today, line.text, question, NoteAnswer.Category("food"))
        assertEquals(listOf("eggs 25", "epto 80"), entries())
        assertEquals(emptyList(), notes.note.lines.single().questions)
    }

    @Test fun aMissingPriceIsAskedAndTheAnswerLogsIt() = runTest {
        type("chai")
        val line = notes.note.lines.single()
        sync.answer(today, "chai", line.questions.single(), NoteAnswer.Amount(Money(1000)))
        assertEquals(listOf("chai 10"), entries())
    }

    @Test fun aDoubtfulAmountIsSavedAndAskedAbout() = runTest {
        type("soup 2000")
        assertEquals(listOf("soup 2000"), entries())
        val question = notes.note.lines.single().questions.single()
        assertEquals(NoteQuestionKind.DOUBTFUL_AMOUNT, question.kind)
        sync.answer(today, "soup 2000", question, NoteAnswer.Amount(Money(20_000)))
        assertEquals(listOf("soup 200"), entries())
    }

    @Test fun theSameLineTwiceIsTwoEntries() = runTest {
        type("chai 10\nchai 10")
        assertEquals(listOf("chai 10", "chai 10"), entries())
        assertEquals(listOf(1, 1), notes.note.lines.map { it.records.size })
    }
}
