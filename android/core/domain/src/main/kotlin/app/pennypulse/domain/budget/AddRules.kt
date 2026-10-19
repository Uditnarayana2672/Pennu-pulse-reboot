package app.pennypulse.domain.budget

import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money

enum class AddMode { EXPENSE, INCOME, TRANSFER }

/** The four "why this want" values (S-AD-8). */
enum class Why(val stored: String) {
    PLANNED("planned"),
    IMPULSE("impulse"),
    SOCIAL("social"),
    EMERGENCY("emergency"),
}

enum class Instrument(val stored: String) {
    CASH("cash"),
    DEBIT_CARD("debit_card"),
    CREDIT_CARD("credit_card"),
    UPI("upi"),
    NETBANKING("netbanking"),
    AUTO_DEBIT("auto_debit"),
}

/** Pure rules for the + page (S-AD-3, S-AD-7, S-AD-8, S-AD-13). */
object AddRules {
    const val GRID_TILES = 11

    /** Chosen bucket, else the category's default. Only expenses carry one. */
    fun effectiveBucket(mode: AddMode, categoryBucket: Bucket?, override: Bucket?): Bucket? =
        if (mode == AddMode.EXPENSE) override ?: categoryBucket else null

    /** "Why this want" shows only when the effective bucket is WANTS. */
    fun showWhy(effective: Bucket?): Boolean = effective == Bucket.WANTS

    /** S-AD-13. The wording lives in string resources; this says only WHAT the button means. */
    sealed interface SaveState {
        data class Ready(val mode: AddMode, val amount: Money) : SaveState

        data class Blocked(val reason: BlockReason) : SaveState
    }

    enum class BlockReason { PickCategory, EnterAmount, PickTwoAccounts }

    /** S-AD-13: the action and amount, or the reason the button is disabled. */
    fun saveState(mode: AddMode, amount: Money?, hasCategory: Boolean, fromId: String?, toId: String?): SaveState {
        val money = amount?.takeIf { it.minor > 0 }
        return when (mode) {
            AddMode.TRANSFER -> when {
                fromId == null || toId == null || fromId == toId -> SaveState.Blocked(BlockReason.PickTwoAccounts)
                money == null -> SaveState.Blocked(BlockReason.EnterAmount)
                else -> SaveState.Ready(mode, money)
            }
            else -> when {
                !hasCategory -> SaveState.Blocked(BlockReason.PickCategory)
                money == null -> SaveState.Blocked(BlockReason.EnterAmount)
                else -> SaveState.Ready(mode, money)
            }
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
