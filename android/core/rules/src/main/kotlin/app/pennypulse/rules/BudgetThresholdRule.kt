package app.pennypulse.rules

import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.rules.PostLogReader
import app.pennypulse.domain.rules.ThresholdMemory
import java.time.Clock
import java.time.Instant

/**
 * "Food now 82% used" (LLD 06 §4, Budget Threshold Warning.md, PP-D18, PP-D78). Fires only when this save CROSSES a threshold:
 * the share used was below it before the save and is at or over it after (before < t <= after), so a later entry past the line stays
 * quiet. Each crossing is remembered per category, period and threshold, so a limit changed mid-period cannot make it fire twice
 * (FC-41). A category without a limit never warns. If one save crosses 80 and 100 together, both are remembered and the higher shows.
 * The shares are compared as exact whole-number products: spent × 100 against threshold × limit, so no rounding decides a crossing.
 */
class BudgetThresholdRule(
    private val reader: PostLogReader,
    private val memory: ThresholdMemory,
    private val limits: BudgetWarningLimits,
    private val clock: Clock,
) : PostLogRule {
    override val priority = PRIORITY
    override val featureKey = FeatureKeys.SCREENS_ALL

    override suspend fun evaluate(ctx: PostLogContext): PostLogCard? {
        val saved = ctx.saved
        val categoryId = saved.categoryId
        if (saved.direction != TxnDirection.OUT || categoryId == null) return null
        val use = reader.categoryUseAfterSave(saved.id) ?: return null
        if (use.limitMinor <= 0) return null
        val after = use.spentMinor
        val before = after - saved.amountMinor
        val crossed = limits.thresholds().distinct().sorted().filter { t -> before * PERCENT < t * use.limitMinor && after * PERCENT >= t * use.limitMinor }
        if (crossed.isEmpty()) return null
        val now = Instant.now(clock)
        val fresh = crossed.filter { memory.claim(categoryId, use.periodId, it, now) }
        val top = fresh.maxOrNull() ?: return null
        return PostLogCard.Warning(use.categoryName, percent = (after * PERCENT / use.limitMinor).toInt(), threshold = top)
    }

    companion object {
        const val PRIORITY = 10
        private const val PERCENT = 100L
    }
}
