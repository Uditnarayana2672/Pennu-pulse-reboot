package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.detectors.LEDGER_CLAIMS
import app.pennypulse.domain.behaviour.detectors.subjectClaims
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.DayOfWeek
import java.time.LocalDate

/** One ranked category of the window (or a category's overrun when ranked by overrun). [categoryId] is null for uncategorised spend. */
data class RankedCategory(val categoryId: String?, val name: String, val amount: Money, val entries: Int)

/** The budget plan as a whole: every limit of the period against all spending in it. */
data class OverallPlan(val plan: Money, val spent: Money) {
    val over: Money get() = (spent - plan).coerceAtLeast(Money.ZERO)
    val left: Money get() = (plan - spent).coerceAtLeast(Money.ZERO)
}

/**
 * Everything one engine call found (LLD 23 §8.4). [findings] are in answer order; [facts] renders them as the complete local answer
 * (SB3). [where] and [days] are after exclusions (S11-C11) and to-review rows (DS-09) are left out.
 */
data class Analysis(
    val frame: QuestionFrame,
    val window: FrameWindow,
    val coverage: WindowCoverage,
    val profile: BehaviourProfile?,
    val total: Money,
    val entries: List<SpendEntry>,
    val where: List<RankedCategory>,
    val days: List<DayTotal>,
    val biggest: List<SpendEntry>,
    val verdicts: List<CategoryVerdict>,
    val overall: OverallPlan?,
    val findings: List<Finding>,
    val reviewWaiting: Int,
    /** Occasions and routines, when the question needed them (why, patterns, an occasion's cost). */
    val patterns: Patterns? = null,
    val change: ChangeBreakdown? = null,
    /** Claim-guard words the config added (`behaviour.claimGuard`). */
    val claimWords: Map<String, Map<String, Set<String>>> = emptyMap(),
    /** The period-end forecast, when the question is about the running budget period. The chart reads this too. */
    val forecast: ForecastResult? = null,
    val forecastRules: ForecastRules = ForecastRules(),
    /** "What can I do?" only, and only when the top candidate's flexibility is unknown: the one thing to ask (§7.2). */
    val cutQuestion: HabitForecast? = null,
    /** What the user chose, named and hid. */
    val choices: SpendChoiceData = SpendChoiceData(),
) {
    /** The complete local answer: the first findings in answer order, with the data-quality notes never crowded out. */
    fun facts(language: Language, slots: FindingSlots, currentYear: Int): List<String> =
        said().map { FindingTemplates.render(it, language, slots, currentYear) }

    /** The findings the local answer says, in answer order. */
    fun said(): List<Finding> {
        val (pinned, rest) = findings.partition { it.pinned }
        val kept = (rest.take((MAX_FACTS - pinned.size).coerceAtLeast(1)) + pinned).toSet()
        return findings.filter { it in kept }
    }

    /**
     * "Tell me more" (§8.6): the next [count] findings not said yet ([said] are their [Finding.key]s), the one-offs and patterns
     * before anything that only restates the totals. Notes aren't repeated.
     */
    fun more(said: Set<String>, count: Int = MORE): List<Finding> = findings.filter { !it.type.isNote && it.key !in said }
        .sortedByDescending { it.type in DETAILS }
        .take(count)

    companion object {
        const val MAX_FACTS = 6
        const val MORE = 2

        private val DETAILS = setOf(
            FindingType.OCCASION, FindingType.SAME_DAY, FindingType.SEQUENCE, FindingType.NOTE_LINK, FindingType.SIMILAR_OCCASIONS,
            FindingType.CLUSTER, FindingType.ROUTINE, FindingType.ADD_ON, FindingType.SMALL_LEAK, FindingType.BURST,
        )
    }
}

/**
 * The spending behaviour engine (LLD 23 §5, SB1): pure, deterministic, every number computed here. Playbooks, tools and the UI read its
 * [Analysis]; nothing re-implements the maths. New ideas plug in as [PatternDetector]s (SB13).
 */
