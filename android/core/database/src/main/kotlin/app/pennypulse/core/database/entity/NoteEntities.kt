package app.pennypulse.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** One day's note (v10): [body] is what was typed, [lines] the JSON of what has been logged from it. */
@Entity(tableName = "day_note")
data class DayNoteEntity(
    @PrimaryKey @ColumnInfo(name = "day") val day: String,
    @ColumnInfo(name = "body") val body: String,
    @ColumnInfo(name = "lines") val lines: String,
    @ColumnInfo(name = "reviewed") val reviewed: Boolean,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
)
