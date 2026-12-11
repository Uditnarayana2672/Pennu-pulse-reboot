package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.actions.analysis.AccountSpend
import app.pennypulse.core.actions.analysis.CategoryTrend
import app.pennypulse.core.actions.analysis.Comparison
import app.pennypulse.core.actions.analysis.DaySpending
import app.pennypulse.core.actions.analysis.IncomeReport
import app.pennypulse.core.actions.analysis.RankedCategory
import app.pennypulse.core.actions.analysis.SavingsReport
import app.pennypulse.core.actions.analysis.SpendingReport
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.BudgetStatusReport
import app.pennypulse.core.actions.budget.DaysLeftReport
import app.pennypulse.core.actions.budget.SafeToSpendReport
import app.pennypulse.core.actions.records.LoggingGaps
import app.pennypulse.core.actions.records.TransactionHit
import app.pennypulse.core.actions.review.LearnedItem
import app.pennypulse.core.actions.review.NoSpendDays
import app.pennypulse.core.actions.review.OpenProposals
import app.pennypulse.core.actions.review.StreakStatus
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money
import java.io.File
import kotlinx.serialization.json.JsonPrimitive

private val period = textArg("period", "Budget period id or this/last (salary day to the day before the next salary day)", "this")
private val category = textArg("category", "Category id or name")
private val categoryField = text("category", "Category name")

internal val READ_DEFINITIONS =
    ledgerDefinitions() + analysisDefinitions() + trendDefinitions() + budgetDefinitions() + recordsDefinitions() + catalogDefinitions() +
        planDefinitions() + behaviourDefinitions() + affordDefinitions()

private fun analysisDefinitions() = mapOf(
    "get_spending" to definition<SpendingReport>(
        Toolset.ANALYSIS,
        "Total expenses in a budget period, optionally in one category",
        listOf(period, category),
        fields = listOf(money("spent", "Expenses in the requested period"), categoryField),
        fact = "Expenses total {spent}",
    ) {
        field("spent" to it.spent, "category" to it.category)
    },
    "get_income" to definition<IncomeReport>(
        Toolset.ANALYSIS,
        "Income received in a budget period, with a category breakdown",
        listOf(period),
        fields = listOf(money("total", "Total income received")),
        rows = listOf(text("category", "Income category", "categories", Sensitivity.PUBLIC), money("income", "Income in this category", "categories")),
        fact = "Income totals {total}",
    ) {
        field("total" to it.total)
        it.categories.forEach { (name, income) -> row("category" to name, "income" to income) }
        empty = it.categories.isEmpty() && it.total.isZero
    },
    "top_categories" to definition<List<RankedCategory>>(
        Toolset.CATEGORIES,
        "Top expense categories by amount in a budget period",
        listOf(period, integerArg("count", "Number of categories", 3, 1, 10)),
        rows = listOf(
            text("category", "Expense category", "categories"),
            money("spent", "Category expenses", "categories"),
            percent("share", "Share of period expenses", "categories"),
        ),
    ) { ranks ->
        ranks.forEach { row("category" to it.name, "spent" to it.spent, "share" to it.shareHundredths) }
    },
    "compare_months" to definition<Comparison>(
        Toolset.ANALYSIS,
        "Compare expenses between two budget periods",
        listOf(
            period.copy(name = "period_a", default = JsonPrimitive("last")),
            period.copy(name = "period_b"),
            category,
        ),
        fields = listOf(
            categoryField,
            money("spent_a", "Earlier expenses"),
            money("spent_b", "Later expenses"),
            money("change", "Later minus earlier"),
            percent("change_pct", "Change relative to earlier expenses"),
            text("trend", "Direction of change"),
        ),
        fact = "Expenses changed from {spent_a} to {spent_b}",
    ) {
        field(
            "category" to it.category,
            "spent_a" to it.spentA,
            "spent_b" to it.spentB,
            "change" to it.change,
            "change_pct" to it.changeTenths?.toLong()?.times(10),
            "trend" to it.trend.name.lowercase(),
        )
    },
    "savings_this_month" to definition<SavingsReport>(
        Toolset.ANALYSIS,
        "Income minus expenses in a budget period",
        listOf(period),
        fields = listOf(money("saved", "Saved amount, negative when expenses exceed income"), percent("saved_of_income", "Share of income saved")),
        fact = "Net savings total {saved}",
    ) {
        field("saved" to it.saved, "saved_of_income" to it.savedOfIncome?.tenths?.toLong()?.times(10))
    },
    "spending_by_account" to definition<List<AccountSpend>>(
        Toolset.ACCOUNTS,
        "Break down budget-period expenses by account",
        listOf(period),
        rows = listOf(account("account", "Account placeholder"), money("spent", "Expenses from this account")),
    ) { spends ->
        spends.forEach { row("account" to AccountValue(it.name), "spent" to it.spent) }
    },
)

