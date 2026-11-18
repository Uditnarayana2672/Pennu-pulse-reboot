package app.pennypulse.core.data.rules

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.ThresholdCrossingEntity
import app.pennypulse.domain.rules.CategoryUse
import app.pennypulse.domain.rules.PostLogReader
import app.pennypulse.domain.rules.ThresholdMemory
import java.time.Instant
import javax.inject.Inject

/** What the budget warning reads and remembers (LLD 06 §4): the category's limit and spend in the saved row's period, and the crossings already warned. */
class PostLogRepository @Inject constructor(private val db: PennyDatabase) :
    PostLogReader,
    ThresholdMemory {
    override suspend fun categoryUseAfterSave(txnId: String): CategoryUse? {
        val row = db.txnDao().get(txnId)?.takeIf { it.deletedAt == null && it.direction == "out" && !it.isExcluded } ?: return null
        val categoryId = row.categoryId ?: return null
        val periodId = row.budgetPeriodId ?: return null
        val limit = db.budgetLimitDao().find(periodId, categoryId) ?: return null
        val spent = db.txnDao().spentByCategory(periodId).firstOrNull { it.categoryId == categoryId }?.spentMinor ?: 0L
        val name = db.categoryDao().get(categoryId)?.name ?: return null
        return CategoryUse(periodId, name, limit.limitMinor + limit.carriedInMinor, spent)
    }

    override suspend fun claim(categoryId: String, periodId: String, threshold: Int, at: Instant): Boolean =
        db.ruleDao().claimThreshold(ThresholdCrossingEntity(categoryId, periodId, threshold, at.toDbTime())) != NOT_INSERTED

    private companion object {
        const val NOT_INSERTED = -1L
    }
}
