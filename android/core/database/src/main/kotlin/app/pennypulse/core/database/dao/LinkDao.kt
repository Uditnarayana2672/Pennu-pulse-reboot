package app.pennypulse.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.pennypulse.core.database.entity.TxnLinkEntity
import kotlinx.coroutines.flow.Flow

/** One side of a link: the saved entry as it is now. */
data class LinkSideRow(
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "direction") val direction: String,
    @ColumnInfo(name = "transfer_role") val transferRole: String?,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "occurred_on_local") val occurredOn: String,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "category_name") val categoryName: String?,
    @ColumnInfo(name = "template_key") val templateKey: String?,
    @ColumnInfo(name = "account_id") val accountId: String?,
    @ColumnInfo(name = "note") val note: String?,
)

/** Money that came back (Room v8). Saving a removed pair again replaces its row; removal is soft. */
@Dao
interface LinkDao {
    /** Live links in the order they were made, which is the order their amounts are counted in. */
    @Query("SELECT * FROM txn_link WHERE deleted_at IS NULL ORDER BY created_at, id")
    suspend fun links(): List<TxnLinkEntity>

    /** The live entries any live link points at; a merged category reads as its target (ADR-11). */
    @Query(
        """
        SELECT t.id AS id, t.direction AS direction, t.transfer_role AS transfer_role, t.amount_minor AS amount_minor,
               t.occurred_on_local AS occurred_on_local, COALESCE(c.merged_into_category_id, t.category_id) AS category_id,
               c.name AS category_name, c.template_key AS template_key, t.account_id AS account_id, t.note AS note
        FROM txn t LEFT JOIN category c ON c.id = t.category_id
        WHERE t.deleted_at IS NULL AND (t.id IN (:ids))
        """,
    )
    suspend fun entries(ids: List<String>): List<LinkSideRow>

    /** Emits on any change to the links or to an entry. */
    @Query(
        "SELECT (SELECT COUNT(*) || COUNT(deleted_at) || IFNULL(MAX(created_at), '') FROM txn_link) || " +
            "(SELECT COUNT(*) || COUNT(deleted_at) || IFNULL(MAX(updated_at), '') FROM txn)",
    )
    fun changes(): Flow<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: TxnLinkEntity)

    @Query("UPDATE txn_link SET deleted_at = :at WHERE from_txn_id = :fromId AND to_txn_id = :toId AND deleted_at IS NULL")
    suspend fun delete(fromId: String, toId: String, at: String)
}
