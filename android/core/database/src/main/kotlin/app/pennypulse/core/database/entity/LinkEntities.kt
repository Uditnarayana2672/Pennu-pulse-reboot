package app.pennypulse.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room v8 (P17 part H, LLD 23 §4.4, §10, migration approved in P17 Phase 0 Q1): money that came back for a payment. Many-to-many with
 * partial amounts. A link is never an edit: both entries stay as recorded, and one counts only while both are live. [kind] is
 * "refund", "repayment" or "split_share" (nothing creates a split yet). [personToken] is for the split feature and is null.
 * User data: backed up and exported. Soft delete (rule 9). No foreign keys: reads join both live entries.
 */
@Entity(
    tableName = "txn_link",
    indices = [Index(name = "txn_link_pair", value = ["from_txn_id", "to_txn_id"], unique = true), Index(name = "txn_link_to", value = ["to_txn_id"])],
)
data class TxnLinkEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "kind") val kind: String,
    /** The money that came in. */
    @ColumnInfo(name = "from_txn_id") val fromTxnId: String,
    /** The payment it came back for. */
    @ColumnInfo(name = "to_txn_id") val toTxnId: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "person_token") val personToken: String?,
    @ColumnInfo(name = "confirmed") val confirmed: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
)
