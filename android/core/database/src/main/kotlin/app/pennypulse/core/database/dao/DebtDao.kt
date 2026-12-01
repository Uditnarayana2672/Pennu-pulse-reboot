package app.pennypulse.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.pennypulse.core.database.entity.DebtDetailEntity
import kotlinx.coroutines.flow.Flow

/** The schedules of Debt categories (Room v9, P18). Removal is soft; saving over a removed row brings it back. */
@Dao
interface DebtDao {
    @Query("SELECT * FROM debt_detail WHERE deleted_at IS NULL ORDER BY category_id")
    suspend fun live(): List<DebtDetailEntity>

    @Query("SELECT * FROM debt_detail WHERE category_id = :categoryId")
    suspend fun find(categoryId: String): DebtDetailEntity?

    /** Emits on any change to a schedule. */
    @Query("SELECT COUNT(*) || COUNT(deleted_at) || IFNULL(MAX(updated_at), '') FROM debt_detail")
    fun changes(): Flow<String>

    /**
     * What was logged to the category from [since] up to, not including, [before]: money going out, not excluded. The debt's remaining
     * amount is the total less this. Pass a far-future [before] for "everything since".
     */
    @Query(
        "SELECT COALESCE(SUM(amount_minor), 0) FROM txn WHERE category_id = :categoryId AND deleted_at IS NULL AND direction = 'out' " +
            "AND is_excluded = 0 AND occurred_on_local >= :since AND occurred_on_local < :before",
    )
    suspend fun spentBetween(
        categoryId: String,
        since: String,
        before: String,
    ): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: DebtDetailEntity)

    @Query("UPDATE debt_detail SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE category_id = :categoryId AND deleted_at IS NULL")
    suspend fun softDelete(
        categoryId: String,
        at: String,
    )

    @Query("DELETE FROM debt_detail WHERE category_id = :categoryId")
    suspend fun hardDelete(categoryId: String)
}
