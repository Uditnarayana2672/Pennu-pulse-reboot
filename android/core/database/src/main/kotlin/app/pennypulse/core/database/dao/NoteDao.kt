package app.pennypulse.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.pennypulse.core.database.entity.DayNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM day_note WHERE day = :day")
    fun observe(day: String): Flow<DayNoteEntity?>

    @Query("SELECT * FROM day_note WHERE day = :day")
    suspend fun get(day: String): DayNoteEntity?

    @Upsert
    suspend fun upsert(row: DayNoteEntity)

    @Query("DELETE FROM day_note WHERE day < :day")
    suspend fun deleteBefore(day: String)
}
