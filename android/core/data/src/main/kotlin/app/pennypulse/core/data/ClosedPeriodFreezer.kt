package app.pennypulse.core.data

import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.domain.model.Bucket
import org.json.JSONObject

/**
 * ADR-02: a limit's effective flexibility is `flexibility_override ?: category.flexibility`, and its bucket is the category's
 * default bucket (budget_limit has no bucket column, so a frozen one lives in `metadata.bucket`). Editing a category would therefore
 * silently re-score every closed period. Before such an edit, copy the category's current values onto each closed limit that does
 * not yet carry its own. Must run inside the caller's transaction.
 */
internal object ClosedPeriodFreezer {
    suspend fun freeze(db: PennyDatabase, category: CategoryEntity, today: String, now: String) {
        db.budgetLimitDao().closedForCategory(category.id, today).forEach { limit ->
            val frozen = limit.freeze(category)
            if (frozen != limit) db.budgetLimitDao().update(frozen.copy(updatedAt = now, version = limit.version + 1))
        }
    }

    private fun BudgetLimitEntity.freeze(category: CategoryEntity): BudgetLimitEntity {
        val meta = runCatching { JSONObject(metadata) }.getOrDefault(JSONObject())
        if (!meta.has(BUCKET_KEY) && category.defaultBucket != null) meta.put(BUCKET_KEY, category.defaultBucket)
        return copy(flexibilityOverride = flexibilityOverride ?: category.flexibility, metadata = meta.toString())
    }

    /** The bucket a limit is counted under: its frozen one, else the category's current default. */
    fun bucketOf(limit: BudgetLimitEntity, categoryDefault: Bucket): Bucket =
        runCatching { JSONObject(limit.metadata).optString(BUCKET_KEY, "") }.getOrDefault("").takeIf { it.isNotEmpty() }?.let(Bucket::parse) ?: categoryDefault

    private const val BUCKET_KEY = "bucket"
}
