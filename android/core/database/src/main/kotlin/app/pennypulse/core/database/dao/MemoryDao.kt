package app.pennypulse.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import app.pennypulse.core.database.entity.PennyAdviceEntity
import app.pennypulse.core.database.entity.PennyMemoryEntity
import kotlinx.coroutines.flow.Flow

/** Penny's memory and advice log (Room v6, P16b). */
@Dao
interface MemoryDao {
    @Query("SELECT * FROM penny_memory ORDER BY created_at DESC, rowid DESC")
    fun observe(): Flow<List<PennyMemoryEntity>>

    @Query("SELECT * FROM penny_memory ORDER BY created_at DESC, rowid DESC")
    suspend fun all(): List<PennyMemoryEntity>

    @Insert
    suspend fun insert(row: PennyMemoryEntity)

    @Query("DELETE FROM penny_memory WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM penny_memory WHERE kind = :kind AND key_normalized = :key")
    suspend fun deleteByKey(kind: String, key: String)

    /** The lines past the cap, least recently used first; [keep] is the line just saved. */
    @Query("SELECT id FROM penny_memory WHERE id != :keep ORDER BY COALESCE(last_used_at, created_at), rowid LIMIT :count")
    suspend fun leastUsed(keep: String, count: Int): List<String>

    @Query("SELECT COUNT(*) FROM penny_memory")
    suspend fun count(): Int

    @Query("UPDATE penny_memory SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: String)

    @Query("UPDATE penny_memory SET last_used_at = :at WHERE id IN (:ids)")
    suspend fun markUsed(ids: List<String>, at: String)

    @Query("UPDATE penny_memory SET announced_at = :at WHERE id IN (:ids)")
    suspend fun markAnnounced(ids: List<String>, at: String)

    @Query("DELETE FROM penny_memory")
    suspend fun clearMemory()

    @Insert
    suspend fun insertAdvice(row: PennyAdviceEntity)

    @Query("SELECT * FROM penny_advice ORDER BY advised_on DESC, created_at DESC, rowid DESC")
    suspend fun advice(): List<PennyAdviceEntity>

    @Query("UPDATE penny_advice SET outcome_masked = :outcome, outcome_at = :at WHERE id = :id")
    suspend fun setOutcome(id: String, outcome: String, at: String)

    @Query("DELETE FROM penny_advice")
    suspend fun clearAdvice()
}
