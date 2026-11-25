package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.budget.PlanningFacts
import app.pennypulse.core.actions.budget.RecurringReport
import app.pennypulse.core.actions.budget.SuggestResult
import app.pennypulse.domain.budget.plan.Reason
import app.pennypulse.domain.money.Money
import kotlinx.serialization.json.JsonPrimitive

/** Tool cards of the three budget skills (LLD 22 §14.3). Every amount reaches the model as a reference; the phone fills it. */
internal fun planDefinitions(): Map<String, ToolDefinition> = mapOf(basisDefinition(), suggestDefinition(), recurringDefinition())

private const val PLAN_ROWS = 20

private val target = textArg("target_period", "The period the plan is for", "next", choices = listOf("this", "next"))
private val basis = textArg(
    "basis",
    "What to base it on: this_period (projected if unfinished), last_period, or avg_3 (mean of the last three finished periods)",
    "this_period",
    choices = listOf("this_period", "last_period", "avg_3"),
)

private fun id(key: String, meaning: String) = ToolField(key, ToolType.ID, meaning)

private fun basisDefinition(): Pair<String, ToolDefinition> = "budget_basis" to definition<PlanningFacts>(
    Toolset.BUDGETS,
    "What each category spent in the basis period, its average, one-offs, fixed or flexible, plus income and data depth",
    listOf(basis, target),
    fields = listOf(
        text("basis", "The basis used"),
        count("days_used", "Days of the basis period that have passed"),
        count("days_total", "Days in the basis period"),
        flag("projected", "The basis period is unfinished and was projected to its full length"),
        money("total_spent", "Total of the category spend"),
        money("income", "Income for the period, none when unknown"),
        money("savings", "Income minus total spend, none when income is unknown"),
        count("days_of_data", "Days with at least one entry"),
        count("periods_of_data", "Periods that have entries"),
        flag("thin_data", "Fewer than 10 days of data: ask before planning"),
        date("target_starts_on", "First day of the period being planned"),
        date("target_ends_on", "Last day of the period being planned"),
        flag("target_has_limits", "The period being planned already has limits: ask whether to replace or adjust"),
    ),
    rows = listOf(
        text("category", "Expense category"),
        id("category_id", "Category id to use when proposing a limit"),
        money("spent", "Spend in the basis, spikes left out and projected when unfinished"),
        money("average_3", "Average spend over the last three finished periods"),
        money("current_limit", "Limit now, none when absent"),
        flag("fixed", "A fixed cost: committed or a recurring bill"),
        text("rollover", "Rollover mode: none, carry or carry_capped"),
        text("trend", "up, down or same against the three-period average"),
        count("spike_count", "One-off entries set aside (more than three times the median)"),
        money("spike_total", "Total of those one-offs"),
    ),
    fact = "Basis: {days_used} of {days_total} days",
    empty = "No spending to base a plan on",
    maxRows = PLAN_ROWS,
) { facts ->
    val r = facts.basis
    field(
        "basis" to r.basis.name.lowercase(), "days_used" to r.daysUsed, "days_total" to r.daysTotal, "projected" to r.projected,
        "total_spent" to r.totalSpent, "income" to r.income, "savings" to r.savings, "days_of_data" to r.daysOfData,
        "periods_of_data" to r.periodsOfData, "thin_data" to r.thinData, "target_starts_on" to facts.targetPeriod.startsOn,
        "target_ends_on" to facts.targetPeriod.endsOn, "target_has_limits" to facts.targetHasLimits,
    )
    if (r.projected) fact("Based on ${r.daysUsed} of ${r.daysTotal} days, projected to the full period.")
    if (r.thinData) fact("Only ${r.daysOfData} days have entries.")
    r.rows.filter { it.hasHistory || it.currentLimit != null }.forEach { row ->
        row(
            "category" to row.name, "category_id" to row.categoryId, "spent" to row.spent, "average_3" to row.average3,
            "current_limit" to row.currentLimit, "fixed" to row.fixed, "rollover" to row.rollover.stored,
            "trend" to row.trend.name.lowercase(), "spike_count" to row.spikes.size,
            "spike_total" to row.spikes.takeIf { it.isNotEmpty() }?.let { spikes -> Money(spikes.sumOf { it.amount.minor }) },
        )
    }
    empty = r.rows.none { it.hasHistory }
}

