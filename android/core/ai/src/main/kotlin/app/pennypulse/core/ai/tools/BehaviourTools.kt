package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.behaviour.OverrunQuery
import app.pennypulse.core.actions.records.LedgerDate
import app.pennypulse.core.ai.playbook.SpendReply
import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.Comparison
import app.pennypulse.domain.behaviour.Exclusions
import app.pennypulse.domain.behaviour.Finding
import app.pennypulse.domain.behaviour.FindingSlots
import app.pennypulse.domain.behaviour.FindingTemplates
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.FramePeriod
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.RankBy
import app.pennypulse.domain.behaviour.RoutineKey
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendNature
import app.pennypulse.domain.behaviour.WhatIf
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.LedgerReader
import kotlinx.serialization.json.JsonPrimitive

/*
 * Tool cards of the behaviour engine's skills (LLD 23 §11.2, P17 part C). The facts are the findings' own sentences in the user's
 * language (SB3), with every amount as a reference (HL5) and notes masked like any text field. Entry ids never leave the phone.
 */

/** The asks the engine answers so far; CUT arrives with part G. */
private val ENGINE_ASKS = listOf(
    SpendAsk.TOTAL, SpendAsk.RANK, SpendAsk.PEAK_DAY, SpendAsk.BIGGEST_ENTRY, SpendAsk.OVERRUN, SpendAsk.WHEN, SpendAsk.WHY,
    SpendAsk.PATTERNS, SpendAsk.OCCASION_COST, SpendAsk.FORECAST, SpendAsk.WHAT_IF,
)

private val excludeCategory = ToolArgument("exclude_category", "ids", "Category ids to leave out before ranking or summing (\"apart from EMI\")")
private val excludeFixed = ToolArgument("exclude_fixed", "boolean", "Leave out fixed commitments (EMI, rent, bills)", JsonPrimitive(false))

/** Changes to try on the forecast (§6.1). They are computed on the phone and never change data. */
private val whatIfArgs = listOf(
    textArg("skip_habit", "What-if: skip a habit, by its id from the forecast rows (H1)"),
    integerArg("skip_times", "How many of that habit's expected days to skip; 0 means all of them", 0, 0, 60),
    ToolArgument("one_more", "boolean", "What-if: one more one-off like this period's biggest", JsonPrimitive(false)),
    textArg("one_more_amount", "What-if: one more one-off of this amount, by candidate id or money ref"),
    textArg("without_day", "What-if: without the one-off spending of this day, a date candidate id or token"),
)

internal fun behaviourDefinitions(): Map<String, ToolDefinition> = mapOf(
    "diagnose_spending" to definition<Analysis>(
        Toolset.ANALYSIS,
        "Totals, rankings, peak days, biggest entries, overruns, when and why spending changed, habits, occasions and where the period " +
            "is heading, computed on the " +
            "phone with exclusions applied first. Say only what the facts say: no place, purpose, item, order or cause of your own",
        listOf(
            ToolArgument("asks", "ids", "What to answer: ${ENGINE_ASKS.joinToString { it.name.lowercase() }}. Default overrun and when"),
            textArg("date", "Date/range candidate id or today, yesterday, this, last, last_n_days:N, period:<id>"),
            textArg("from", "Inclusive start date candidate id or token. Use with to"),
            textArg("to", "Inclusive end date candidate id or token. Use with from"),
            textArg("period", "Budget period selector, an alias of date. Defaults to this when no dates are supplied"),
            textArg(
                "weekday",
                "Restrict to this day or weekday pattern",
                choices = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun", "weekend", "weekday"),
            ),
            ToolArgument("category", "ids", "Category ids to look at"),
            textArg("words", "Search text, matched against note or category"),
            excludeCategory,
            excludeFixed,
            integerArg("rank", "Which place in the ranking, 1 for the highest", 1, 1, 10),
            textArg("rank_by", "Rank categories by spend or by how far over their limit", "spend", choices = listOf("spend", "overrun")),
            textArg(
                "compare",
                "For why: against last period's same days, or your usual (the last three periods)",
                "last_period",
                choices = listOf("last_period", "usual"),
            ),
        ) + whatIfArgs,
        fields = listOf(
            date("from", "First date checked"),
            date("to", "Last date checked"),
            money("total", "Spending in the window after exclusions"),
            count("entries", "Entries counted"),
            count("observed_days", "Days Penny has observed in the window"),
            count("days", "Days in the window up to today"),
            count("review_waiting", "Entries waiting in To review, not counted"),
        ),
        rows = findingRows(),
        fact = "Checked {from} through {to}",
        empty = "No spending to check",
    ) { analysis -> analysisProjection(analysis) },
    "overrun_status" to definition<Analysis>(
        Toolset.BUDGETS,
        "Each budgeted category's standing by kind: fixed ones paid or due, gradual ones over pace with the crossing date, lumpy ones ahead of pace",
        listOf(textArg("period", "Budget period id or this/last (salary day to the day before the next salary day)", "this"), excludeCategory, excludeFixed),
        fields = listOf(
            date("from", "First day of the budget period"),
            date("to", "Last day of the budget period"),
            percent("period_elapsed", "How much of the period has elapsed"),
            money("plan", "All limits together"),
            money("spent", "All spending in the period after exclusions"),
        ),
        rows = listOf(
            text("category", "Category with a limit"),
            text("kind", "fixed, gradual, lumpy or mixed"),
            text("verdict", "paid, due, not_expected, over_plan, over_limit, over_pace, ahead_of_pace, on_pace or under_pace"),
            money("spent", "Spent this period"),
            money("limit", "Effective limit"),
            percent("spent_pct", "Share of the limit spent"),
            money("overrun", "Amount above the limit"),
            date("crossing", "When an over-pace category crosses its limit at this pace"),
            flag("fixed", "A fixed commitment: paid or due, never paced"),
        ),
        fact = "{count} budgeted categories checked",
        empty = "No category limits",
        maxRows = 20,
    ) { analysis ->
        field(
            "from" to analysis.window.budget?.startsOn,
            "to" to analysis.window.budget?.endsOn,
            "period_elapsed" to analysis.verdicts.firstOrNull()?.elapsedPct?.tenths?.toLong()?.times(10),
            "plan" to analysis.overall?.plan,
            "spent" to analysis.overall?.spent,
        )
        analysis.verdicts.forEach {
            row(
                "category" to it.name, "kind" to it.kind.name.lowercase(), "verdict" to it.verdict.name.lowercase(), "spent" to it.spent,
                "limit" to it.limit, "spent_pct" to it.spentPct?.tenths?.toLong()?.times(10), "overrun" to it.overrun.takeIf { o -> o.minor > 0 },
                "crossing" to it.crossing, "fixed" to it.kind.fixed,
            )
        }
        sentences(analysis)
        empty = analysis.verdicts.isEmpty()
    },
) + forecastDefinition()