class BehaviourEngine(private val detectors: List<PatternDetector> = Detectors.ALL) {
    fun analyse(slice: LedgerSlice, frame: QuestionFrame, today: LocalDate, rules: BehaviourRules, profile: BehaviourProfile? = null): Analysis? {
        val window = FrameWindows.resolve(frame.period, slice.periods, today) ?: return null
        val budget = window.budget
        val asOf = budget?.let { minOf(today, it.endsOn) } ?: today
        val prof = profile?.takeIf { budget != null && it.period == budget && it.asOf == asOf }
            ?: budget?.let { ProfileBuilder.build(slice, asOf, rules, it) }
        val lastDay = minOf(window.to, today)
        val coverage = Coverage.window(slice, window.from, lastDay, today, rules.coverage)
        val scoped = slice.entries.filter { it.date in window && it.date <= today && frame.dayMatches(it.date) && frame.inScope(it, slice) }
        val counted = scoped.filter { !it.needsReview }
        val kept = counted.filter { !frame.excludes(it, prof) }
        val where = rankCategories(kept, slice)
        val days = kept.groupBy { it.date }.map { (day, list) -> DayTotal(day, Money(list.sumOf { it.amount.minor }), list) }
            .sortedWith(compareByDescending<DayTotal> { it.total }.thenBy { it.date })
        val top = kept.maxOfOrNull { it.amount }
        val biggest = kept.filter { it.amount == top }.sortedBy { it.date }
        val needsPatterns = frame.asks.any { it in PATTERN_ASKS }
        val forecastable = forecastable(frame, window, today) && prof != null
        val shared = if (needsPatterns || forecastable) Patterns.build(slice, prof, asOf, today, rules) else null
        val forecast = if (forecastable) {
            Forecaster.forecast(ForecastInput(slice, frame, checkNotNull(budget), today, rules, checkNotNull(prof), checkNotNull(shared)))
        } else {
            null
        }
        val verdicts = budget?.let { verdicts(slice, frame, prof, it, asOf, today, rules) }.orEmpty().map { it.refined(forecast) }
        val overall = budget?.takeIf { verdicts.isNotEmpty() && frame.categoryIds.isEmpty() && frame.words == null }?.let { span ->
            val spent = slice.counted.filter { it.date in span && it.date <= asOf && !frame.excludes(it, prof) }.sumOf { it.amount.minor }
            OverallPlan(Money(verdicts.sumOf { it.limit.minor }), Money(spent))
        }
        val total = Money(kept.sumOf { it.amount.minor })
        val build = Builder(slice, frame, window, lastDay, prof, rules)
        build.answer(total, kept, counted, where, verdicts, overall, days, biggest, asOf)
        build.followUpAsks(total, today)
        val patterns = shared.takeIf { needsPatterns }
        var change: ChangeBreakdown? = null
        if (patterns != null) {
            if (SpendAsk.WHY in frame.asks) change = build.why(kept, coverage, patterns, today)
            val context = DetectorContext(slice, frame, window, lastDay, kept, prof, patterns, today, rules, forecast) {
                frame.inScope(it, slice) && !frame.excludes(it, prof)
            }
            detectors.filter { d -> d.asks.any { it in frame.asks } }.forEach { build.add(it.detect(context, build::nextId)) }
        }
        build.outlook(forecast, today)
        val question = build.cut(forecast)
        build.hide(today)
        build.cameBack(kept)
        build.onlyTheNamed(kept)
        build.notes(scoped.count { it.needsReview })
        return Analysis(
            frame, window, coverage, prof, total, kept, where, days, biggest, verdicts, overall, build.findings,
            scoped.count { it.needsReview }, patterns, change, rules.claimWords, forecast, rules.forecast, question, slice.choices,
        )
    }

    /**
     * §5.11: a day-by-day category is over pace only when the forecast also crosses its limit, and the forecast gives the crossing
     * date. With nothing to project, the straight line of part C stands.
     */
    private fun CategoryVerdict.refined(forecast: ForecastResult?): CategoryVerdict {
        if (verdict != PaceVerdict.OVER_PACE || forecast?.projected != true) return this
        val trajectory = forecast.category(categoryId)?.trajectory ?: return this
        return if (trajectory.over) copy(crossing = trajectory.crossing) else copy(verdict = PaceVerdict.ON_PACE, crossing = null, allowance = null)
    }

    /** Only the running budget period from its start can be forecast, for whole days and categories, not words or weekdays. */
    private fun forecastable(frame: QuestionFrame, window: FrameWindow, today: LocalDate): Boolean {
        val budget = window.budget ?: return false
        return today in budget && window.from == budget.startsOn && frame.weekdays.isEmpty() && frame.words == null
    }

    private fun rankCategories(kept: List<SpendEntry>, slice: LedgerSlice): List<RankedCategory> =
        kept.groupBy { it.categoryId }.map { (id, list) ->
            RankedCategory(id, slice.name(id) ?: list.first().categoryName ?: UNCATEGORISED, Money(list.sumOf { it.amount.minor }), list.size)
        }.sortedWith(compareByDescending<RankedCategory> { it.amount }.thenBy { it.name.lowercase() })

    private fun verdicts(
        slice: LedgerSlice,
        frame: QuestionFrame,
        profile: BehaviourProfile?,
        budget: PeriodSpan,
        asOf: LocalDate,
        today: LocalDate,
        rules: BehaviourRules,
    ): List<CategoryVerdict> {
        val statuses = Coverage.statuses(slice, budget.startsOn, budget.endsOn, today, rules.coverage)
        val byCategory = slice.counted.filter { it.date in budget && it.entryKept(frame) }.groupBy { it.categoryId }
        return slice.categories.values
            .filter { it.limit != null && it.id !in frame.exclusions.categoryIds && (frame.categoryIds.isEmpty() || it.id in frame.categoryIds) }
            .mapNotNull { KindPace.verdict(it, profile?.categories?.get(it.id), byCategory[it.id].orEmpty(), budget, asOf, statuses, rules.kinds) }
            .filter { SpendNature.COMMITTED !in frame.exclusions.natures || !it.kind.fixed }
            .sortedBy { it.name.lowercase() }
    }