private fun trendDefinitions() = mapOf(
    "spending_by_day" to definition<DaySpending>(
        Toolset.ANALYSIS,
        "Daily expenses and weekday versus weekend averages in a budget period",
        listOf(period),
        fields = listOf(
            money("spent", "Period expenses"),
            count("days_passed", "Elapsed days"),
            money("average_per_day", "Average per elapsed day"),
            money("weekday_average", "Average per elapsed weekday"),
            money("weekend_average", "Average per elapsed weekend day"),
            date("busiest_day", "Date with most expenses"),
        ),
        rows = listOf(date("date", "Local date", "days"), money("amount", "Expenses on this date", "days")),
        fact = "{spent} over {days_passed} elapsed days",
    ) {
        field(
            "spent" to it.spent,
            "days_passed" to it.daysPassed,
            "average_per_day" to it.averagePerDay,
            "weekday_average" to it.weekdayAverage,
            "weekend_average" to it.weekendAverage,
            "busiest_day" to it.busiestDay,
        )
        it.days.forEach { (day, spent) -> row("date" to day, "amount" to spent) }
    },
    "category_trend" to definition<CategoryTrend>(
        Toolset.ANALYSIS,
        "Expense trend across budget periods, optionally in one category",
        listOf(category, integerArg("months", "Number of periods", 6, 2, 12)),
        fields = listOf(
            categoryField,
            money("previous_average", "Average over earlier closed periods"),
            money("last_complete", "Expenses in the latest closed period"),
            money("this_so_far", "Current expenses so far", "points"),
            text("trend", "Direction across completed periods"),
        ),
        rows = listOf(date("starts_on", "Budget-period start", "points"), money("spent", "Expenses in the period", "points")),
        fact = "Earlier periods averaged {previous_average}",
    ) {
        field(
            "category" to it.category,
            "previous_average" to it.previousAverage,
            "last_complete" to it.lastComplete,
            "this_so_far" to it.thisSoFar,
            "trend" to it.trend?.name?.lowercase(),
        )
        it.points.forEach { (day, amount) -> row("starts_on" to day, "spent" to amount) }
        empty = it.points.isEmpty()
    },
)

private fun budgetDefinitions() = mapOf(
    "get_budget_status" to definition<BudgetStatusReport>(
        Toolset.BUDGETS,
        "Limits, spending and amount left by category in a budget period",
        listOf(period, category),
        fields = listOf(
            date("starts_on", "First day of budget period"),
            date("ends_on", "Last day of budget period"),
            money("expected_income", "Planned income for the period"),
        ),
        rows = listOf(
            text("category", "Category with a limit", "categories"),
            money("limit", "Effective limit", "categories"),
            money("spent", "Amount used", "categories"),
            money("left", "Limit minus spending", "categories"),
        ),
        fact = "{count} category limits from {starts_on} through {ends_on}",
        empty = "No category limits",
    ) {
        field("starts_on" to it.startsOn, "ends_on" to it.endsOn, "expected_income" to it.expectedIncome)
        it.categories.forEach { row("category" to it.name, "limit" to it.limit, "spent" to it.spent, "left" to it.left) }
        empty = it.categories.isEmpty()
    },
    "budget_pace" to definition<BudgetPaceReport>(
        Toolset.BUDGETS,
        "Budget pace and over-pace categories. Fixed commitments (EMI, rent, bills) are Paid or Due, never over pace",
        listOf(period, category, textArg("only", "over_pace keeps only categories over pace or past their limit", "all", choices = listOf("all", "over_pace"))),
        fields = listOf(percent("period_elapsed", "How much of the period has elapsed")),
        rows = listOf(
            text("category", "Category with a limit", "categories"),
            text("status", "OverPace, OnPace, UnderPace, Breached, Paid or Due", "categories"),
            percent("spent_pct", "Share of the limit spent", "categories"),
            flag("fixed", "A fixed commitment: paid or due, not paced", "categories"),
        ),
        fact = "Pace checked across {count} limits",
        empty = "No category limits",
    ) {
        field("period_elapsed" to it.periodElapsed.tenths.toLong() * 10)
        it.categories.forEach {
            row("category" to it.name, "status" to it.status.name, "spent_pct" to it.spentPct?.tenths?.toLong()?.times(10), "fixed" to it.fixed)
        }
        empty = it.categories.isEmpty()
    },
    "safe_to_spend" to definition<SafeToSpendReport>(
        Toolset.BUDGETS,
        "Safe-to-spend today, with an optional affordability check",
        listOf(textArg("amount", "Amount candidate id or money ref")),
        fields = listOf(
            money("today", "Today's safe-to-spend"),
            money("left_today", "Safe-to-spend after today's spending"),
            money("spent_today", "Flexible spending today"),
            money("ahead", "Amount ahead of pace"),
            text("band", "Whether the supplied amount fits"),
        ),
        fact = "Safe-to-spend left today is {left_today}",
        empty = "No budget for safe-to-spend",
    ) {
        field(
            "today" to it.today,
            "left_today" to it.leftToday,
            "spent_today" to it.spentToday,
            "ahead" to it.ahead,
            "band" to it.band?.name?.lowercase(),
        )
    },
    "days_left_in_period" to definition<DaysLeftReport>(
        Toolset.BUDGETS,
        "Days remaining and budget left in a budget period",
        listOf(period),
        fields = listOf(
            date("starts_on", "Period start"),
            date("ends_on", "Period end"),
            count("total", "Length in days"),
            count("elapsed", "Elapsed days"),
            count("left", "Days left"),
            money("budget_left", "Budget remaining"),
            money("per_day_left", "Budget remaining per day"),
        ),
        fact = "{left} days left through {ends_on}",
    ) {
        field(
            "starts_on" to it.startsOn,
            "ends_on" to it.endsOn,
            "total" to it.total,
            "elapsed" to it.elapsed,
            "left" to it.left,
            "budget_left" to it.budgetLeft,
            "per_day_left" to it.perDayLeft,
        )
    },
)

