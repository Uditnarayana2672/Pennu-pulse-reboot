package app.pennypulse.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// Room v4 (step 5, LLD 07, LLD 02 §4). Like the v3 rule tables these are not part of the ported Postgres schema, so they are left
// out of PortedSchema, the backup snapshot and the export: backup v1 restores unchanged (FC-50, PP-D69).

/** One batch of proposed writes (voice, chat, SMS, CAS, agent). [transcript] is cleared when the batch closes. */
@Entity(
    tableName = "proposal_batch",
    indices = [Index(name = "proposal_batch_status", value = ["status", "created_at"])],
)
data class ProposalBatchEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "origin") val origin: String,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "transcript") val transcript: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
)

/** One proposed action: its name and validated input as JSON, plus the field flags. [id] becomes the saved row's id. */
@Entity(
    tableName = "proposal",
    indices = [Index(name = "proposal_by_batch", value = ["batch_id"])],
)
data class ProposalEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "batch_id") val batchId: String,
    @ColumnInfo(name = "position") val position: Int,
    @ColumnInfo(name = "action_name") val actionName: String,
    @ColumnInfo(name = "input_json") val inputJson: String,
)

/** "rapido" → Transport, learned only from an explicit edit in review (PP-D44). */
@Entity(
    tableName = "learned_preference",
    indices = [Index(name = "learned_preference_key", value = ["kind", "key_normalized"], unique = true)],
)
data class LearnedPreferenceEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "key_normalized") val keyNormalized: String,
    @ColumnInfo(name = "value_id") val valueId: String,
    @ColumnInfo(name = "confirmations") val confirmations: Int,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
)

/** A saved row that still deserves a look (Records → To review). Editing and saving the row deletes this mark. */
@Entity(tableName = "txn_review")
data class TxnReviewEntity(
    @PrimaryKey @ColumnInfo(name = "txn_id") val txnId: String,
    @ColumnInfo(name = "reason") val reason: String,
    @ColumnInfo(name = "created_at") val createdAt: String,
)
