package app.pennypulse.core.data.budget

import app.pennypulse.core.data.ClosedPeriodFreezer
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.Commitments
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.debt.DebtTypeRules
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money

internal const val DEFAULT_FLEX = 3

/**
 * A period's limits with their spend, flexibility (`override ?: category`, ADR-02) and bucket (frozen for closed periods).
 * The one query behind both the Budget page and Home, so the two can never disagree about a figure. Must run inside a transaction.
 */
internal suspend fun PennyDatabase.boardLimits(
    periodId: String,
    categories: Map<String, CategoryEntity>,
    today: String? = null,
    rules: BehaviourRules = BehaviourRules(),
): List<BoardLimit> {
    val recurring = phase2().recurringCategoryIds().toSet()
    val scheduled = debtDao().live().map { it.categoryId }.toSet()
    val spent = txnDao().spentByCategory(periodId).associate { it.categoryId to it.spentMinor }
    val spentToday = today?.let { txnDao().spentOnDayByCategory(periodId, it).associate { s -> s.categoryId to s.spentMinor } }.orEmpty()
    return budgetLimitDao().forPeriod(periodId).mapNotNull { l ->
        val c = categories[l.categoryId] ?: return@mapNotNull null
        val bucket = ClosedPeriodFreezer.bucketOf(l, c.defaultBucket?.let(Bucket::parse) ?: Bucket.NEEDS)
        // DT-C3: Debt is always flexibility 1, whatever an old row says.
        val flexibility = DebtTypeRules.flexibilityFor(bucket, l.flexibilityOverride ?: c.flexibility ?: DEFAULT_FLEX)!!
        BoardLimit(
            categoryId = c.id, name = c.name, icon = c.icon,
            bucket = bucket,
            flexibility = flexibility,
            limit = Money(l.limitMinor), carriedIn = Money(l.carriedInMinor), spent = Money(spent[c.id] ?: 0L), spentToday = Money(spentToday[c.id] ?: 0L),
            rollover = RolloverMode.parse(l.rollover),
            templateKey = c.templateKey,
            fixed = Commitments.isFixed(c.templateKey, flexibility, c.id in recurring, rules),
            // P18, Q5: a Debt row with a schedule is paid against what is due, not just "anything spent".
            dueAmount = if (c.id in scheduled) Money(l.limitMinor) else null,
        )
    }
}