private fun recordsDefinitions() = mapOf(
    "search_transactions" to hits(
        "Find entries matching a phrase in the note, category or account",
        listOf(period, textArg("words", "Search text", required = true)),
    ),
    "biggest_entries" to hits("Largest expenses in one budget period", listOf(period, category, integerArg("count", "Number of entries", 5, 1, 10))),
    "last_entries" to hits("Recently saved entries in this or the previous budget period", listOf(integerArg("count", "Number of entries", 5, 1, 10))),
    "unusual_entries" to hits("Expenses unusually large for their category", listOf(period)),
    "logging_gaps" to definition<LoggingGaps>(
        Toolset.RECORDS,
        "Days without a logged entry after logging began in the budget period",
        listOf(period),
        fields = listOf(date("checked_from", "First checked date"), date("checked_to", "Last checked date"), count("logged_days", "Days with entries")),
        rows = listOf(date("date", "Date with no entry", "gaps")),
        fact = "{count} gaps in the checked dates",
        empty = "No logging history in this period",
    ) {
        field("checked_from" to it.checkedFrom, "checked_to" to it.checkedTo, "logged_days" to it.loggedDays)
        it.gaps.forEach { day -> row("date" to day) }
        empty = it.checkedFrom == null
    },
    "no_spend_days" to definition<NoSpendDays>(
        Toolset.RECORDS,
        "Days with no spending in a budget period",
        listOf(period),
        fields = listOf(count("count", "No-spend days"), date("from", "First checked date"), date("to", "Last checked date")),
        fact = "{count} no-spend days from {from} through {to}",
    ) { field("count" to it.count, "from" to it.from, "to" to it.to) },
)

