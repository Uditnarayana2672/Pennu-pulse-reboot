package app.pennypulse.core.actions.budget

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.IncomeSplitChange
import app.pennypulse.domain.budget.LimitChange
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.port.BudgetWriter
import app.pennypulse.domain.result.PennyResult

private fun write(name: ActionName, outputFields: List<OutputField> = emptyList()) =
    ActionSpec(name, ActionKind.WRITE, FeatureKey.SCREENS_ALL, lockSafe = false, outputFields = outputFields)

/** `set_budget` (LLD 04 §5): creates or updates one category's limit in one open period, flexibility as the period override (ADR-02). */
class SetBudgetAction(private val writer: BudgetWriter) : Action<LimitChange, Unit> {
    override val spec = write(NAME)

    override suspend fun run(
        input: LimitChange,
        ctx: ActionContext,
    ): PennyResult<Unit> = writer.setLimit(input)

    companion object {
        val NAME = ActionName("set_budget")
    }
}

/** `remove_limit`: the category moves to Not budgeted for that period only. */
class RemoveLimitAction(private val writer: BudgetWriter) : Action<LimitKey, Unit> {
    override val spec = write(NAME)

    override suspend fun run(
        input: LimitKey,
        ctx: ActionContext,
    ): PennyResult<Unit> = writer.clearLimit(input)

    companion object {
        val NAME = ActionName("remove_limit")
    }
}

/** `copy_budgets_from_last_month` (P7 §0.5.2). Input: the period to fill. Output: how many limits were copied. */
class CopyBudgetsFromLastMonthAction(private val writer: BudgetWriter) : Action<String, Int> {
    override val spec = write(NAME, listOf(OutputField("copied", Sensitivity.PUBLIC)))

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<Int> = writer.copyPlanFromPrevious(input)

    companion object {
        val NAME = ActionName("copy_budgets_from_last_month")
    }
}

/** `set_income_split` (S-BU-3, approved in Phase 0): this period's expected income and bucket split; the Settings baseline is untouched. */
class SetIncomeSplitAction(private val writer: BudgetWriter) : Action<IncomeSplitChange, Unit> {
    override val spec = write(NAME)

    override suspend fun run(
        input: IncomeSplitChange,
        ctx: ActionContext,
    ): PennyResult<Unit> = writer.setIncomeSplit(input)

    companion object {
        val NAME = ActionName("set_income_split")
    }
}
