package app.pennypulse.core.ai.workflow

import app.pennypulse.core.actions.accounts.ListAccountsAction
import app.pennypulse.core.actions.analysis.AccountSpend
import app.pennypulse.core.actions.analysis.CategoryTrend
import app.pennypulse.core.actions.analysis.CategoryTrendAction
import app.pennypulse.core.actions.analysis.CompareMonthsAction
import app.pennypulse.core.actions.analysis.CompareQuery
import app.pennypulse.core.actions.analysis.Comparison
import app.pennypulse.core.actions.analysis.DaySpending
import app.pennypulse.core.actions.analysis.GetSpendingAction
import app.pennypulse.core.actions.analysis.RankedCategory
import app.pennypulse.core.actions.analysis.SavingsReport
import app.pennypulse.core.actions.analysis.SavingsThisMonthAction
import app.pennypulse.core.actions.analysis.SpendingByAccountAction
import app.pennypulse.core.actions.analysis.SpendingByDayAction
import app.pennypulse.core.actions.analysis.SpendingQuery
import app.pennypulse.core.actions.analysis.SpendingReport
import app.pennypulse.core.actions.analysis.TopCategoriesAction
import app.pennypulse.core.actions.analysis.TopCategoriesQuery
import app.pennypulse.core.actions.analysis.Trend
import app.pennypulse.core.actions.analysis.TrendQuery
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.BudgetStatusReport
import app.pennypulse.core.actions.budget.DaysLeftInPeriodAction
import app.pennypulse.core.actions.budget.DaysLeftReport
import app.pennypulse.core.actions.budget.GetBudgetStatusAction
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SafeToSpendQuery
import app.pennypulse.core.actions.budget.SafeToSpendReport
import app.pennypulse.core.actions.budget.SpendBand
import app.pennypulse.core.actions.records.BiggestEntriesAction
import app.pennypulse.core.actions.records.BiggestQuery
import app.pennypulse.core.actions.records.LoggingGaps
import app.pennypulse.core.actions.records.LoggingGapsAction
import app.pennypulse.core.actions.records.SearchQuery
import app.pennypulse.core.actions.records.SearchTransactionsAction
import app.pennypulse.core.actions.records.TransactionHit
import app.pennypulse.core.actions.records.UnusualEntriesAction
import app.pennypulse.core.actions.review.LearnedItem
import app.pennypulse.core.actions.review.ListLearnedAction
import app.pennypulse.core.actions.review.ListOpenProposalsAction
import app.pennypulse.core.actions.review.NoSpendDays
import app.pennypulse.core.actions.review.NoSpendDaysAction
import app.pennypulse.core.actions.review.OpenProposals
import app.pennypulse.core.actions.review.StreakStatus
import app.pennypulse.core.actions.review.StreakStatusAction
import app.pennypulse.core.ai.privacy.FieldValue
import app.pennypulse.core.ai.privacy.PlaceholderType
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money

/** One action call: [input] goes to the action; [extra] stays with the binding (a category or filter it narrows the result by). */
data class Call(val input: Any?, val extra: Any? = null)

/**
 * How a workflow step calls a read action (LLD 21 §10.3): [call] turns the step's arguments into the action's input (null when the
 * period asked for does not exist), [output] turns its result into values, fields and chart series. Comparisons and conclusions stay
 * inside the actions (LLD 04 §5); a binding only picks, filters and formats. [notFound] is what an action's NotFound means here.
 */
interface Binding {
    val notFound: EmptyReason get() = EmptyReason.NO_DATA

    suspend fun call(a: StepArgs): Call?

    fun output(
        result: Any?,
        extra: Any?,
        o: OutputBuilder,
    )
}

private inline fun <reified O> binding(
    noun: EmptyReason = EmptyReason.NO_DATA,
    crossinline input: suspend (StepArgs) -> Any?,
    crossinline output: (O, OutputBuilder) -> Unit,
): Binding =
    object : Binding {
        override val notFound = noun

        override suspend fun call(a: StepArgs): Call? = input(a)?.let(::Call)

        override fun output(
            result: Any?,
            extra: Any?,
            o: OutputBuilder,
        ) = output(result as O, o)
    }

