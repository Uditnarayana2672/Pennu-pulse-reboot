package app.pennypulse.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import app.pennypulse.core.database.entity.LearnedPreferenceEntity
import app.pennypulse.core.database.entity.ProposalBatchEntity
import app.pennypulse.core.database.entity.ProposalEntity
import app.pennypulse.core.database.entity.TxnReviewEntity
import kotlinx.coroutines.flow.Flow

/** A batch with its rows, read together so a Flow re-emits when either table changes. */
data class BatchWithProposals(
    @Embedded val batch: ProposalBatchEntity,
    @Relation(parentColumn = "id", entityColumn = "batch_id") val proposals: List<ProposalEntity>,
)

/** The review tables (Room v4, step 5). */
@Dao
interface ReviewDao {
    @Transaction
    @Query("SELECT * FROM proposal_batch WHERE status = 'open' ORDER BY created_at")
    fun observeOpen(): Flow<List<BatchWithProposals>>

    @Transaction
    @Query("SELECT * FROM proposal_batch WHERE id = :id")
    fun observe(id: String): Flow<BatchWithProposals?>

    @Transaction
    @Query("SELECT * FROM proposal_batch WHERE id = :id")
    suspend fun get(id: String): BatchWithProposals?

    @Insert
    suspend fun insertBatch(batch: ProposalBatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProposals(rows: List<ProposalEntity>)

    @Query("DELETE FROM proposal WHERE batch_id = :batchId")
    suspend fun deleteProposals(batchId: String)

    @Query("DELETE FROM proposal_batch WHERE id = :id")
    suspend fun deleteBatch(id: String)

    @Query("UPDATE proposal_batch SET status = :status, transcript = NULL, updated_at = :at WHERE id = :id")
    suspend fun close(id: String, status: String, at: String)

    @Query("UPDATE proposal_batch SET updated_at = :at WHERE id = :id")
    suspend fun touch(id: String, at: String)

    @Query("SELECT * FROM learned_preference ORDER BY confirmations DESC, key_normalized")
    fun observeLearned(): Flow<List<LearnedPreferenceEntity>>

    @Query("SELECT * FROM learned_preference WHERE key_normalized IN (:keys) ORDER BY confirmations DESC, updated_at DESC LIMIT :limit")
    suspend fun learnedFor(keys: List<String>, limit: Int): List<LearnedPreferenceEntity>

    @Query("SELECT * FROM learned_preference WHERE kind = :kind AND key_normalized = :key")
    suspend fun learned(kind: String, key: String): LearnedPreferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLearned(row: LearnedPreferenceEntity)

    @Query("DELETE FROM learned_preference WHERE id = :id")
    suspend fun deleteLearned(id: String)

    @Query("DELETE FROM learned_preference")
    suspend fun clearLearned()

    /** Marks on live rows only: a deleted entry never counts under To review. */
    @Query("SELECT r.* FROM txn_review r JOIN txn t ON t.id = r.txn_id WHERE t.deleted_at IS NULL")
    fun observeMarks(): Flow<List<TxnReviewEntity>>

    @Query("SELECT r.txn_id FROM txn_review r JOIN txn t ON t.id = r.txn_id WHERE t.deleted_at IS NULL")
    suspend fun markedIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun mark(row: TxnReviewEntity)

    @Query("DELETE FROM txn_review WHERE txn_id IN (:txnIds)")
    suspend fun clearMarks(txnIds: List<String>)

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM txn WHERE deleted_at IS NULL AND direction != 'transfer' AND amount_minor = :amountMinor
            AND occurred_on_local >= :since AND (:categoryId IS NULL OR category_id = :categoryId))
        """,
    )
    suspend fun similarSince(amountMinor: Long, categoryId: String?, since: String): Boolean

    /** Deleted entries count: a message whose entry was removed is not logged again. */
    @Query("SELECT EXISTS(SELECT 1 FROM txn WHERE external_ref = :reference)")
    suspend fun hasReference(reference: String): Boolean

    /** The accepted entries for a payee, newest first. */
    @Query(
        """
        SELECT category_id AS categoryId, note FROM txn
        WHERE deleted_at IS NULL AND merchant_normalized = :payee AND direction = :direction AND category_id IS NOT NULL
            AND id NOT IN (SELECT txn_id FROM txn_review)
        ORDER BY occurred_at DESC, id LIMIT :limit
        """,
    )
    suspend fun acceptedFor(payee: String, direction: String, limit: Int): List<PayeeRow>

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM txn WHERE deleted_at IS NULL AND direction != 'transfer' AND amount_minor = :amountMinor
            AND occurred_on_local = :day AND (source = 'inbox') = :fromMessage)
        """,
    )
    suspend fun sameDay(amountMinor: Long, day: String, fromMessage: Boolean): Boolean
}

data class PayeeRow(val categoryId: String, val note: String?)
