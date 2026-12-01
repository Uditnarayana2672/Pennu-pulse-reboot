package app.pennypulse.domain.review

import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.money.Money
import java.time.Clock
import java.time.LocalDate

/**
 * Checks proposed rows against what is on the phone now (LLD 07 §3). It never invents a value: anything it can't confirm is left
 * empty and flagged (PP-D50). Runs when a batch arrives, after every edit, and again just before saving (FC-46).
 */
class ProposalValidator(private val facts: ReviewFacts, private val suspicious: SuspiciousAmount, private val clock: Clock) {
    private val schedule = DebtSchedule(clock)

    /**
     * Checks the [Proposal.Log] rows, the setup rows ([Proposal.CreateCategory]: "already there"; [Proposal.SetLimit]: a real expense
     * category and an amount in range) and passes the other kinds through as they are until their writes by chat are built (P13 part G).
     */
    suspend fun validate(proposals: List<Proposal>): List<Proposal> {
        val today = LocalDate.now(clock)
        val categories = facts.categories()
        val accounts = facts.accounts().associateBy { it.id }
        val pendingByCategory = mutableMapOf<String, Long>()
        return proposals.map { row ->
            if (row is Proposal.CreateCategory) return@map checkNewCategory(row, categories)
            if (row is Proposal.SetLimit) return@map checkLimit(row, categories)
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

    /** "add Gym" when a category with that name is already there: the row is kept, marked, and skipped on Save (AI-U06). */
    private fun checkNewCategory(
        row: Proposal.CreateCategory,
        categories: List<ReviewCategory>,
    ): Proposal.CreateCategory {
        val name = row.name.trim()
        val there = categories.any { !it.archived && it.isIncome == row.income && it.name.equals(name, ignoreCase = true) }
        val problems = row.debt?.problems(schedule).orEmpty()
        return row.copy(name = name, alreadyExists = there, debtProblems = problems)
    }

    /** A limit is for an existing expense category (income has no limit, ADR-05) and an amount in range; anything else is left empty. */
    private fun checkLimit(
        row: Proposal.SetLimit,
        categories: List<ReviewCategory>,
    ): Proposal.SetLimit {
        var e = row.copy(flags = row.flags.filterValues { it == FieldFlag.GUESSED })
        val id = e.categoryId
        if (id != null &&
            categories.none { it.id == id && !it.archived && !it.isIncome }
        ) {
            e = e.copy(categoryId = null).withFlag(EntryField.CATEGORY, FieldFlag.EMPTY)
        }
        // "gym 2k" when Gym already exists is a limit for that category, not a new one.
        val named = e.newCategoryName?.trim()
        if (e.categoryId == null && named != null) {
            categories.firstOrNull { !it.archived && !it.isIncome && it.name.equals(named, ignoreCase = true) }?.let {
                e =
                    e.copy(categoryId = it.id, newCategoryName = null)
            }
        }
        val amount = e.amount
        if (amount == null || amount.minor !in 1..Money.MAX_ENTRY.minor) e = e.copy(amount = null).withFlag(EntryField.AMOUNT, FieldFlag.EMPTY)
        return e
    }

    private fun Proposal.SetLimit.withFlag(
        field: EntryField,
        flag: FieldFlag,
    ) = copy(flags = flags + (field to flag))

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