    /** Builds the findings in answer order (LLD 23 §8.5): the verdict leads, then where and when, then notes. */
    private class Builder(
        val slice: LedgerSlice,
        val frame: QuestionFrame,
        val window: FrameWindow,
        val lastDay: LocalDate,
        val profile: BehaviourProfile?,
        val rules: BehaviourRules,
    ) {
        val findings = mutableListOf<Finding>()
        private var next = 0

        fun nextId() = "F${++next}"

        fun add(more: List<Finding>) {
            more.forEach { findings += it.copy(rank = findings.size) }
        }

        private fun add(
            type: FindingType,
            variant: String = "",
            vararg metrics: Pair<String, FindingValue>,
            ids: List<String> = emptyList(),
            categories: List<String> = emptyList(),
            contribution: Money? = null,
        ) {
            findings += Finding(
                nextId(), type, metrics.toMap(), variant, categories, window.from to lastDay, ids, contribution = contribution, rank = findings.size,
            )
        }

        private val scopeNames: List<String> get() = frame.categoryIds.mapNotNull { slice.name(it) }

        @Suppress("LongParameterList")
        fun answer(
            total: Money,
            kept: List<SpendEntry>,
            counted: List<SpendEntry>,
            where: List<RankedCategory>,
            verdicts: List<CategoryVerdict>,
            overall: OverallPlan?,
            days: List<DayTotal>,
            biggest: List<SpendEntry>,
            asOf: LocalDate,
        ) {
            // Limits are for the whole period. About chosen days they answer nothing, and their lines would push what those days
            // hold out of the answer: an overspending question about them is answered with their total.
            val limitsApply = frame.weekdays.isEmpty()
            val asked = if (limitsApply || SpendAsk.OVERRUN !in frame.asks) frame.asks else frame.asks - SpendAsk.OVERRUN + SpendAsk.TOTAL
            for (ask in ORDER.filter { it in asked }) {
                when (ask) {
                    SpendAsk.OVERRUN -> overrun(verdicts, overall, window.budget, asOf)
                    SpendAsk.TOTAL -> total(total, kept, counted)
                    SpendAsk.RANK -> rank(where, verdicts)
                    SpendAsk.WHEN -> whenItHappened(verdicts.takeIf { limitsApply }.orEmpty(), days, SpendAsk.PEAK_DAY !in frame.asks)
                    SpendAsk.PEAK_DAY -> peak(days)
                    SpendAsk.BIGGEST_ENTRY -> biggest(biggest)
                    // Why, patterns and an occasion's cost follow, from the patterns and detectors.
                    else -> Unit
                }
            }
        }

        /** What only a follow-up asks for (§8.6): a per-day figure for chosen weekdays, and the week by week comparison. */
        fun followUpAsks(total: Money, today: LocalDate) {
            if (frame.weekdays.isNotEmpty()) perDay(total, today)
            if (frame.comparison == Comparison.WEEKLY) weekly(today)
        }

        /** §8.6 "what about weekends?": the total per observed day of the asked kind; unknown days aren't zeros (P6). */
        fun perDay(total: Money, today: LocalDate) {
            val observed = Coverage.statuses(slice, window.from, lastDay, today, rules.coverage)
                .count { frame.dayMatches(it.key) && it.value.observed }
            if (observed == 0 || total.isZero) return
            val variant = when (frame.weekdays) {
                WEEKEND -> "weekend"
                WEEK - WEEKEND -> "weekday"
                else -> ""
            }
            add(
                FindingType.PER_DAY,
                variant,
                "avg" to amount(Money((total.minor + observed / 2) / observed)),
                "days" to FindingValue.Counted(observed, Noun.DAY),
            )
        }

        /**
         * §8.6 "a pattern or one bad week?": the latest six weeks ending today, each against a week's share of the category's
         * budget, or else the usual (median) week. A week counts only when enough of it was observed.
         */
        fun weekly(today: LocalDate) {
            val weeks = (0 until WEEKS).mapNotNull { back ->
                val to = lastDay.minusDays(back * DAYS_IN_WEEK)
                val from = to.minusDays(DAYS_IN_WEEK - 1)
                if (Coverage.window(slice, from, to, today, rules.coverage).observed < rules.forecast.rangeMinWeekDays) return@mapNotNull null
                val entries = slice.counted.filter {
                    it.date in from..to && frame.dayMatches(it.date) && frame.inScope(it, slice) && !frame.excludes(it, profile)
                }
                Triple(from, to, entries)
            }
            if (weeks.size < MIN_WEEKS) {
                add(FindingType.WEEKLY, "thin")
                return
            }
            val totals = weeks.map { week -> week.third.sumOf { it.amount.minor } }
            val limit = frame.categoryIds.singleOrNull()?.let { slice.categories[it]?.limit?.minor }
            val days = window.budget?.lengthInDays
            val budgeted = if (limit != null && days != null) limit * DAYS_IN_WEEK / days else null
            val typical = budgeted ?: OccasionFinder.median(totals.sorted())
            val above = weeks.indices.filter { totals[it] > typical }
            val basis = if (budgeted != null) "budget" else "usual"
            val common = arrayOf("weeks" to FindingValue.Count(weeks.size), "typical" to amount(Money(typical)))
            when (above.size) {
                0 -> add(FindingType.WEEKLY, "none_$basis", *common)
                1 -> {
                    val (from, to, entries) = weeks[above.single()]
                    add(
                        FindingType.WEEKLY,
                        "one_$basis",
                        *common,
                        "from" to FindingValue.Day(from),
                        "to" to FindingValue.Day(to),
                        "amount" to amount(Money(totals[above.single()])),
                        ids = entries.map { it.id },
                    )
                }
                else -> add(FindingType.WEEKLY, "many_$basis", *common, "above" to FindingValue.Count(above.size))
            }
        }

        /** The forecast's findings: when asked, and (§6.5) in an overspending answer that is heading over, asked or not. */
        fun outlook(forecast: ForecastResult?, today: LocalDate) {
            val asked = frame.asks.any { it == SpendAsk.FORECAST || it == SpendAsk.WHAT_IF }
            val overspending = SpendAsk.OVERRUN in frame.asks && forecast?.projected == true && forecast.anyOver
            if (!asked && !overspending) return
            val closed = window.budget?.let { today > it.endsOn } == true
            add(ForecastFindings.of(forecast, closed, asked, window, lastDay, rules.forecast, ::nextId))
        }

        /** §7.3: what could change, what it would save and what gap would remain. Returns the habit to ask about, if any. */
        fun cut(forecast: ForecastResult?): HabitForecast? {
            if (SpendAsk.CUT !in frame.asks || forecast?.projected != true) return null
            val plan = CutPlan.of(forecast)
            // The cut sentences say each habit's saving, so the habit what-ifs aren't said a second time.
            findings.removeAll { it.type == FindingType.SCENARIO_HABIT }
            add(plan.findings(window.from to lastDay, ::nextId))
            return plan.question
        }

        /** "Don't show this again": hidden findings are never said. Totals and verdicts have no signature and always stay. */
        fun hide(today: LocalDate) {
            findings.removeAll { slice.choices.hidden(FindingSignatures.of(it), today) }
        }

        /** §5.7: the window against its baseline (last period's same days by default, or the usual of three). */
        fun why(kept: List<SpendEntry>, coverage: WindowCoverage, patterns: Patterns, today: LocalDate): ChangeBreakdown? {
            val usual = frame.comparison == Comparison.USUAL
            val ranges = baselineRanges(usual)
            val first = slice.counted.minOfOrNull { it.date }
            val known = ranges.filter { (_, to) -> first != null && to >= first }
            if (known.isEmpty()) {
                add(FindingType.CHANGE_TOO_LITTLE)
                return null
            }
            val baselines = known.map { (from, to) ->
                slice.counted.filter { it.date in from..to && frame.dayMatches(it.date) && frame.inScope(it, slice) && !frame.excludes(it, profile) }
            }
            // How often and how much can only be told apart when both sides were mostly observed (P6).
            val before = known.map { (from, to) -> Coverage.window(slice, from, to, today, rules.coverage).sharePct }
            val splittable = coverage.sharePct >= rules.coverage.minSharePct && before.all { it >= rules.coverage.minSharePct }
            val breakdown = ChangeDecomposer.decompose(kept, baselines, patterns, splittable)
            changeFindings(breakdown, usual)
            return breakdown
        }

        /** The same elapsed days of the previous period(s); for other windows, the equal-length stretch(es) just before. */
        private fun baselineRanges(usual: Boolean): List<Pair<LocalDate, LocalDate>> {
            val count = if (usual) USUAL_PERIODS else 1
            val elapsed = Coverage.days(window.from, lastDay).size.toLong().coerceAtLeast(1)
            val budget = window.budget
            if (budget != null && window.from == budget.startsOn) {
                return slice.periods.filter { it.endsOn < budget.startsOn }.takeLast(count)
                    .map { it.startsOn to minOf(it.endsOn, it.startsOn.plusDays(elapsed - 1)) }
            }
            return (1..count).map { back -> window.from.minusDays(elapsed * back) to window.from.minusDays(elapsed * (back - 1) + 1) }
        }

        private fun changeFindings(c: ChangeBreakdown, usual: Boolean) {
            val direction = when {
                c.delta.minor > 0 -> "more"
                c.delta.minor < 0 -> "less"
                else -> "same"
            }
            add(
                FindingType.CHANGE_TOTAL,
                if (usual) "usual_$direction" else direction,
                "now" to amount(c.current),
                "before" to amount(c.baseline),
                "delta" to amount(c.delta.abs()),
            )
            if (c.delta.isZero) return
            c.parts.filter { it.kind != ChangeKind.RESIDUAL && !it.contribution.isZero }
                .sortedByDescending { it.contribution.abs() }
                .take(MAX_PARTS)
                .forEach { changePart(it, c.baselineWindows) }
            if (!c.residual.contribution.isZero) changePart(c.residual, c.baselineWindows)
        }

        private fun changePart(part: ChangePart, windows: Int) {
            val ids = part.entries.map { it.id }
            val categories = listOfNotNull(part.categoryId)
            val change = "change" to FindingValue.Change(part.contribution)
            val names = "names" to FindingValue.Names(listOf(slice.name(part.categoryId) ?: UNCATEGORISED))
            val split = part.frequency?.let { f ->
                arrayOf("frequency" to FindingValue.Change(f), "price" to FindingValue.Change(checkNotNull(part.price)))
            }
            val subject = part.routine?.let { "subject" to FindingValue.Subject(it.shownAs, slice.name(it.categoryId) ?: UNCATEGORISED) }
            val claims = part.routine?.let { subjectClaims(it.key) } ?: LEDGER_CLAIMS
            val (type, variant, metrics) = when (part.kind) {
                ChangeKind.COMMITMENT -> Triple(FindingType.CHANGE_COMMITMENT, "", arrayOf(names, change))
                ChangeKind.OCCASION -> Triple(FindingType.CHANGE_OCCASION, "", arrayOf(names, change))
                ChangeKind.NEW_ROUTINE -> Triple(FindingType.CHANGE_NEW, "", arrayOf(checkNotNull(subject), change))
                ChangeKind.ROUTINE -> Triple(
                    FindingType.CHANGE_ROUTINE,
                    if (split != null) "split" else "",
                    arrayOf(checkNotNull(subject), change, *split.orEmpty()),
                )
                ChangeKind.RESIDUAL -> if (split != null) {
                    Triple(
                        FindingType.CHANGE_RESIDUAL,
                        "split",
                        arrayOf(
                            change,
                            "days_now" to FindingValue.Counted(part.daysNow, Noun.DAY),
                            "days_before" to FindingValue.Count((part.daysBefore + windows / 2) / windows),
                            *split,
                        ),
                    )
                } else {
                    Triple(FindingType.CHANGE_RESIDUAL, "unclear", arrayOf<Pair<String, FindingValue>>(change))
                }
            }
            findings += Finding(
                nextId(), type, metrics.toMap(), variant, categories, window.from to lastDay, ids,
                contribution = part.contribution, overlapGroup = "change", allowedClaims = claims, rank = findings.size,
                nature = natureOfPart(part.kind),
            )
        }

        private fun natureOfPart(kind: ChangeKind) = when (kind) {
            ChangeKind.COMMITMENT -> SpendNature.COMMITTED
            ChangeKind.OCCASION -> SpendNature.OCCASION
            ChangeKind.ROUTINE, ChangeKind.NEW_ROUTINE -> SpendNature.ROUTINE
            ChangeKind.RESIDUAL -> SpendNature.ORDINARY
        }

        fun total(total: Money, kept: List<SpendEntry>, counted: List<SpendEntry>) {
            if (kept.isEmpty()) {
                val excluded = frame.exclusions.categoryIds.mapNotNull { slice.name(it) }
                val variant = when {
                    counted.isEmpty() || frame.exclusions.isEmpty -> if (window.singleDay) "plain_day" else "plain"
                    excluded.isNotEmpty() -> ""
                    SpendNature.COMMITTED in frame.exclusions.natures -> "fixed"
                    else -> "plain"
                }
                add(FindingType.NOTHING_SPENT, variant, *range(), "names" to FindingValue.Names(excluded))
                return
            }
            val names = scopeNames
            val variant = listOfNotNull("scoped".takeIf { names.isNotEmpty() }, "day".takeIf { window.singleDay }).joinToString("_")
            add(
                FindingType.TOTAL,
                variant,
                "total" to amount(total),
                "entries" to FindingValue.Counted(kept.size, Noun.ENTRY),
                *range(),
                "names" to FindingValue.Names(names),
                ids = kept.map { it.id },
                categories = frame.categoryIds.toList(),
            )
        }

        fun rank(where: List<RankedCategory>, verdicts: List<CategoryVerdict>) {
            val byOverrun = frame.rankBy == RankBy.OVERRUN
            val list = if (byOverrun) {
                verdicts.filter { it.overrun.minor > 0 }.map { RankedCategory(it.categoryId, it.name, it.overrun, it.purchases) }
                    .sortedWith(compareByDescending<RankedCategory> { it.amount }.thenBy { it.name.lowercase() })
            } else {
                where
            }
            val n = frame.rank.coerceAtLeast(1)
            val over = if (byOverrun) "over" else ""
            if (list.size < n) {
                add(FindingType.RANK_SHORT, over, "categories" to FindingValue.Counted(list.size, Noun.CATEGORY), "n" to FindingValue.Count(n))
                return
            }
            // Ties (DS-05): every category with the same amount as the nth is named.
            val value = list[n - 1].amount
            val tied = list.filter { it.amount == value }
            val ids = tied.mapNotNull { it.categoryId }
            if (tied.size > 1) {
                add(FindingType.RANK_TIE, over, "names" to names(tied), "amount" to amount(value), "n" to FindingValue.Count(n), categories = ids)
            } else {
                val variant = listOf(if (n == 1) "first" else "nth", over).filter(String::isNotEmpty).joinToString("_")
                add(
                    FindingType.RANK,
                    variant,
                    "names" to names(tied),
                    "amount" to amount(value),
                    "n" to FindingValue.Count(n),
                    categories = ids,
                    contribution = value,
                )
            }
        }

        fun peak(days: List<DayTotal>) {
            val top = days.firstOrNull() ?: return
            val tied = days.filter { it.total == top.total }
            if (tied.size > 1) {
                add(
                    FindingType.PEAK_DAY_TIE,
                    "",
                    "days" to FindingValue.Days(tied.map { it.date }),
                    "amount" to amount(top.total),
                    ids = tied.flatMap { d -> d.entries.map { it.id } },
                )
            } else {
                add(
                    FindingType.PEAK_DAY,
                    "",
                    "day" to FindingValue.Day(top.date),
                    "amount" to amount(top.total),
                    "entries" to FindingValue.Counted(top.entries.size, Noun.ENTRY),
                    ids = top.entries.map { it.id },
                )
            }
        }

        fun biggest(biggest: List<SpendEntry>) {
            val entry = biggest.firstOrNull() ?: return
            val note = entry.note?.trim()?.takeIf { it.isNotEmpty() }
            add(
                FindingType.BIGGEST_ENTRY,
                if (note != null) "note" else "",
                "amount" to amount(entry.amount),
                "day" to FindingValue.Day(entry.date),
                "names" to FindingValue.Names(listOf(slice.name(entry.categoryId) ?: entry.categoryName ?: UNCATEGORISED)),
                *listOfNotNull(note?.let { "note" to FindingValue.Note(it) }).toTypedArray(),
                ids = biggest.map { it.id },
                categories = listOfNotNull(entry.categoryId),
            )
        }

        fun overrun(verdicts: List<CategoryVerdict>, overall: OverallPlan?, budget: PeriodSpan?, asOf: LocalDate) {
            if (budget == null) return
            val scopedWithoutLimit = frame.categoryIds.filter { id -> verdicts.none { it.categoryId == id } }
            scopedWithoutLimit.forEach { noLimit(it, budget, asOf) }
            if (verdicts.isEmpty()) {
                if (scopedWithoutLimit.isEmpty()) add(FindingType.NO_BUDGETS)
                return
            }
            val flexible = verdicts.filter { !it.kind.fixed }
            flexible.filter { it.verdict == PaceVerdict.OVER_LIMIT }.sortedByDescending { it.overrun }.forEach { v ->
                if (v.limit.isZero) {
                    add(
                        FindingType.ZERO_LIMIT,
                        "",
                        "names" to name(v),
                        "amount" to amount(v.spent),
                        categories = listOf(v.categoryId),
                        contribution = v.overrun,
                    )
                } else {
                    add(
                        FindingType.OVER_LIMIT,
                        "",
                        "names" to name(v),
                        "over" to amount(v.overrun),
                        "limit" to amount(v.limit),
                        "spent" to amount(v.spent),
                        categories = listOf(v.categoryId),
                        contribution = v.overrun,
                    )
                }
            }
            verdicts.filter { it.verdict == PaceVerdict.OVER_PLAN }.forEach { v ->
                add(
                    FindingType.FIXED_OVER_PLAN,
                    "",
                    "names" to name(v),
                    "spent" to amount(v.spent),
                    "limit" to amount(v.limit),
                    categories = listOf(v.categoryId),
                    contribution = v.overrun,
                )
            }
            val ahead = flexible.filter { it.verdict == PaceVerdict.OVER_PACE || it.verdict == PaceVerdict.AHEAD_OF_PACE }
                .sortedByDescending { (it.spentPct?.tenths ?: 0) - it.elapsedPct.tenths }
            ahead.forEach { v ->
                val pace = arrayOf("names" to name(v), "spent_pct" to pct(v.spentPct), "elapsed_pct" to pct(v.elapsedPct), "limit" to amount(v.limit))
                if (v.verdict == PaceVerdict.OVER_PACE) {
                    val crossing = v.crossing
                    add(
                        FindingType.OVER_PACE,
                        if (crossing != null) "cross" else "",
                        *pace,
                        *listOfNotNull(crossing?.let { "crossing" to FindingValue.Day(it) }).toTypedArray(),
                        categories = listOf(v.categoryId),
                    )
                } else {
                    add(
                        FindingType.AHEAD_OF_PACE,
                        if (v.purchases ==
                            1
                        ) {
                            "one"
                        } else {
                            ""
                        },
                        *pace,
                        "purchases" to FindingValue.Counted(v.purchases, Noun.PURCHASE),
                        categories = listOf(v.categoryId),
                    )
                }
            }
            if (flexible.none { it.flagged }) {
                val closest = flexible.filter { it.spentPct != null }.maxByOrNull { checkNotNull(it.spentPct).tenths }
                if (closest != null) {
                    add(
                        FindingType.CLOSEST_TO_LIMIT,
                        "",
                        "names" to name(closest),
                        "spent_pct" to pct(closest.spentPct),
                        categories = listOf(closest.categoryId),
                    )
                } else {
                    add(FindingType.ALL_WITHIN)
                }
            }
            overall?.let {
                if (it.spent > it.plan) {
                    add(FindingType.OVERALL_PLAN, "over", "over" to amount(it.over), "plan" to amount(it.plan), "spent" to amount(it.spent))
                } else {
                    add(FindingType.OVERALL_PLAN, "", "left" to amount(it.left), "plan" to amount(it.plan), "spent" to amount(it.spent))
                }
            }
            val paid = verdicts.filter { it.verdict == PaceVerdict.PAID }
            if (paid.isNotEmpty()) {
                add(
                    FindingType.FIXED_PAID,
                    "",
                    "names" to FindingValue.Names(
                        paid.map {
                            it.name
                        },
                    ),
                    "amount" to amount(Money(paid.sumOf { it.spent.minor })),
                    categories = paid.map { it.categoryId },
                )
            }
            verdicts.filter { it.verdict == PaceVerdict.DUE }.forEach { v ->
                val due = v.commitment?.dueOn
                add(
                    FindingType.FIXED_DUE,
                    if (due != null) "dated" else "",
                    "names" to name(v),
                    "amount" to amount(v.commitment?.expected ?: v.limit),
                    *listOfNotNull(due?.let { "day" to FindingValue.Day(it) }).toTypedArray(),
                    categories = listOf(v.categoryId),
                )
            }
        }

        /** DS-01: no limit for the asked category: compare with last period's same elapsed days and say no limit is set. */
        private fun noLimit(categoryId: String, budget: PeriodSpan, asOf: LocalDate) {
            val elapsed = Coverage.days(budget.startsOn, asOf).size.toLong()
            val spent = spentIn(categoryId, budget.startsOn, asOf)
            val previous = slice.periods.lastOrNull { it.endsOn < budget.startsOn }
            val names = FindingValue.Names(listOfNotNull(slice.name(categoryId)))
            if (previous == null) {
                add(FindingType.NO_LIMIT, "", "names" to names, "amount" to amount(spent), categories = listOf(categoryId))
            } else {
                val before = spentIn(categoryId, previous.startsOn, minOf(previous.endsOn, previous.startsOn.plusDays(elapsed - 1)))
                add(FindingType.NO_LIMIT, "compare", "names" to names, "amount" to amount(spent), "before" to amount(before), categories = listOf(categoryId))
            }
        }

        private fun spentIn(categoryId: String, from: LocalDate, to: LocalDate) =
            Money(slice.counted.filter { it.categoryId == categoryId && it.date in from..to && it.entryKept(frame) }.sumOf { it.amount.minor })

        fun whenItHappened(verdicts: List<CategoryVerdict>, days: List<DayTotal>, peakToo: Boolean) {
            val allowances = verdicts.filter { it.allowance != null }.sortedByDescending { checkNotNull(it.allowance).net }
            allowances.forEach { v ->
                val a = checkNotNull(v.allowance)
                val run = a.longestRun
                val weekend = a.weekendRate
                val variant = listOfNotNull("split".takeIf { weekend != null }, "run".takeIf { run != null }).joinToString("_")
                add(
                    FindingType.DAILY_ALLOWANCE, variant, "names" to name(v), "net" to amount(a.net), "rate" to amount(a.weekdayRate),
                    "over_days" to FindingValue.Counted(a.overDays, Noun.DAY), "over" to amount(a.over),
                    "under_days" to FindingValue.Counted(a.underDays, Noun.DAY),
                    "under" to amount(a.under),
                    *listOfNotNull(
                        weekend?.let { "weekend_rate" to amount(it) },
                        run?.let { "run_from" to FindingValue.Day(it.first) },
                        run?.let { "run_to" to FindingValue.Day(it.second) },
                    ).toTypedArray(),
                    ids = a.top.flatMap { d -> d.entries.map { it.id } }, categories = listOf(v.categoryId), contribution = a.net,
                )
            }
            if (allowances.isEmpty() && peakToo) peak(days)
        }

        /** The payments a question about nothing but one payment's cost names; a follow-up asks it with a total (§8.6). */
        private fun namedForCost(kept: List<SpendEntry>): List<SpendEntry> {
            val word = frame.about?.takeIf { frame.asks - SpendAsk.TOTAL == setOf(SpendAsk.OCCASION_COST) }
            return word?.let { w -> kept.filter { it.noteNames(w) } }.orEmpty()
        }

        /** Once something is said about the named payment, the total of everything else around it answers nothing. */
        fun onlyTheNamed(kept: List<SpendEntry>) {
            val named = namedForCost(kept).mapTo(HashSet()) { it.id }
            val answered = findings.any { f -> f.type in ABOUT_A_PAYMENT && f.evidence.any { it in named } }
            if (answered) findings.removeAll { it.type == FindingType.TOTAL }
        }

        /** §4.4: whenever spending here is counted at personal cost, say what was paid and what came back. */
        fun cameBack(kept: List<SpendEntry>) {
            // A cost question speaks only of the payments it names.
            val named = namedForCost(kept)
            val settled = named.ifEmpty { kept }.filter { !it.recovered.isZero }
            if (settled.isEmpty()) return
            val money = arrayOf(
                "paid" to amount(Money(settled.sumOf { it.paid.minor })),
                "back" to amount(Money(settled.sumOf { it.recovered.minor })),
                "cost" to amount(Money(settled.sumOf { it.amount.minor })),
            )
            val ids = settled.map { it.id }
            val categories = settled.mapNotNull { it.categoryId }.distinct()
            val one = settled.singleOrNull()
            if (one != null) {
                val names = "names" to FindingValue.Names(listOf(slice.name(one.categoryId) ?: one.categoryName ?: UNCATEGORISED))
                add(FindingType.PERSONAL_COST, "", *money, "day" to FindingValue.Day(one.date), names, ids = ids, categories = categories)
            } else {
                add(FindingType.COST_TOTAL, "", *money, "count" to FindingValue.Count(settled.size), ids = ids, categories = categories)
            }
        }

        fun notes(review: Int) {
            frame.otherYear?.let { add(FindingType.YEAR_CHOICE, "", "day" to FindingValue.Day(window.from), "other" to FindingValue.Day(it)) }
            if (review > 0) add(FindingType.REVIEW_WAITING, if (review == 1) "one" else "", "count" to FindingValue.Count(review))
        }

        private fun range() = arrayOf("from" to FindingValue.Day(window.from), "to" to FindingValue.Day(lastDay), "day" to FindingValue.Day(window.from))

        private fun amount(m: Money) = FindingValue.Amount(m)

        private fun pct(p: app.pennypulse.domain.budget.Percent?) = FindingValue.Pct(p ?: app.pennypulse.domain.budget.Percent(0))

        private fun name(v: CategoryVerdict) = FindingValue.Names(listOf(v.name))

        private fun names(list: List<RankedCategory>) = FindingValue.Names(list.map { it.name })
    }

