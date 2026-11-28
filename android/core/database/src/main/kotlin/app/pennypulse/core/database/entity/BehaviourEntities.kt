package app.pennypulse.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// Room v7 (P17 part G, LLD 23 §10, migration approved in P17 Phase 0 Q1). The user's own choices about their spending: what is
// flexible, what a pattern is called, and what not to bring up. User data: backed up and exported. Soft delete (rule 9).

/** A choice about a category or a pattern. [value] is "1" to "5" or "protect"; [scope] is "usual" or a budget period id. */
@Entity(
    tableName = "spend_preference",
    indices = [Index(name = "spend_preference_key", value = ["target_kind", "target", "scope"], unique = true)],
)
data class SpendPreferenceEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "target_kind") val targetKind: String,
    /** A category id, or a pattern signature. */
    @ColumnInfo(name = "target") val target: String,
    @ColumnInfo(name = "value") val value: String,
    @ColumnInfo(name = "scope") val scope: String,
    @ColumnInfo(name = "source") val source: String,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
)

/** A name the user confirmed for a pattern or an occasion (LLD 23 §4.2). It never rewrites a note. */
@Entity(
    tableName = "behaviour_label",
    indices = [Index(name = "behaviour_label_key", value = ["signature", "kind", "scope"], unique = true)],
)
data class BehaviourLabelEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "signature") val signature: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "label") val label: String,
    @ColumnInfo(name = "scope") val scope: String,
    /** The chat message the name came from; null when it was confirmed on a form. */
    @ColumnInfo(name = "source_message_id") val sourceMessageId: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
)

/** "Don't show this again", and rejected repayment candidates. A null [until] means for good. */
@Entity(
    tableName = "behaviour_dismissal",
    indices = [Index(name = "behaviour_dismissal_key", value = ["signature"], unique = true)],
)
data class BehaviourDismissalEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "signature") val signature: String,
    @ColumnInfo(name = "until") val until: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
)
