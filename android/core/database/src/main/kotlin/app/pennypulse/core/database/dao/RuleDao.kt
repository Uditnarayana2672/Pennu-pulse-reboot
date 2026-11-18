package app.pennypulse.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.pennypulse.core.database.entity.CategoryAmountStatEntity
import app.pennypulse.core.database.entity.ContentShownEntity
import app.pennypulse.core.database.entity.KeywordAmountStatEntity
import app.pennypulse.core.database.entity.KeywordCategoryStatEntity
import app.pennypulse.core.database.entity.MistakeSuppressionEntity
import app.pennypulse.core.database.entity.ThresholdCrossingEntity

/** One live expense row for the stats; a merged category counts as its target (ADR-11). */
data class StatSampleRow(val id: String, val categoryId: String, val amountMinor: Long, val note: String?, val occurredOnLocal: String, val createdAt: String)

/** The rule engines' tables (Room v3, P10). */
@Dao
interface RuleDao {
    @Query("SELECT * FROM keyword_category_stat WHERE keyword IN (:keywords)")
    suspend fun keywordCategories(keywords: List<String>): List<KeywordCategoryStatEntity>

    @Query("SELECT * FROM keyword_amount_stat WHERE keyword IN (:keywords)")
    suspend fun keywordAmounts(keywords: List<String>): List<KeywordAmountStatEntity>

    @Query("SELECT * FROM category_amount_stat WHERE category_id = :categoryId")
    suspend fun categoryAmount(categoryId: String): CategoryAmountStatEntity?

    @Query("SELECT pattern_key FROM mistake_suppression WHERE pattern_key IN (:keys)")
    suspend fun suppressed(keys: List<String>): List<String>

    /** A pattern already confirmed stays as it was. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSuppressions(rows: List<MistakeSuppressionEntity>)

    @Query(
        """
        SELECT t.id AS id, COALESCE(c.merged_into_category_id, t.category_id) AS categoryId, t.amount_minor AS amountMinor, t.note AS note,
               t.occurred_on_local AS occurredOnLocal, t.created_at AS createdAt
        FROM txn t LEFT JOIN category c ON c.id = t.category_id
        WHERE t.deleted_at IS NULL AND t.direction = 'out' AND t.category_id IS NOT NULL
        """,
    )
    suspend fun expenseSamples(): List<StatSampleRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKeywordCategories(rows: List<KeywordCategoryStatEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKeywordAmounts(rows: List<KeywordAmountStatEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategoryAmounts(rows: List<CategoryAmountStatEntity>)

    @Query("DELETE FROM keyword_category_stat WHERE keyword IN (:keywords)")
    suspend fun deleteKeywordCategories(keywords: List<String>)

    @Query("DELETE FROM keyword_amount_stat WHERE keyword IN (:keywords)")
    suspend fun deleteKeywordAmounts(keywords: List<String>)

    @Query("DELETE FROM category_amount_stat WHERE category_id = :categoryId")
    suspend fun deleteCategoryAmount(categoryId: String)

    @Query("DELETE FROM keyword_category_stat")
    suspend fun clearKeywordCategories()

    @Query("DELETE FROM keyword_amount_stat")
    suspend fun clearKeywordAmounts()

    @Query("DELETE FROM category_amount_stat")
    suspend fun clearCategoryAmounts()

    @Query("SELECT COUNT(*) FROM mistake_suppression")
    suspend fun suppressionCount(): Int

    /** Returns the new row id, or -1 when this crossing is already remembered: the "claim" that makes a warning fire once. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun claimThreshold(row: ThresholdCrossingEntity): Long

    @Query("SELECT COUNT(*) FROM threshold_crossing")
    suspend fun thresholdCount(): Int

    @Query("SELECT * FROM content_shown WHERE content_type = :type")
    suspend fun contentShown(type: String): List<ContentShownEntity>

    @Query("SELECT * FROM content_shown WHERE content_id = :id")
    suspend fun contentShownRow(id: String): ContentShownEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContentShown(row: ContentShownEntity)
}