private fun catalogDefinitions() = mapOf(
    "list_categories" to definition<List<CategoryWithStats>>(
        Toolset.CATEGORIES,
        "List expense or income categories and their usage",
        listOf(textArg("kind", "Category kind", "expense", choices = listOf("expense", "income"))),
        rows = listOf(
            id("id", "Category id"),
            text("name", "Category name"),
            text("bucket", "Budget bucket"),
            flag("archived", "Whether the category is archived"),
            count("usage", "Number of saved entries"),
        ),
    ) { categories ->
        categories.forEach {
            val c = it.category
            row("id" to c.id, "name" to c.name, "bucket" to c.bucket?.name?.lowercase(), "archived" to c.archived, "usage" to it.stats.txnCount)
        }
    },
    "list_accounts" to definition<List<AccountWithBalance>>(
        Toolset.ACCOUNTS,
        "List accounts and their derived balances",
        rows = listOf(
            ToolField("id", ToolType.ACCOUNT, "Account placeholder", sensitivityOverride = Sensitivity.CORE),
            account("name", "Account placeholder"),
            text("type", "Account type"),
            flag("archived", "Whether the account is archived"),
            money("balance", "Derived balance"),
        ),
    ) { accounts ->
        accounts.forEach {
            val a = it.account
            val account = AccountValue(a.name, a.id)
            row("id" to account, "name" to account, "type" to a.type, "archived" to a.isArchived, "balance" to Money(it.balanceMinor))
        }
    },
    "get_balance" to definition<Long>(
        Toolset.ACCOUNTS,
        "Read one account's derived balance",
        listOf(textArg("account", "Account placeholder", required = true)),
        fields = listOf(money("balance", "Derived balance")),
        fact = "Account balance is {balance}",
    ) { field("balance" to Money(it)) },
    "list_open_proposals" to definition<OpenProposals>(
        Toolset.LEARNING,
        "Count pending proposals",
        fields = listOf(
            count("batches", "Open batches"),
            count("rows", "Pending proposals"),
            count("ready", "Proposals ready to save"),
        ),
        fact = "{rows} proposals waiting",
    ) { field("batches" to it.batches, "rows" to it.rows, "ready" to it.ready) },
    "list_learned" to definition<List<LearnedItem>>(
        Toolset.LEARNING,
        "List mappings learned from edits in review",
        rows = listOf(text("word", "Learned word"), text("target", "Learned target"), count("confirmations", "Times confirmed")),
    ) { learned ->
        learned.forEach { row("word" to it.word, "target" to it.target, "confirmations" to it.confirmations) }
    },
    "streak_status" to definition<StreakStatus>(
        Toolset.LEARNING,
        "Current streak and freezes remaining",
        fields = listOf(
            count("current", "Current streak in days"),
            count("longest", "Longest streak in days"),
            count("freezes_left", "Available automatic freezes"),
            flag("logged_today", "Manual entry logged today"),
        ),
        fact = "Current streak is {current} days",
    ) {
        field("current" to it.current, "longest" to it.longest, "freezes_left" to it.freezesLeft, "logged_today" to it.loggedToday)
    },
    "export_data" to definition<File>(
        Toolset.SETTINGS,
        "Prepare a local export file from Settings",
        listOf(textArg("format", "Export file format", required = true, choices = listOf("csv", "json"))),
        fields = listOf(text("file", "Local export file reference")),
        fact = "Export file is ready",
    ) { field("file" to it.path) },
)

private fun hits(purpose: String, args: List<ToolArgument>) = definition<List<TransactionHit>>(
    Toolset.RECORDS,
    purpose,
    args,
    rows = hitFields,
    fact = "{count} matching entries",
    empty = "No entries match",
) { hits ->
    hits.forEach {
        row(
            "id" to it.id,
            "date" to it.date,
            "direction" to it.direction,
            "amount" to it.amount,
            "category" to it.category,
            "note" to it.note,
            "account" to it.account?.let(::AccountValue),
        )
    }
}

internal val hitFields: List<ToolField> get() = listOf(
    id("id", "Saved entry id"),
    date("date", "Local date of the entry"),
    text("direction", "out, in or transfer"),
    money("amount", "Entry amount"),
    text("category", "Category name"),
    text("note", "Note as typed, quoted data"),
    account("account", "Account placeholder"),
)

internal fun textArg(key: String, meaning: String, default: String? = null, required: Boolean = false, choices: List<String> = emptyList()) =
    ToolArgument(key, "string", meaning, default?.let(::JsonPrimitive), required, choices)

internal fun integerArg(key: String, meaning: String, default: Int, min: Int, max: Int) =
    ToolArgument(key, "integer", meaning, JsonPrimitive(default), minimum = min, maximum = max)

internal fun text(key: String, meaning: String, source: String = key, sensitivity: Sensitivity? = null) =
    ToolField(key, ToolType.TEXT, meaning, source, sensitivity)

internal fun id(key: String, meaning: String, source: String = key) = ToolField(key, ToolType.ID, meaning, source)
internal fun date(key: String, meaning: String, source: String = key) = ToolField(key, ToolType.DATE, meaning, source)
internal fun money(key: String, meaning: String, source: String = key) = ToolField(key, ToolType.MONEY, meaning, source)
internal fun count(key: String, meaning: String, source: String = key) = ToolField(key, ToolType.COUNT, meaning, source)
internal fun percent(key: String, meaning: String, source: String = key) = ToolField(key, ToolType.PERCENT, meaning, source)
internal fun flag(key: String, meaning: String, source: String = key) = ToolField(key, ToolType.FLAG, meaning, source)
internal fun account(key: String, meaning: String) = ToolField(key, ToolType.ACCOUNT, meaning)
