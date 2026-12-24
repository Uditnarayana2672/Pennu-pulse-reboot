package app.pennypulse.domain.note

import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.localmodel.NoteGap
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** One entry a line of the note produced: [item] is what it was for, in the person's words. */
data class NoteRecord(val txnId: String, val item: String, val amount: Money)

/** What Penny still has to ask about a line. [txnId] is set when the entry is already saved and only its amount is doubted. */
data class NoteQuestion(
    val kind: NoteQuestionKind,
    val item: String,
    val amount: Money? = null,
    val categoryId: String? = null,
    val mode: AddMode = AddMode.EXPENSE,
    val txnId: String? = null,
    /** For a doubted amount: what this person usually pays. */
    val suggested: Money? = null,
)

enum class NoteQuestionKind { AMOUNT, CATEGORY, ACCOUNT, TRANSFER, UNREAD, DOUBTFUL_AMOUNT }

fun NoteGap.question(): NoteQuestionKind = when (this) {
    NoteGap.AMOUNT -> NoteQuestionKind.AMOUNT
    NoteGap.CATEGORY -> NoteQuestionKind.CATEGORY
    NoteGap.ACCOUNT -> NoteQuestionKind.ACCOUNT
    NoteGap.TRANSFER -> NoteQuestionKind.TRANSFER
    NoteGap.UNREAD -> NoteQuestionKind.UNREAD
}

/**
 * A line of the note as last read, with the entries it made. [retry] means the reader could not do its best (offline, signed out),
 * so the line is read again next time even though its words have not changed.
 */
data class NoteLine(
    val text: String,
    val records: List<NoteRecord> = emptyList(),
    val questions: List<NoteQuestion> = emptyList(),
    val retry: Boolean = false,
)

/** One day's note: [text] is what is on screen, [lines] what has been logged from it. They differ until the next read. */
data class DayNote(val day: LocalDate, val text: String = "", val lines: List<NoteLine> = emptyList(), val reviewed: Boolean = false)

/** The notes of the last [DAYS_KEPT] days. */
interface DayNotes {
    fun observe(day: LocalDate): Flow<DayNote>

    suspend fun get(day: LocalDate): DayNote

    suspend fun saveText(day: LocalDate, text: String)

    suspend fun saveLines(day: LocalDate, lines: List<NoteLine>)

    suspend fun setReviewed(day: LocalDate)

    /** Old notes go; the entries they made stay in Records. */
    suspend fun deleteBefore(day: LocalDate)

    companion object {
        const val DAYS_KEPT = 60L
    }
}