/** `spend_forecast` (LLD 23 §11.2). */
private fun forecastDefinition(): Pair<String, ToolDefinition> =
    "spend_forecast" to definition<Analysis>(
        Toolset.BUDGETS,
        "Where this budget period is heading (spent so far, payments still due, habits and the usual rest), what is causing any excess, " +
            "and what a what-if or a change would do. Say changes as \"if you…, you'd save…\", never as advice",
        listOf(ToolArgument("category", "ids", "Category ids to look at"), excludeCategory, excludeFixed) + whatIfArgs,
        fields = listOf(
            date("from", "First day of the budget period"),
            date("to", "Last day of the budget period"),
            flag("projected", "False when too few days are logged to project the rest"),
            money("actual", "Spent so far"),
            money("total", "Expected by the end of the period; only what is known when not projected"),
            money("plan", "The limits of what was asked about"),
            money("over", "Expected amount above those limits"),
            money("low", "Low end of the range"),
            money("high", "High end of the range"),
        ),
        rows = listOf(
            id("habit", "Habit id, for skip_habit"),
            text("category", "Category of the habit"),
            money("so_far", "Spent on it this period"),
            money("remaining", "Expected still to come if it continues"),
            money("month_end", "Expected for the whole period"),
        ),
        fact = "Forecast from {from} through {to}",
        empty = "No running period to forecast",
    ) { analysis ->
        val forecast = analysis.forecast
        val scope = forecast?.scope
        field(
            "from" to forecast?.period?.startsOn,
            "to" to forecast?.period?.endsOn,
            "projected" to (forecast?.projected == true),
            "actual" to scope?.actual,
            "total" to scope?.total,
            "plan" to scope?.plan,
            "over" to scope?.excess?.takeIf { it.minor > 0 },
            "low" to scope?.low,
            "high" to scope?.high,
        )
        forecast?.habits?.filter { !it.hidden }?.forEach {
            row("habit" to it.id, "category" to it.categoryName, "so_far" to it.soFar, "remaining" to it.remaining, "month_end" to it.monthEnd)
        }
        sentences(analysis)
        empty = forecast == null
    }

private fun findingRows() = listOf(
    id("finding", "Finding id; its amounts are refs under it"),
    text("type", "Finding type"),
    text("category", "Categories it is about"),
    money("amount", "The finding's main amount"),
    date("date", "The finding's main date"),
)

private fun Projection.analysisProjection(analysis: Analysis) {
    field(
        "from" to analysis.window.from,
        "to" to minOf(analysis.window.to, analysis.coverage.to),
        "total" to analysis.total,
        "entries" to analysis.entries.size,
        "observed_days" to analysis.coverage.observed,
        "days" to analysis.coverage.days,
        "review_waiting" to analysis.reviewWaiting,
    )
    analysis.findings.forEach { f ->
        row("finding" to f.id, "type" to f.templateKey, "category" to f.names(), "amount" to f.mainAmount(), "date" to f.mainDate())
    }
    sentences(analysis)
    empty = analysis.findings.isEmpty()
}

