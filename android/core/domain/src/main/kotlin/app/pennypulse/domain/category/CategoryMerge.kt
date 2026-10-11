package app.pennypulse.domain.category

/** The parts of a `budget_limit` row the merge needs. */
data class LimitRef(val id: String, val periodId: String, val categoryId: String, val limitMinor: Long, val carriedInMinor: Long)

sealed interface LimitMergeOp {
    /** The target has no limit in that period: re-point the source's row at the target. */
    data class MoveToTarget(val limitId: String) : LimitMergeOp

    /** Both hold a limit in the same period (C-18): add the source into the target and retire the source row. */
    data class SumInto(
        val targetLimitId: String,
        val sourceLimitId: String,
        val newLimitMinor: Long,
        val newCarriedInMinor: Long,
    ) : LimitMergeOp
}

/**
 * Pure planning of the limit side of a category merge (S-CA-9, ADR-11). Every period keeps exactly the same
 * allocated total after the merge, so closed periods' figures cannot change (C-19): limits only move or add up,
 * and are never dropped as the comp does.
 */
object CategoryMergePlanner {
    fun plan(sourceId: String, targetId: String, limits: List<LimitRef>): List<LimitMergeOp> {
        require(sourceId != targetId) { "cannot merge a category into itself" }
        val targetByPeriod = limits.filter { it.categoryId == targetId }.associateBy { it.periodId }
        return limits.filter { it.categoryId == sourceId }.map { src ->
            val tgt = targetByPeriod[src.periodId]
            if (tgt == null) {
                LimitMergeOp.MoveToTarget(src.id)
            } else {
                LimitMergeOp.SumInto(tgt.id, src.id, tgt.limitMinor + src.limitMinor, tgt.carriedInMinor + src.carriedInMinor)
            }
        }
    }

    /** Allocated total per period before and after applying [ops]; used by tests and the closed-period assertion. */
    fun totalsAfter(limits: List<LimitRef>, ops: List<LimitMergeOp>): Map<String, Long> {
        val retired = ops.filterIsInstance<LimitMergeOp.SumInto>().map { it.sourceLimitId }.toSet()
        val bumped = ops.filterIsInstance<LimitMergeOp.SumInto>().associate { it.targetLimitId to it.newLimitMinor }
        return limits.filter { it.id !in retired }
            .groupBy { it.periodId }
            .mapValues { (_, rows) -> rows.sumOf { bumped[it.id] ?: it.limitMinor } }
    }
}