    companion object {
        private val ABOUT_A_PAYMENT = setOf(FindingType.OCCASION, FindingType.PERSONAL_COST, FindingType.REPAYMENT_CANDIDATE)
        private val PATTERN_ASKS = setOf(SpendAsk.WHY, SpendAsk.PATTERNS, SpendAsk.OCCASION_COST)
        private const val USUAL_PERIODS = 3
        private const val WEEKS = 6
        private const val MIN_WEEKS = 3
        private const val DAYS_IN_WEEK = 7L
        private val WEEK = DayOfWeek.entries.toSet()
        private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        private const val MAX_PARTS = 3

        /** The verdict leads (LLD 23 §8.5), then the amounts, then where and when. */
        private val ORDER = listOf(SpendAsk.OVERRUN, SpendAsk.TOTAL, SpendAsk.RANK, SpendAsk.WHEN, SpendAsk.PEAK_DAY, SpendAsk.BIGGEST_ENTRY)
        const val UNCATEGORISED = "Uncategorised"
    }
}

internal fun QuestionFrame.dayMatches(date: LocalDate) = weekdays.isEmpty() || date.dayOfWeek in weekdays

internal fun QuestionFrame.inScope(entry: SpendEntry, slice: LedgerSlice): Boolean {
    if (categoryIds.isNotEmpty() && entry.categoryId !in categoryIds) return false
    val needle = words?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return true
    return entry.note?.lowercase()?.contains(needle) == true || (slice.name(entry.categoryId) ?: entry.categoryName)?.lowercase()?.contains(needle) == true
}

/** Exclusions apply before anything is ranked or summed (S11-C11). */
internal fun QuestionFrame.excludes(entry: SpendEntry, profile: BehaviourProfile?): Boolean =
    entry.categoryId in exclusions.categoryIds ||
        entry.id in exclusions.entryIds ||
        (exclusions.natures.isNotEmpty() && (profile?.natureOf(entry) ?: SpendNature.ORDINARY) in exclusions.natures)

/** For limits: entry-level exclusions ("without that dinner") lower a category's spend; category exclusions drop the row itself. */
private fun SpendEntry.entryKept(frame: QuestionFrame) = id !in frame.exclusions.entryIds