/** The complete local answer (SB3): each finding's sentence, amounts as refs. */
private fun Projection.sentences(analysis: Analysis) {
    val slots = object : FindingSlots {
        override fun money(finding: String, key: String, money: Money) = moneyRef("$finding.$key", money)

        override fun note(finding: String, key: String, text: String) = quoted(text)
    }
    val asked = request
    val told = if (asked?.more == true) analysis.more(asked.said) else analysis.said()
    val lines = told.map { FindingTemplates.render(it, language, slots, today.year) }
        .ifEmpty { listOfNotNull(SpendReply.FOLLOW_UP_WORDS.getValue(language).nothingMore.takeIf { asked?.more == true }) }
    lines.forEach(::fact)
    grant(analysis)
    val keys = told.mapTo(LinkedHashSet()) { it.key }
    behaviour = BehaviourAnswer(analysis, lines, asked?.said.orEmpty() + keys, asked?.more == true, keys)
}

/** What each finding allows the model to say, with the user's words it may repeat: notes and category names, masked as sent. */
private fun Projection.grant(analysis: Analysis) {
    val words = analysis.findings.flatMap { f ->
        f.metrics.values.flatMap { value ->
            when (value) {
                is FindingValue.Note -> listOf(value.text)
                is FindingValue.Names -> value.names
                is FindingValue.Subject -> listOfNotNull(value.category, (value.key as? RoutineKey.Words)?.note)
                else -> emptyList()
            }
        }
    }.distinct().map(::quoted)
    claims = ClaimGrant(analysis.findings.associate { "$resultId.${it.id}" to it.allowedClaims }, words, analysis.claimWords)
}

private fun Finding.names(): String? = (metrics["names"] as? FindingValue.Names)?.names?.takeIf { it.isNotEmpty() }?.joinToString(", ")
    ?: (metrics["subject"] as? FindingValue.Subject)?.category

private fun Finding.mainAmount(): Money? = contribution ?: metrics.values.firstNotNullOfOrNull { (it as? FindingValue.Amount)?.money }

private fun Finding.mainDate() = metrics.values.firstNotNullOfOrNull { (it as? FindingValue.Day)?.date }

/** The frame from the card's arguments (LLD 23 §8.1). Unknown asks are a bad argument, never silently dropped. */
internal fun Arguments.spendFrame(): QuestionFrame {
    // A frame the phone built from the user's words carries what arguments can't (follow-up exclusions of entries).
    input.behaviour?.let { return it.frame }
    val (date, days) = dateFilter()
    val asks = ids("asks").map { ask -> ENGINE_ASKS.firstOrNull { it.name.lowercase() == ask } ?: throw BadArg("asks") }.toSet()
    return QuestionFrame(
        asks = asks.ifEmpty { QuestionFrame().asks },
        period = date.toFrame(),
        weekdays = days,
        categoryIds = ids("category"),
        words = text("words"),
        exclusions = exclusions(),
        rank = int("rank"),
        rankBy = enum<RankBy>("rank_by"),
        comparison = if (text("compare") == "usual") Comparison.USUAL else null,
        whatIfs = whatIfs(),
    )
}

internal fun Arguments.forecastFrame() = QuestionFrame(
    asks = setOf(SpendAsk.FORECAST),
    categoryIds = ids("category"),
    exclusions = exclusions(),
    whatIfs = whatIfs(),
)

private fun Arguments.whatIfs(): List<WhatIf> = buildList {
    text("skip_habit")?.let { habit -> add(WhatIf.SkipHabit(habit, int("skip_times").takeIf { it > 0 })) }
    val extra = amount("one_more_amount")
    if (extra != null || bool("one_more")) add(WhatIf.MoreOccasion(extra))
    singleDay("without_day")?.let { add(WhatIf.WithoutOccasion(it)) }
}

internal suspend fun Arguments.overrunQuery(ledger: LedgerReader) = OverrunQuery(FramePeriod.Period(period("period", ledger)), exclusions())

private fun Arguments.exclusions() =
    Exclusions(categoryIds = ids("exclude_category"), natures = if (bool("exclude_fixed")) setOf(SpendNature.COMMITTED) else emptySet())

private fun LedgerDate.toFrame(): FramePeriod = when (this) {
    is LedgerDate.Range -> FramePeriod.Dates(range.from, range.to)
    is LedgerDate.Between -> FramePeriod.Between(from.toFrame(), to.toFrame())
    LedgerDate.ThisPeriod -> FramePeriod.ThisPeriod
    LedgerDate.LastPeriod -> FramePeriod.LastPeriod
    is LedgerDate.Period -> FramePeriod.Period(id)
}