private inline fun <reified O, reified E> narrowed(
    noun: EmptyReason,
    crossinline call: suspend (StepArgs) -> Call?,
    crossinline output: (O, E, OutputBuilder) -> Unit,
): Binding =
    object : Binding {
        override val notFound = noun

        override suspend fun call(a: StepArgs): Call? = call(a)

        override fun output(
            result: Any?,
            extra: Any?,
            o: OutputBuilder,
        ) = output(result as O, extra as E, o)
    }

private fun pct(p: Percent?): Int? = p?.let { Format.whole(Percent(maxOf(0, it.tenths))) }

private fun hitsTable(
    o: OutputBuilder,
    hits: List<TransactionHit>,
) {
    o.series("entries", "amount", hits.map { "${it.category ?: "—"} · ${Format.day(it.date)}" to it.amount.minor })
    hits.firstOrNull()?.let {
        o.money("top_amount", "amount", it.amount)
        o.text("top_category", "category", it.category ?: "")
        o.text("top_date", "date", Format.day(it.date))
    }
    o.count("count", "id", hits.size.toLong())
}

/** Every action a workflow may name, by its frozen name. Reads only: a write the user asks for becomes a proposal, never a step. */
object WorkflowBindings {
    private val all: Map<String, Binding> =
        mapOf(
            GetSpendingAction.NAME.value to binding<SpendingReport>(input = { a -> a.period()?.let { SpendingQuery(it, a.category()) } }) { r, o ->
                o.money("spent", "spent", r.spent)
                r.category?.let { o.text("category", "category", it) } ?: run { o.variant = "all" }
                o.series("spent", "spent", listOf((r.category ?: "Total") to r.spent.minor))
                if (r.spent.isZero) o.empty = EmptyReason.NO_DATA
                o.summary = Format.money(r.spent)
            },
            GetBudgetStatusAction.NAME.value to narrowed<BudgetStatusReport, String?>(
                EmptyReason.NO_BUDGET,
                call = { a -> a.period()?.let { Call(it, a.category()) } },
            ) { r, category, o ->
                val rows = if (category == null) r.categories else r.categories.filter { it.name.equals(category, ignoreCase = true) }
                if (rows.isEmpty()) {
                    o.empty = EmptyReason.NO_BUDGET
                    o.summary = "no limit"
                    return@narrowed
                }
                o.series("progress", "categories", rows.map { it.name to (if (it.limit.minor > 0) it.spent.minor * PERCENT_UNIT / it.limit.minor else 0L) })
                if (rows.size == 1) {
                    val row = rows.single()
                    o.text("category", "categories", row.name)
                    o.money("limit", "categories", row.limit)
                    o.money("spent", "categories", row.spent)
                    o.money("left", "categories", Money(maxOf(0L, row.left.minor)))
                    o.money("over", "categories", Money(maxOf(0L, -row.left.minor)))
                    if (row.limit.minor > 0) o.value("used_pct", "categories", FieldValue.Percent((row.spent.minor * HUNDRED / row.limit.minor).toInt()))
                    o.variant = if (row.left.isNegative) "over" else null
                } else {
                    o.count("count", "categories", rows.size.toLong())
                    o.money("total_left", "categories", Money(rows.sumOf { maxOf(0L, it.left.minor) }))
                    o.count("over_count", "categories", rows.count { it.left.isNegative }.toLong())
                    o.variant = "all"
                }
                o.summary = "${rows.size} limits"
            },
            BudgetPaceAction.NAME.value to narrowed<BudgetPaceReport, PaceFilter>(
                EmptyReason.NO_BUDGET,
                call = { a -> a.period()?.let { Call(it, PaceFilter(a.text("only") == "over_pace", a.category())) } },
            ) { r, filter, o ->
                if (r.categories.isEmpty()) {
                    o.empty = EmptyReason.NO_BUDGET
                    return@narrowed
                }
                val rows = r.categories
                    .filter { filter.category == null || it.name.equals(filter.category, ignoreCase = true) }
                    .filter { !filter.overOnly || it.status == BudgetStatus.OverPace || it.status == BudgetStatus.Breached }
                o.series("progress", "categories", rows.map { it.name to (it.spentPct?.tenths?.toLong()?.coerceAtLeast(0L) ?: 0L) * TEN })
                o.count("count", "categories", rows.size.toLong())
                o.text("names", "categories", rows.take(NAMES).joinToString(", ") { it.name })
                o.value("elapsed", "period_elapsed", FieldValue.Percent(Format.whole(r.periodElapsed)))
                rows.singleOrNull()?.let { row ->
                    o.text("category", "categories", row.name)
                    pct(row.spentPct)?.let { o.value("used_pct", "categories", FieldValue.Percent(it)) }
                    o.text("status", "categories", row.status.name)
                }
                o.variant = if (rows.isEmpty()) "none" else null
                o.summary = "${rows.size} of ${r.categories.size}"
            },
            TopCategoriesAction.NAME.value to
                binding<List<RankedCategory>>(input = { a -> a.period()?.let { TopCategoriesQuery(it, a.int("count", DONUT)) } }) { r, o ->
                    if (r.isEmpty()) o.empty = EmptyReason.NO_DATA
                    o.series("categories", "categories", r.map { it.name to it.spent.minor })
                    r.firstOrNull()?.let {
                        o.text("top_category", "categories", it.name)
                        o.money("top_amount", "categories", it.spent)
                        o.value("top_share", "categories", FieldValue.Percent((it.shareHundredths + HALF_HUNDRED) / HUNDRED.toInt()))
                    }
                    o.count("count", "categories", r.size.toLong())
                    o.summary = r.firstOrNull()?.name ?: "nothing"
                },
            CompareMonthsAction.NAME.value to binding<Comparison>(input = { a ->
                val from = a.period("periodA") ?: return@binding null
                val to = a.period("periodB") ?: return@binding null
                CompareQuery(from, to, a.category())
            }) { r, o ->
                o.money("spent_before", "spent_a", r.spentA)
                o.money("spent_now", "spent_b", r.spentB)
                o.money("change", "change", r.change.abs())
                r.changeTenths?.let { o.value("change_pct", "change_pct", FieldValue.Percent((Math.abs(it) + HALF) / TEN)) }
                r.category?.let { o.text("category", "category", it) }
                o.series("months", "spent_b", listOf("before" to r.spentA.minor, "now" to r.spentB.minor))
                o.variant = when (r.trend) {
                    Trend.UP -> "up"
                    Trend.DOWN -> "down"
                    Trend.SAME -> "same"
                }
                if (r.spentA.isZero && r.spentB.isZero) o.empty = EmptyReason.NO_DATA
                o.summary = "${Format.money(r.spentA)} → ${Format.money(r.spentB)}"
            },
            SavingsThisMonthAction.NAME.value to narrowed<SavingsReport, String>(
                EmptyReason.NO_DATA,
                call = { a -> a.period()?.let { Call(it, a.text("period") ?: StepArgs.THIS) } },
            ) { r, period, o ->
                o.money("saved", "saved", r.saved.abs(), PlaceholderType.RESULT)
                r.savedOfIncome?.let { o.value("saved_pct", "saved_of_income", FieldValue.Percent(Format.whole(Percent(Math.abs(it.tenths))))) }
                o.series("saved", "saved", listOf(period to r.saved.minor))
                o.variant = when {
                    r.saved.isNegative -> "negative"
                    r.savedOfIncome != null -> "share"
                    else -> null
                }
                if (r.saved.isZero && r.savedOfIncome == null) o.empty = EmptyReason.NO_DATA
                o.summary = if (r.saved.isNegative) "overspent" else "saved"
            },
            ListAccountsAction.NAME.value to binding<List<AccountWithBalance>>(input = { Unit }) { r, o ->
                val live = r.filter { !it.account.isArchived }
                if (live.isEmpty()) o.empty = EmptyReason.NO_DATA
                o.series("accounts", "balance", live.map { it.account.name to it.balanceMinor })
                o.money("total", "balance", Money(live.sumOf { it.balanceMinor }), PlaceholderType.BALANCE)
                o.count("count", "name", live.size.toLong())
                o.summary = "${live.size} accounts"
            },
            SafeToSpendAction.NAME.value to binding<SafeToSpendReport>(EmptyReason.NO_BUDGET, input = { a -> SafeToSpendQuery(a.money("amount")) }) { r, o ->
                o.money("today", "today", r.today, PlaceholderType.SPENDABLE)
                o.money("left_today", "left_today", Money(maxOf(0L, r.leftToday.minor)), PlaceholderType.SPENDABLE)
                o.money("spent_today", "spent_today", r.spentToday)
                o.money("ahead", "ahead", r.ahead.abs(), PlaceholderType.SPENDABLE)
                // The verdict is public and computed by the action. The cloud only ever sees today's figures as placeholders, so without
                // this it could not say whether the amount fits, and would have to guess (review fix: can_i_spend).
                r.band?.let { o.text("band", "band", if (it == SpendBand.WITHIN_TODAY) "within" else "over") }
                o.series("stat", "left_today", listOf("left_today" to r.leftToday.minor))
                o.variant = when {
                    r.band == SpendBand.WITHIN_TODAY -> "within"
                    r.band == SpendBand.OVER_TODAY -> "over"
                    r.leftToday.isNegative -> "overspent"
                    else -> null
                }
                o.summary = "safe-to-spend read"
            },
            DaysLeftInPeriodAction.NAME.value to binding<DaysLeftReport>(input = { a -> a.period() }) { r, o ->
                o.count("left", "left", r.left.toLong())
                o.count("elapsed", "elapsed", r.elapsed.toLong())
                o.count("total", "total", r.total.toLong())
                o.money("budget_left", "budget_left", r.budgetLeft)
                o.money("per_day_left", "per_day_left", r.perDayLeft)
                o.text("ends_on", "ends_on", Format.day(r.endsOn))
                o.series("stat", "per_day_left", listOf("per_day" to r.perDayLeft.minor))
                o.variant = if (r.budgetLeft.isZero) "no_budget" else null
                o.summary = "${r.left} days left"
            },
            SpendingByAccountAction.NAME.value to binding<List<AccountSpend>>(input = { a -> a.period() }) { r, o ->
                if (r.isEmpty()) o.empty = EmptyReason.NO_DATA
                o.series("accounts", "account", r.map { it.name to it.spent.minor })
                r.firstOrNull()?.let {
                    o.text("top_account", "account", it.name)
                    o.money("top_amount", "spent", it.spent)
                }
                o.count("count", "spent", r.size.toLong())
                o.summary = "${r.size} accounts"
            },
            SpendingByDayAction.NAME.value to binding<DaySpending>(input = { a -> a.period() }) { r, o ->
                if (r.spent.isZero) o.empty = EmptyReason.NO_DATA
                o.money("spent", "spent", r.spent)
                o.money("average_per_day", "average_per_day", r.averagePerDay)
                o.money("weekday_average", "weekday_average", r.weekdayAverage)
                o.money("weekend_average", "weekend_average", r.weekendAverage)
                o.count("days_passed", "days_passed", r.daysPassed.toLong())
                r.busiestDay?.let { o.text("busiest_day", "busiest_day", Format.day(it)) }
                o.series("days", "days", r.days.map { Format.day(it.first) to it.second.minor })
                o.series("week", "weekday_average", listOf("weekdays" to r.weekdayAverage.minor, "weekend" to r.weekendAverage.minor))
                o.variant = when {
                    r.weekendAverage.minor > r.weekdayAverage.minor -> "weekend_more"
                    r.weekendAverage.minor < r.weekdayAverage.minor -> "weekday_more"
                    else -> "same"
                }
                o.summary = "${r.daysPassed} days"
            },
            CategoryTrendAction.NAME.value to
                binding<CategoryTrend>(input = { a -> TrendQuery(a.category(), a.int("months", TrendQuery.DEFAULT_MONTHS)) }) { r, o ->
                    if (r.points.all { it.second.isZero }) o.empty = EmptyReason.NO_DATA
                    r.category?.let { o.text("category", "category", it) }
                    // The trend compares complete periods only; this period is shown as "so far" (see CategoryTrend).
                    r.lastComplete?.let { o.money("last_month", "last_complete", it) }
                    r.thisSoFar?.let { o.money("this_so_far", "points", it) }
                    o.money("previous_average", "previous_average", r.previousAverage)
                    o.count("months", "points", r.points.size.toLong())
                    o.series("trend", "points", r.points.map { Format.month(it.first) to it.second.minor })
                    o.variant = when (r.trend) {
                        Trend.UP -> "up"
                        Trend.DOWN -> "down"
                        Trend.SAME -> "same"
                        null -> "first"
                    }
                    o.summary = "${r.points.size} months"
                },
            BiggestEntriesAction.NAME.value to
                binding<List<TransactionHit>>(input = { a ->
                    a.period()?.let { BiggestQuery(it, a.category(), a.int("count", BiggestQuery.DEFAULT)) }
                }) { r, o ->
                    if (r.isEmpty()) o.empty = EmptyReason.NO_DATA
                    hitsTable(o, r)
                    o.summary = "${r.size} entries"
                },
            UnusualEntriesAction.NAME.value to binding<List<TransactionHit>>(input = { a -> a.period() }) { r, o ->
                hitsTable(o, r)
                o.variant = if (r.isEmpty()) "none" else null
                o.summary = "${r.size} unusual"
            },
            LoggingGapsAction.NAME.value to binding<LoggingGaps>(input = { a -> a.period() }) { r, o ->
                if (r.checkedFrom == null) o.empty = EmptyReason.NO_DATA
                o.count("count", "gaps", r.gaps.size.toLong())
                o.text("days", "gaps", r.gaps.take(DAYS_LISTED).joinToString(", ") { Format.day(it) })
                o.series("gaps", "gaps", r.gaps.map { it.toString() to 1L })
                o.variant = if (r.gaps.isEmpty()) "none" else null
                o.summary = "${r.gaps.size} gaps"
            },
            NoSpendDaysAction.NAME.value to binding<NoSpendDays>(input = { a -> a.period() }) { r, o ->
                o.count("count", "count", r.count.toLong())
                o.series("stat", "count", listOf("no_spend" to r.count.toLong()))
                o.variant = if (r.count == 0) "none" else null
                o.summary = "${r.count} days"
            },
            StreakStatusAction.NAME.value to binding<StreakStatus>(input = { Unit }) { r, o ->
                o.count("current", "current", r.current.toLong())
                o.count("longest", "longest", r.longest.toLong())
                o.count("freezes_left", "freezes_left", r.freezesLeft.toLong())
                o.series("stat", "current", listOf("streak" to r.current.toLong()))
                o.variant = if (r.current == 0) "none" else null
                o.summary = "${r.current} days"
            },
            ListOpenProposalsAction.NAME.value to binding<OpenProposals>(input = { Unit }) { r, o ->
                o.count("rows", "rows", r.rows.toLong())
                o.count("ready", "ready", r.ready.toLong())
                o.count("batches", "batches", r.batches.toLong())
                o.variant = if (r.rows == 0) "none" else null
                o.summary = "${r.rows} waiting"
            },
            ListLearnedAction.NAME.value to binding<List<LearnedItem>>(input = { Unit }) { r, o ->
                o.count("count", "confirmations", r.size.toLong())
                o.series("learned", "target", r.map { "${it.word} → ${it.target}" to it.confirmations.toLong() })
                o.variant = if (r.isEmpty()) "none" else null
                o.summary = "${r.size} learned"
            },
            SearchTransactionsAction.NAME.value to narrowed<List<TransactionHit>, String>(
                EmptyReason.NO_DATA,
                call = { a ->
                    val words = a.text("words") ?: return@narrowed null
                    a.period()?.let { Call(SearchQuery(words, it), words) }
                },
            ) { r, words, o ->
                val spent = r.filter { it.direction == OUT }
                o.text("words", "note", words)
                o.money("total", "amount", Money(spent.sumOf { it.amount.minor }))
                hitsTable(o, spent)
                o.variant = if (spent.isEmpty()) "none" else null
                o.summary = "${spent.size} matches"
            },
        )

    fun of(action: String): Binding? = all[action]

    val names: Set<String> get() = all.keys

    private const val HUNDRED = 100L

    /** Chart unit PERCENT is hundredths of a percent (docs/formats/README.md): 10000 is 100%. */
    private const val PERCENT_UNIT = 10_000L
    private const val HALF_HUNDRED = 50
    private const val TEN = 10
    private const val HALF = 5
    private const val NAMES = 3
    private const val DONUT = 6
    private const val DAYS_LISTED = 10
    private const val OUT = "out"
}

/** What `budget_pace` narrows to: only categories over pace or past their limit, and one category. */
data class PaceFilter(val overOnly: Boolean, val category: String?)
