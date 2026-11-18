package app.pennypulse.domain.analysis

import app.pennypulse.domain.budget.BoardModel
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money

/** How close a limit is to being used up: under 80 %, from 80 % up to the limit, at or past the limit. */
enum class UsageTone { OK, NEAR, OVER }

/** One limited category on Analysis' "Budget used" card: the share of its own limit spent, so a big category can't dominate. */
data class BudgetUse(val categoryId: String, val name: String, val icon: String, val spent: Money, val limit: Money, val used: Percent, val tone: UsageTone)

object BudgetUsage {
    private val NEAR_FROM = Percent(800)
    private val OVER_FROM = Percent(1000)

    /** Every category with a positive effective limit, most used first (ties by name). Categories without a limit are left out. */
    fun rows(board: BoardModel): List<BudgetUse> =
        board.rows.mapNotNull { row ->
            val used = row.figures.spentPct ?: return@mapNotNull null
            BudgetUse(row.limit.categoryId, row.limit.name, row.limit.icon, row.figures.spent, row.figures.effective, used, tone(used))
        }.sortedWith(compareByDescending<BudgetUse> { it.used }.thenBy { it.name.lowercase() })

    fun tone(used: Percent): UsageTone =
        when {
            used >= OVER_FROM -> UsageTone.OVER
            used >= NEAR_FROM -> UsageTone.NEAR
            else -> UsageTone.OK
        }
}
