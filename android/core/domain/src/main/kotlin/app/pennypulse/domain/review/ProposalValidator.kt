package app.pennypulse.domain.review

import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import java.time.Clock
import java.time.LocalDate

/**
 * Checks proposed rows against what is on the phone now (LLD 07 §3). It never invents a value: anything it can't confirm is left
 * empty and flagged (PP-D50). Runs when a batch arrives, after every edit, and again just before saving (FC-46).
 */
class ProposalValidator(private val facts: ReviewFacts, private val suspicious: SuspiciousAmount, private val clock: Clock) {
    /** Checks the [Proposal.Log] rows; the other kinds pass through as they are until their writes by chat are built (P13 part G). */
    suspend fun validate(proposals: List<Proposal>): List<Proposal> {
        val today = LocalDate.now(clock)
        val categories = facts.categories()
        val accounts = facts.accounts().associateBy { it.id }
        val pendingByCategory = mutableMapOf<String, Long>()
        return proposals.map { row ->
            val raw = row as? Proposal.Log ?: return@map row
            var e = raw.copy(flags = raw.flags.filterValues { it == FieldFlag.GUESSED }, possibleDuplicate = false, preview = null)
            e = checkAmount(e)
            e = checkCategory(e, categories)
            e = checkAccount(e, accounts)
            val date = e.date
            if (date != null && date.isAfter(today)) e = e.copy(date = null).flag(EntryField.DATE, FieldFlag.EMPTY)
            val amount = e.amount
            val categoryId = e.categoryId
            if (amount != null) {
                e = e.copy(possibleDuplicate = facts.similarSince(amount, categoryId, today.minusDays(DUPLICATE_DAYS)))
            }
            if (amount != null && categoryId != null && e.mode == AddMode.EXPENSE) {
                if (EntryField.AMOUNT !in e.edited && suspicious.isSuspicious(amount, categoryId, e.note)) {
                    e = e.flag(EntryField.AMOUNT, FieldFlag.SUSPICIOUS)
                }
                val before = pendingByCategory[categoryId] ?: 0L
                pendingByCategory[categoryId] = before + amount.minor
                e = e.copy(preview = preview(categoryId, e.date ?: today, before + amount.minor))
            }
            e
        }
    }

    private fun checkAmount(e: Proposal.Log): Proposal.Log =
        if (e.amount == null || e.amount.minor !in 1..Money.MAX_ENTRY.minor) {
            e.copy(amount = null).flag(EntryField.AMOUNT, FieldFlag.EMPTY)
        } else {
            e
        }

    private fun checkCategory(
        e: Proposal.Log,
        categories: List<ReviewCategory>,
    ): Proposal.Log {
        val income = e.mode == AddMode.INCOME
        val usable = categories.filter { !it.archived && it.isIncome == income }
        e.categoryId?.let { id ->
            return if (usable.any { it.id == id }) e.copy(newCategoryName = null) else e.copy(categoryId = null).flag(EntryField.CATEGORY, FieldFlag.EMPTY)
        }
        val name = e.newCategoryName?.trim()?.takeIf { it.isNotEmpty() } ?: return e.flag(EntryField.CATEGORY, FieldFlag.EMPTY)
        val existing = usable.firstOrNull { it.name.equals(name, ignoreCase = true) }
        return if (existing != null) {
            e.copy(categoryId = existing.id, newCategoryName = null)
        } else {
            e.copy(newCategoryName = name).flag(EntryField.CATEGORY, FieldFlag.NEW_CATEGORY)
        }
    }

    private fun checkAccount(
        e: Proposal.Log,
        accounts: Map<String, ReviewAccount>,
    ): Proposal.Log {
        val id = e.accountId ?: return e
        val account = accounts[id]
        return if (account == null || account.archived) e.copy(accountId = null).flag(EntryField.ACCOUNT, FieldFlag.EMPTY) else e
    }

    private suspend fun preview(
        categoryId: String,
        on: LocalDate,
        batchMinor: Long,
    ): BudgetPreview? {
        val use = facts.categoryUse(categoryId, on) ?: return null
        if (use.limitMinor <= 0) return null
        val percent = ((use.spentMinor + batchMinor) * PERCENT / use.limitMinor).toInt()
        return if (percent >= WARN_FROM_PERCENT) BudgetPreview(use.categoryName, percent) else null
    }

    private fun Proposal.Log.flag(
        field: EntryField,
        flag: FieldFlag,
    ) = copy(flags = flags + (field to flag))

    companion object {
        /** FC-47: a batch never holds more rows than this; the rest go to a second batch. */
        const val MAX_ROWS = 15
        private const val DUPLICATE_DAYS = 3L
        private const val PERCENT = 100L

        /** The first budget warning line (S4-C2 default). */
        private const val WARN_FROM_PERCENT = 80
    }
}
