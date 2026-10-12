package app.pennypulse.domain.budget

import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.time.LocalDate

enum class AddMode { EXPENSE, INCOME, TRANSFER }

/** The four "why this want" values (S-AD-8). */
enum class Why(val stored: String) {
    PLANNED("planned"),
    IMPULSE("impulse"),
    SOCIAL("social"),
    EMERGENCY("emergency"),
}

enum class Instrument(val stored: String, val label: String) {
    CASH("cash", "Cash"),
    DEBIT_CARD("debit_card", "Debit card"),
    CREDIT_CARD("credit_card", "Credit card"),
    UPI("upi", "UPI"),
    NETBANKING("netbanking", "Netbanking"),
    AUTO_DEBIT("auto_debit", "Auto-debit"),
}

/** Pure rules for the + page (S-AD-3, S-AD-7, S-AD-8, S-AD-13). */
object AddRules {
    const val GRID_TILES = 11

    /** Chosen bucket, else the category's default. Only expenses carry one. */
    fun effectiveBucket(mode: AddMode, categoryBucket: Bucket?, override: Bucket?): Bucket? =
        if (mode == AddMode.EXPENSE) override ?: categoryBucket else null

    /** "Why this want" shows only when the effective bucket is WANTS. */
    fun showWhy(effective: Bucket?): Boolean = effective == Bucket.WANTS

    sealed interface SaveState {
        data class Ready(val label: String) : SaveState

        data class Blocked(val reason: BlockReason, val label: String) : SaveState
    }

    enum class BlockReason { PickCategory, EnterAmount, PickTwoAccounts, PickAnAccount }

    /** S-AD-13: the label states the action and amount, or the reason it is disabled. */
    fun saveState(mode: AddMode, amount: Money?, hasCategory: Boolean, fromId: String?, toId: String?): SaveState {
        val money = amount?.takeIf { it.minor > 0 }
        return when (mode) {
            AddMode.TRANSFER -> when {
                fromId == null || toId == null || fromId == toId -> SaveState.Blocked(BlockReason.PickTwoAccounts, "Pick two different accounts")
                money == null -> SaveState.Blocked(BlockReason.EnterAmount, "Enter an amount")
                else -> SaveState.Ready("Transfer ${MoneyFormatter.format(money)}")
            }
            else -> when {
                !hasCategory -> SaveState.Blocked(BlockReason.PickCategory, "Pick a category")
                money == null -> SaveState.Blocked(BlockReason.EnterAmount, "Enter an amount")
                else -> SaveState.Ready((if (mode == AddMode.INCOME) "Add income " else "Save ") + MoneyFormatter.format(money))
            }
        }
    }

    /** S-AD-3: "today, 6:10 pm · Food" using the real clock time. */
    fun whenLine(date: LocalDate, today: LocalDate, timeLabel: String, categoryName: String?): String =
        (if (date == today) "today" else DateLabels.weekdayDayMonth(date)) + ", " + timeLabel + (categoryName?.let { " · $it" } ?: "")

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
