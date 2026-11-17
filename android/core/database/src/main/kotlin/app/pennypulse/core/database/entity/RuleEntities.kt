package app.pennypulse.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// Room v3 (P10 S4-C7, LLD 02 §4, LLD 06): the rule engines' own tables. They are not part of the ported Postgres schema, so they
// are left out of PortedSchema, the backup snapshot and the export. The three *_stat tables are derived from txn and rebuilt.

/** How often [keyword] (from a note) was used under [categoryId]. */
@Entity(
    tableName = "keyword_category_stat",
    primaryKeys = ["keyword", "category_id"],
    indices = [Index(name = "keyword_category_stat_category", value = ["category_id"])],
)
data class KeywordCategoryStatEntity(
    @ColumnInfo(name = "keyword") val keyword: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "count") val count: Int,
    @ColumnInfo(name = "last_seen_at") val lastSeenAt: String,
)

/** What this user usually pays when a note has [keyword]: recency-weighted median and median absolute deviation. */
@Entity(tableName = "keyword_amount_stat")
data class KeywordAmountStatEntity(
    @PrimaryKey @ColumnInfo(name = "keyword") val keyword: String,
    @ColumnInfo(name = "median_minor") val medianMinor: Long,
    @ColumnInfo(name = "spread_minor") val spreadMinor: Long,
    @ColumnInfo(name = "count") val count: Int,
)

/** The same per category. */
@Entity(tableName = "category_amount_stat")
data class CategoryAmountStatEntity(
    @PrimaryKey @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "median_minor") val medianMinor: Long,
    @ColumnInfo(name = "spread_minor") val spreadMinor: Long,
    @ColumnInfo(name = "count") val count: Int,
)

/** A mistake-check pattern the user answered "It's right" for; never flagged again. */
@Entity(
    tableName = "mistake_suppression",
    indices = [Index(name = "mistake_suppression_pattern", value = ["pattern_key"], unique = true)],
)
data class MistakeSuppressionEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "pattern_key") val patternKey: String,
    @ColumnInfo(name = "created_at") val createdAt: String,
)

/** When a quote, insight line or tip was last shown, for rotation and the 30-day no-repeat (LLD 18 §2). */
@Entity(
    tableName = "content_shown",
    indices = [Index(name = "content_shown_last", value = ["last_shown_at"])],
)
data class ContentShownEntity(
    @PrimaryKey @ColumnInfo(name = "content_id") val contentId: String,
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "last_shown_at") val lastShownAt: String,
    @ColumnInfo(name = "times_shown") val timesShown: Int,
)

/** A budget threshold (80 or 100) already crossed for a category in a period, so the warning never fires twice (FC-41). */
@Entity(tableName = "threshold_crossing", primaryKeys = ["category_id", "period_id", "threshold"])
data class ThresholdCrossingEntity(
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "period_id") val periodId: String,
    @ColumnInfo(name = "threshold") val threshold: Int,
    @ColumnInfo(name = "crossed_at") val crossedAt: String,
)
