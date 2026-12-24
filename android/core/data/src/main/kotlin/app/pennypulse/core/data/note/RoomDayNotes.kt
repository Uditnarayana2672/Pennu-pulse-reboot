package app.pennypulse.core.data.note

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.DayNoteEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.note.DayNote
import app.pennypulse.domain.note.DayNotes
import app.pennypulse.domain.note.NoteLine
import app.pennypulse.domain.note.NoteQuestion
import app.pennypulse.domain.note.NoteQuestionKind
import app.pennypulse.domain.note.NoteRecord
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class RoomDayNotes @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : DayNotes {
    override fun observe(day: LocalDate): Flow<DayNote> = db.noteDao().observe(day.toString()).map { it.toNote(day) }.distinctUntilChanged()

    override suspend fun get(day: LocalDate): DayNote = db.noteDao().get(day.toString()).toNote(day)

    override suspend fun saveText(day: LocalDate, text: String) = change(day) { it.copy(body = text) }

    override suspend fun saveLines(day: LocalDate, lines: List<NoteLine>) = change(day) { it.copy(lines = encode(lines), reviewed = false) }

    override suspend fun setReviewed(day: LocalDate) = change(day) { it.copy(reviewed = true) }

    override suspend fun deleteBefore(day: LocalDate) = db.noteDao().deleteBefore(day.toString())

    private suspend fun change(day: LocalDate, edit: (DayNoteEntity) -> DayNoteEntity) = db.serializedTransaction {
        val row = db.noteDao().get(day.toString()) ?: DayNoteEntity(day.toString(), "", "[]", reviewed = false, updatedAt = "")
        db.noteDao().upsert(edit(row).copy(updatedAt = Instant.now(clock).toDbTime()))
    }

    private fun DayNoteEntity?.toNote(day: LocalDate) =
        if (this == null) DayNote(day) else DayNote(day, body, decode(lines), reviewed)

    private fun encode(lines: List<NoteLine>): String = JSONArray(
        lines.map { line ->
            JSONObject()
                .put("text", line.text)
                .put("retry", line.retry)
                .put("records", JSONArray(line.records.map { JSONObject().put("txn", it.txnId).put("item", it.item).put("minor", it.amount.minor) }))
                .put("questions", JSONArray(line.questions.map(::encode)))
        },
    ).toString()

    private fun encode(q: NoteQuestion) = JSONObject()
        .put("kind", q.kind.name)
        .put("item", q.item)
        .put("mode", q.mode.name)
        .putOpt("minor", q.amount?.minor)
        .putOpt("category", q.categoryId)
        .putOpt("txn", q.txnId)
        .putOpt("suggested", q.suggested?.minor)

    private fun decode(json: String): List<NoteLine> = JSONArray(json).objects().map { line ->
        NoteLine(
            text = line.getString("text"),
            retry = line.optBoolean("retry"),
            records = line.getJSONArray("records").objects().map { NoteRecord(it.getString("txn"), it.getString("item"), Money(it.getLong("minor"))) },
            questions = line.getJSONArray("questions").objects().map { q ->
                NoteQuestion(
                    kind = NoteQuestionKind.valueOf(q.getString("kind")),
                    item = q.getString("item"),
                    amount = q.money("minor"),
                    categoryId = q.text("category"),
                    mode = AddMode.valueOf(q.getString("mode")),
                    txnId = q.text("txn"),
                    suggested = q.money("suggested"),
                )
            },
        )
    }

    private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)

    private fun JSONObject.text(key: String) = if (has(key)) getString(key) else null

    private fun JSONObject.money(key: String) = if (has(key)) Money(getLong(key)) else null
}