private fun suggestDefinition(): Pair<String, ToolDefinition> = "suggest_limits" to definition<SuggestResult>(
    Toolset.BUDGETS,
    "Computed limits for the next plan: one per category, rounded, never below what is already spent, within income",
    listOf(
        textArg(
            "strategy",
            "same_as_basis, trim_overspend (over-limit categories back to their limit), save_more or average",
            "same_as_basis",
            choices = listOf("same_as_basis", "trim_overspend", "save_more", "average"),
        ),
        basis,
        target,
        textArg("save_more", "Amount candidate id or money ref to free up, for save_more"),
        textArg("savings_goal", "Amount candidate id or money ref to keep out of the limits"),
        ToolArgument("cut_category", "ids", "Category ids to cut by cut_percent"),
        integerArg("cut_percent", "Percent to cut those categories", 0, 0, 100),
        ToolArgument("keep", "ids", "Category ids that keep their current limit"),
        ToolArgument("include_spikes", "boolean", "Count one-offs as part of the basis", JsonPrimitive(false)),
    ),
    fields = listOf(
        money("total", "Sum of the suggested limits"),
        money("ceiling", "Income minus the savings goal, none when income is unknown"),
        flag("scaled_to_income", "Flexible limits were scaled down to fit income"),
        money("freed", "What the cuts freed, for save_more"),
        money("shortfall", "The part of the ask the cuts could not free"),
        text("no_history", "Categories with no history, given no limit"),
    ),
    rows = listOf(
        text("category", "Expense category"),
        id("category_id", "Category id to use when proposing"),
        money("limit", "Suggested limit; propose it as a reference"),
        percent("change", "Change against the basis spend"),
        text("reason", "Why: ${Reason.entries.joinToString { it.name.lowercase() }}"),
    ),
    fact = "{count} limits suggested, total {total}",
    empty = "No limits to suggest",
    maxRows = PLAN_ROWS,
) { result ->
    val s = result.suggestion
    field(
        "total" to s.total,
        "ceiling" to s.ceiling,
        "scaled_to_income" to s.scaledToIncome,
        "freed" to s.freed,
        "shortfall" to s.shortfall,
        "no_history" to s.noHistory.takeIf { it.isNotEmpty() }?.joinToString(),
    )
    if (s.scaledToIncome) fact("Limits were scaled down to fit income.")
    s.rows.forEach {
        row(
            "category" to it.name,
            "category_id" to it.categoryId,
            "limit" to it.limit,
            "change" to it.changeBasisPoints,
            "reason" to it.reason.name.lowercase(),
        )
    }
    empty = s.rows.isEmpty()
}

private fun recurringDefinition(): Pair<String, ToolDefinition> = "recurring_detector" to definition<RecurringReport>(
    Toolset.BUDGETS,
    "Bills that come back every period: same category and wording, a similar amount, in at least two periods",
    fields = emptyList(),
    rows = listOf(
        text("category", "Expense category"),
        text("label", "What the bill is called"),
        money("typical", "Typical amount"),
        count("periods_seen", "Periods the bill appeared in"),
    ),
    fact = "{count} recurring bills found",
    empty = "No recurring bills found",
    maxRows = PLAN_ROWS,
) { report ->
    report.items.forEach {
        row(
            "category" to (report.categoryNames[it.categoryId] ?: it.categoryId),
            "label" to it.label.ifBlank { null },
            "typical" to it.typical,
            "periods_seen" to it.periodsSeen,
        )
    }
    empty = report.items.isEmpty()
}
