package app.pennypulse.domain.budget

import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money

enum class AddMode { EXPENSE, INCOME, TRANSFER }

/** Pure rules for the logger (S-AD-3, S-AD-13, P7 §0.2). */
object AddRules {
    const val GRID_TILES = 11

    /** What a save attempt finds missing (P7 §0.2.6). The button is never disabled; each of these marks its own field instead. */
    enum class Missing { AMOUNT, CATEGORY, ACCOUNT, TWO_ACCOUNTS }

    /** Expense and income need an amount, a category and an account; a transfer needs an amount and two different accounts. */
    fun missing(mode: AddMode, amount: Money?, categoryId: String?, accountId: String?, fromId: String?, toId: String?): Set<Missing> =
        buildSet {
            if (amount == null || amount.minor <= 0) add(Missing.AMOUNT)
            if (mode == AddMode.TRANSFER) {
                if (fromId == null || toId == null || fromId == toId) add(Missing.TWO_ACCOUNTS)
            } else {
                if (categoryId == null) add(Missing.CATEGORY)
                if (accountId == null) add(Missing.ACCOUNT)
            }
        }

    /** Transfer before/after balances for one side (S-AD-9). */
    fun after(balance: Money, amount: Money, isFrom: Boolean): Money = if (isFrom) balance - amount else balance + amount

    /** S-AD-4: pinned first, then by use, then `sort_order`; archived never; at most [GRID_TILES]. */
    fun entryGrid(items: List<CategoryWithStats>): List<Category> = picker(items, byUse = true).take(GRID_TILES)

    /** The full picker behind "Others": pinned first, then sort order (the comp's `catPickRows`), or by use for the grid. */
    fun picker(items: List<CategoryWithStats>, byUse: Boolean = false): List<Category> =
        items.filter { !it.category.archived }
            .sortedWith(
                compareByDescending<CategoryWithStats> { it.category.pinned }
                    .thenByDescending { if (byUse) it.stats.txnCount else 0 }
                    .thenBy { it.category.sortOrder ?: Int.MAX_VALUE }
                    .thenBy { it.category.name.lowercase() },
            )
            .map { it.category }
}
