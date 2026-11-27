package app.pennypulse.core.actions.budget

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** One budgeted category: its effective limit (limit + carried in), what was spent, and what is left. */
data class CategoryBudgetStatus(val name: String, val limit: Money, val spent: Money, val left: Money)

data class BudgetStatusReport(val startsOn: LocalDate, val endsOn: LocalDate, val expectedIncome: Money, val categories: List<CategoryBudgetStatus>) {
    /** One category by name (any case), or every row when [category] is null. The v1 runner and the tool card narrow the same way. */
    fun forCategory(category: String?): BudgetStatusReport =
        if (category == null) this else copy(categories = categories.filter { it.name.equals(category, ignoreCase = true) })
}

/** One budgeted category's pace verdict, computed here so a model explains a conclusion instead of doing the sums (LLD 04 §5). */
data class CategoryPace(val name: String, val status: BudgetStatus, val spentPct: Percent?, val fixed: Boolean = false) {
    /** Running ahead of the period or past its limit. A fixed commitment is only ever here when paid above its limit (over plan). */
    val overPace: Boolean get() = status == BudgetStatus.OverPace || status == BudgetStatus.Breached
}

data class BudgetPaceReport(val periodElapsed: Percent, val categories: List<CategoryPace>) {
    /** `only: over_pace` and `category` (v1 `budget_tight` / `overspend_why`, and the tool card): the same filter for both runners. */
    fun narrow(overOnly: Boolean, category: String?): BudgetPaceReport = copy(
        categories = categories
            .filter { category == null || it.name.equals(category, ignoreCase = true) }
            .filter { !overOnly || it.overPace },
    )
}

/** One look at the board; screens observe the port instead (S1-C2). */
private suspend fun <O> BudgetBoardReader.once(
    periodId: String,
    report: (BoardView) -> O,
): PennyResult<O> = observeBoard(periodId).first()?.let { PennyResult.Ok(report(it)) } ?: PennyResult.Err(PennyError.NotFound)

/** `get_budget_status` (READ): limits and spend per category are PUBLIC; the period's expected income is CORE. Input: the period id. */
class GetBudgetStatusAction(private val reader: BudgetBoardReader) : Action<String, BudgetStatusReport> {
    override val spec =
        ActionSpec(
            NAME,
            ActionKind.READ,
            FeatureKey.READS_BASIC,
            lockSafe = false,
            outputFields =
            listOf(
                OutputField("starts_on", Sensitivity.PUBLIC),
                OutputField("ends_on", Sensitivity.PUBLIC),
                OutputField("expected_income", Sensitivity.CORE),
                OutputField("categories", Sensitivity.PUBLIC),
            ),
        )

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<BudgetStatusReport> =
        reader.once(input) { board ->
            BudgetStatusReport(
                board.span.startsOn,
                board.span.endsOn,
                board.model.header.expectedIncome,
                board.model.rows.map { CategoryBudgetStatus(it.limit.name, it.figures.effective, it.figures.spent, it.figures.remaining) },
            )
        }

    companion object {
        val NAME = ActionName("get_budget_status")
    }
}

/** `budget_pace` (READ): how far through the period we are, and each budgeted category's pace status. All PUBLIC. */
class BudgetPaceAction(private val reader: BudgetBoardReader) : Action<String, BudgetPaceReport> {
    override val spec =
        ActionSpec(
            NAME,
            ActionKind.READ,
            FeatureKey.READS_BASIC,
            lockSafe = false,
            outputFields = listOf(OutputField("period_elapsed", Sensitivity.PUBLIC), OutputField("categories", Sensitivity.PUBLIC)),
        )

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<BudgetPaceReport> =
        reader.once(input) { board ->
            BudgetPaceReport(board.model.header.pace, board.model.rows.map { CategoryPace(it.limit.name, it.figures.status, it.figures.spentPct, it.fixed) })
        }

    companion object {
        val NAME = ActionName("budget_pace")
    }
}
