package app.pennypulse.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// Room v6 (P16b, LLD 22 §11; columns approved by Udit in P16b Phase 0 Q1). What Penny has learned from the user's own words.
// These live in the main database, not chat.db, because they belong in the backup. Rows are hard-deleted: "forget" deletes at once
// (Phase 0 Q1, the approved exception to soft delete). Part G creates the tables; part I fills them.

/** One memory line. [textMasked] and [valuesJson] together give the words back on the phone; money is Long minor units. */
@Entity(
    tableName = "penny_memory",
    indices = [Index(name = "penny_memory_key", value = ["kind", "key_normalized"], unique = true)],
)
data class PennyMemoryEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "key_normalized") val keyNormalized: String,
    @ColumnInfo(name = "text_masked") val textMasked: String,
    @ColumnInfo(name = "values_json") val valuesJson: String,
    @ColumnInfo(name = "status") val status: String,
    /** A message in chat.db: no foreign key, and the line outlives the message (AL-65). */
    @ColumnInfo(name = "source_message_id") val sourceMessageId: String,
    @ColumnInfo(name = "source_start") val sourceStart: Int,
    @ColumnInfo(name = "source_end") val sourceEnd: Int,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: String?,
    @ColumnInfo(name = "announced_at") val announcedAt: String?,
)

/** One piece of advice the user took, with the outcome code adds at the end of the period (LLD 22 §11.4). */
@Entity(tableName = "penny_advice")
data class PennyAdviceEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "advice_masked") val adviceMasked: String,
    @ColumnInfo(name = "values_json") val valuesJson: String,
    @ColumnInfo(name = "playbook_id") val playbookId: String?,
    @ColumnInfo(name = "source") val source: String,
    @ColumnInfo(name = "advised_on") val advisedOn: String,
    @ColumnInfo(name = "period_id") val periodId: String?,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "outcome_masked") val outcomeMasked: String?,
    @ColumnInfo(name = "outcome_at") val outcomeAt: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
)
