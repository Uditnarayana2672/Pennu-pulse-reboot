package app.pennypulse.core.actions.review

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.accounts.CreateAccountAction
import app.pennypulse.core.actions.budget.CopyBudgetsFromLastMonthAction
import app.pennypulse.core.actions.budget.SetBudgetAction
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.LimitChange
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal

/**
 * Saves the setup rows of a confirmed batch (P13 part G, AI-U06) in the order that makes the result right: new categories and accounts
 * first, then "same as last month", then the single limits, so a limit the person named wins over the copied one. Every write goes
 * through the [ActionExecutor] with the row as the confirmation, so the gate and each action's own rules apply (a limit on an income
 * category is refused there, ADR-05). The caller runs this inside the batch's one transaction: a refusal rolls all of it back.
 */
class ChatSetup(
    private val executor: ActionExecutor,
    private val periods: PeriodNavigator,
    /** Makes a category by name, the same way a logged row's new category is made. */
    private val categories: CategoryMaker,
) {
    private suspend fun createCategory(
        name: String,
        mode: AddMode,
        ctx: ActionContext,
    ) = categories.make(name, mode, ctx)

    suspend fun save(
        rows: List<Proposal>,
        ctxFor: (String) -> ActionContext,
    ): PennyResult<Unit> {
        val newCategories = rows.filterIsInstance<Proposal.CreateCategory>()
        val accounts = rows.filterIsInstance<Proposal.CreateAccount>()
        val copies = rows.filterIsInstance<Proposal.CopyBudgets>()
        val limits = rows.filterIsInstance<Proposal.SetLimit>()
        val created = mutableMapOf<String, String>()

        for (row in newCategories) {
            val mode = if (row.income) AddMode.INCOME else AddMode.EXPENSE
            when (val id = createCategory(row.name, mode, ctxFor(row.id))) {
                is PennyResult.Ok -> created[key(row.name)] = id.value
                is PennyResult.Err -> return id
            }
        }
        for (row in accounts) {
            val draft = AccountDraft(id = null, name = row.name, icon = ACCOUNT_ICON, type = row.type, balanceMinor = row.opening?.minor ?: 0L)
            val saved = executor.execute(CreateAccountAction.NAME, draft, ctxFor(row.id))
            if (saved is PennyResult.Err) return saved
        }
        // A limit for a category this batch does not create yet ("gym 2k" with no Gym) makes it first.
        for (row in limits) {
            val name = row.newCategoryName ?: continue
            if (row.categoryId == null && key(name) !in created) {
                when (val id = createCategory(name, AddMode.EXPENSE, ctxFor(row.id))) {
                    is PennyResult.Ok -> created[key(name)] = id.value
                    is PennyResult.Err -> return id
                }
            }
        }
        if (copies.isEmpty() && limits.isEmpty()) return PennyResult.Ok(Unit)
        val period = periods.prepareCurrent()
        for (row in copies) {
            val copied = executor.execute(CopyBudgetsFromLastMonthAction.NAME, periodOf(row.periodId, period), ctxFor(row.id))
            if (copied is PennyResult.Err) return copied
        }
        for (row in limits) {
            val categoryId =
                row.categoryId ?: row.newCategoryName?.let { created[key(it)] }
                    ?: return PennyResult.Err(PennyError.Validation(mapOf(FIELD to LIMIT_NO_CATEGORY)))
            val amount = row.amount ?: return PennyResult.Err(PennyError.Validation(mapOf(FIELD to LIMIT_NO_AMOUNT)))
            val set = executor.execute(
                SetBudgetAction.NAME,
                LimitChange(LimitKey(periodOf(row.periodId, period), categoryId), amount, rollover = null, flexibility = null),
                ctxFor(row.id),
            )
            if (set is PennyResult.Err) return set
        }
        return PennyResult.Ok(Unit)
    }

    /** A row names its own period (a plan for next month), else the one holding today. */
    private fun periodOf(named: String?, current: String) = named ?: current

    private fun key(name: String) = name.trim().lowercase()

    companion object {
        const val FIELD = "review"
        const val LIMIT_NO_CATEGORY = "review_limit_no_category"
        const val LIMIT_NO_AMOUNT = "review_limit_no_amount"
        private const val ACCOUNT_ICON = "tabler:building-bank"
    }
}
