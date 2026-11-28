package app.pennypulse.domain.behaviour

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What a forecast is computed from. [period] must hold [today]. */
data class ForecastInput(
    val slice: LedgerSlice,
    val frame: QuestionFrame,
    val period: PeriodSpan,
    val today: LocalDate,
    val rules: BehaviourRules,
    val profile: BehaviourProfile,
    val patterns: Patterns,
)

/**
 * The period-end forecast (LLD 23 §6, SB9): actual to date + unpaid commitments on their due dates + the habits' remaining days +
 * the ordinary rate of the other days + recurring one-offs. Every entry belongs to exactly one bucket (committed, occasion,
 * routine, ordinary), and each bucket is projected only from its own entries. Estimates are whole rupees: paise would claim a
 * precision a projection doesn't have.
 */
object Forecaster {
    fun forecast(input: ForecastInput): ForecastResult = Run(input).result()

    /** Money to add on the days after today; a bucket is a list of dated steps whose sum is the bucket. */
    private data class Step(val date: LocalDate, val minor: Long)

    private data class Flow(val categoryId: String?, val nature: SpendNature, val steps: List<Step>) {
        val total: Long get() = steps.sumOf { it.minor }
    }

    private data class Basis(val entries: List<SpendEntry>, val statuses: Map<LocalDate, DayStatus>, val thisPeriodOnly: Boolean)

    private class Run(val input: ForecastInput) {
        private val slice = input.slice
        private val frame = input.frame
        private val period = input.period
        private val today = input.today
        private val rules = input.rules
        private val profile = input.profile
        private val patterns = input.patterns
        private val ahead: List<LocalDate> = Coverage.days(today.plusDays(1), period.endsOn)
        private val first: LocalDate? = slice.counted.minOfOrNull { it.date }
        private val history: List<PeriodSpan> = slice.periods
            .filter { it.endsOn < period.startsOn && first != null && it.endsOn >= first }
            .takeLast(rules.forecast.historyPeriods)

        /** Each routine-nature entry belongs to the first routine that matches it, so no habit counts another's payment. */
        private val routineOf: Map<String, Routine> = slice.counted
            .filter { patterns.natureOf(it) == SpendNature.ROUTINE }
            .mapNotNull { e -> patterns.routines.firstOrNull { it.matches(e) }?.let { e.id to it } }
            .toMap()

        private val basis: Basis? = basis()
        private val projected = !patterns.discovery.thin(rules.coverage) && basis != null

        private val dues: List<DueBill> = dues().filter { keeps(it.categoryId, SpendNature.COMMITTED) }
        private val habits: List<HabitForecast> = if (projected) habits() else emptyList()
        private val occasions: List<ExpectedOccasion> = if (projected) recurringOccasions() else emptyList()
        private val flows: List<Flow> = dueFlows() + if (projected) habitFlows() + ordinaryFlows() + occasionFlows() else emptyList()

        fun result(): ForecastResult {
            val scopeIds = frame.categoryIds
            val inScope: (String?) -> Boolean = { scopeIds.isEmpty() || it in scopeIds }
            val overall = trajectory({ true }, scoped = false)
            val scope = if (scopeIds.isEmpty()) overall else trajectory(inScope, scoped = true)
            val categories = categories().filter { inScope(it.categoryId) }
            val shownHabits = habits.filter { inScope(it.routine.categoryId) }
            val base = ForecastResult(
                period, today, scope, scopeIds.mapNotNull { slice.name(it) }, overall, categories, shownHabits,
                dues.filter { inScope(it.categoryId) }, breakdown(overall), emptyList(), null,
            )
            if (!projected) return base
            val withScenarios = base.copy(scenarios = scenarios(base))
            return withScenarios.copy(selected = selected(withScenarios))
        }

        // What is kept

        private fun keeps(categoryId: String?, nature: SpendNature): Boolean =
            categoryId !in frame.exclusions.categoryIds && nature !in frame.exclusions.natures

        private fun keeps(entry: SpendEntry): Boolean = entry.id !in frame.exclusions.entryIds && keeps(entry.categoryId, patterns.natureOf(entry))

        private fun spentSoFar(): List<SpendEntry> = slice.counted.filter { it.date in period && it.date <= today && keeps(it) }

        // Habits (§5.3, §5.5)

        private fun habits(): List<HabitForecast> {
            val current = spentSoFar()
            return patterns.routines.filter { !it.dormant && keeps(it.categoryId, SpendNature.ROUTINE) }.map { routine ->
                val members = routine.members.filter { routine.dayType == DayType.ANY || !it.date.isWeekend() }
                val matched = members.map { it.date }.distinct().size.coerceAtLeast(1)
                val total = members.sumOf { it.amount.minor }
                val days = comparable(routine).size
                // Frequency = matched days ÷ observed comparable days (bracketed ones count half), never above every day.
                val halves = maxOf(routine.observedHalves, matched * 2).toLong()
                val remaining = rupees(divide(total * days * 2, halves))
                val times = divide(matched.toLong() * days * 2, halves).toInt()
                val paid = current.filter { routineOf[it.id] === routine }
                val soFar = paid.sumOf { it.amount.minor }
                val name = slice.name(routine.categoryId) ?: BehaviourEngine.UNCATEGORISED
                routine to HabitForecast(
                    "", routine, name, Money(soFar), Money(remaining), days, times, Money(divide(total, matched.toLong())),
                    choiceFor(routine.categoryId, routine.signature),
                    paid.groupBy { it.date }.mapValues { (_, list) -> Money(list.sumOf { it.amount.minor }) },
                    hidden = slice.choices.hidden(routine.signature, today),
                )
            }.map { it.second }
                .filter { it.monthEnd.minor > 0 }
                .sortedWith(compareByDescending<HabitForecast> { it.monthEnd }.thenBy { it.categoryName })
                .mapIndexed { i, habit -> habit.copy(id = "H${i + 1}") }
        }

        private fun comparable(routine: Routine) = ahead.filter { routine.dayType == DayType.ANY || !it.isWeekend() }

        /** §7.1: the user's own choice for the pattern or category, else the seeded default, else unknown. */
        private fun choiceFor(categoryId: String?, pattern: String?): Choice {
            val facts = categoryId?.let { slice.categories[it] }
            val candidate = Candidate(
                categoryId = categoryId.orEmpty(),
                periodId = period.id,
                pattern = pattern,
                committed = facts?.fixedOnBoard == true || profile.kind(categoryId)?.fixed == true,
                periodOverride = facts?.limitOverride,
                // Only a template's own value is a seeded default: a category the user made is unknown until someone says.
                seededFlexibility = facts?.flexibility?.takeIf { facts.templateKey != null || it == 1 },
                seededProtected = facts != null && (facts.flexibility == 1 || facts.templateKey in rules.forecast.protectedTemplates),
            )
            return SpendChoices.resolve(candidate, slice.choices.preferencesFor(pattern))
        }

        private fun protectedCategory(categoryId: String?): Boolean = choiceFor(categoryId, null).let { !it.canCut && !it.mustAsk }

        private fun habitFlows(): List<Flow> = habits.map { habit ->
            Flow(habit.routine.categoryId, SpendNature.ROUTINE, spread(habit.remaining.minor, comparable(habit.routine)))
        }

        // The ordinary rest

        /** The last periods when they were observed enough, else this period once it has enough observed days, else none (P6). */
        private fun basis(): Basis? {
            val firstDay = first ?: return null
            val spans = history.map { maxOf(it.startsOn, firstDay) to it.endsOn }
            if (spans.isNotEmpty()) {
                val found = basisOf(spans, thisPeriodOnly = false, minObserved = rules.coverage.minObservedDays)
                if (found != null) return found
            }
            val start = maxOf(period.startsOn, firstDay)
            if (start > today) return null
            return basisOf(listOf(start to today), thisPeriodOnly = true, minObserved = rules.forecast.minObservedDaysThisPeriod)
        }

        private fun basisOf(spans: List<Pair<LocalDate, LocalDate>>, thisPeriodOnly: Boolean, minObserved: Int): Basis? {
            val statuses = spans.flatMap { (from, to) -> Coverage.statuses(slice, from, to, today, rules.coverage).entries }
                .associate { it.key to it.value }
            val observed = statuses.values.count { it.observed }
            if (observed < minObserved || observed * 100 < statuses.size * rules.coverage.minSharePct) return null
            return Basis(slice.counted.filter { it.date in statuses }, statuses, thisPeriodOnly)
        }

        /** Per category and day type: ordinary spend per observed day (bracketed half) × the days of that type left. */
        private fun ordinaryFlows(): List<Flow> {
            val b = checkNotNull(basis)
            val halves = b.statuses.entries.filter { it.value.observed }.groupBy { it.key.isWeekend() }
                .mapValues { (_, days) -> days.sumOf { weight(it.value) } }
            val allHalves = halves.values.sum()
            val ordinary = b.entries.filter { patterns.natureOf(it) == SpendNature.ORDINARY && keeps(it) }
                // This period alone is no straight line for a category whose spending comes in a few big purchases (§5.11).
                .filter { !b.thisPeriodOnly || profile.kind(it.categoryId) != SpendKind.LUMPY }
            return ordinary.groupBy { it.categoryId }.map { (categoryId, entries) ->
                val steps = ahead.groupBy { it.isWeekend() }.flatMap { (weekend, days) ->
                    val seen = halves[weekend] ?: 0
                    // A day type never observed borrows the rate of all days.
                    val sum = if (seen == 0) entries.sumOf { it.amount.minor } else entries.filter { it.date.isWeekend() == weekend }.sumOf { it.amount.minor }
                    val over = if (seen == 0) allHalves else seen
                    spread(if (over == 0) 0 else rupees(divide(sum * days.size * 2, over.toLong())), days)
                }
                Flow(categoryId, SpendNature.ORDINARY, steps)
            }
        }

        private fun weight(status: DayStatus) = if (status == DayStatus.BRACKETED) 1 else 2

        // Commitments (§4.3)

        private fun dues(): List<DueBill> {
            val categories = profile.categories.values.mapNotNull { category ->
                val info = category.commitment ?: return@mapNotNull null
                val facts = slice.categories[category.categoryId]
                val amount = when {
                    info.status == CommitmentStatus.DUE -> info.expected ?: facts?.limit
                    // Another instalment is due: it is usually paid more times than this, and not all of it has gone.
                    info.status == CommitmentStatus.PAID && info.payments < usualPayments(category.categoryId) ->
                        info.expected?.let { it - info.paid }
                    else -> null
                }?.takeIf { it.minor > 0 } ?: return@mapNotNull null
                val dueOn = info.dueOn.takeIf { info.status == CommitmentStatus.DUE }
                val name = slice.name(category.categoryId) ?: BehaviourEngine.UNCATEGORISED
                DueBill(category.categoryId, name, amount, dueOn, dueOn != null && dueOn <= today)
            }
            val current = slice.counted.filter { it.date in period && it.date <= today }
            val before = history.flatMap { span -> slice.counted.filter { it.date in span } }
            val bills = RecurringBills.upcoming(history, period, before, current)
                .filter { profile.kind(it.categoryId)?.fixed != true }
                .map { bill ->
                    val name = slice.name(bill.categoryId) ?: BehaviourEngine.UNCATEGORISED
                    DueBill(bill.categoryId, name, bill.amount, bill.dueOn, bill.dueOn <= today)
                }
            return (categories + bills).sortedWith(compareBy<DueBill> { it.dueOn ?: period.endsOn }.thenBy { it.name })
        }

        private fun usualPayments(categoryId: String): Int {
            val counts = history.map { span -> slice.counted.count { it.categoryId == categoryId && it.date in span } }.filter { it > 0 }.sorted()
            return if (counts.isEmpty()) 0 else counts[counts.size / 2]
        }

        private fun dueFlows(): List<Flow> = dues.map { Flow(it.categoryId, SpendNature.COMMITTED, listOf(Step(stepDay(it.dueOn), it.amount.minor))) }

        /** A due date still ahead; an unseen or undated one lands tomorrow or at the end. */
        private fun stepDay(date: LocalDate?): LocalDate = minOf(maxOf(date ?: period.endsOn, today.plusDays(1)), period.endsOn)

        // Recurring one-offs (§5.6)

        /**
         * A kind of one-off (same category and words, else part of day) seen in at least two of the last periods is expected as often
         * as it came after this point of those periods, at its median amount. Others appear only as a what-if.
         */
        private fun recurringOccasions(): List<ExpectedOccasion> {
            if (history.size < MIN_RECURRING_PERIODS || ahead.isEmpty()) return emptyList()
            val elapsed = ChronoUnit.DAYS.between(period.startsOn, today)
            val byKind = patterns.occasions.mapNotNull { o -> signature(o)?.let { it to o } }.groupBy({ it.first }, { it.second })
            return byKind.mapNotNull { (kind, all) ->
                val past = all.mapNotNull { o -> history.firstOrNull { o.date in it }?.let { it to o } }
                if (past.map { it.first.id }.distinct().size < MIN_RECURRING_PERIODS) return@mapNotNull null
                val offsets = past.map { (span, o) -> ChronoUnit.DAYS.between(span.startsOn, o.date) }
                val later = offsets.filter { it > elapsed }.sorted()
                val usual = divide(past.size.toLong(), history.size.toLong()).toInt()
                val already = all.count { it.date in period && it.date <= today }
                val count = minOf(divide(later.size.toLong(), history.size.toLong()).toInt(), usual - already)
                if (count <= 0 || !keeps(kind.first, SpendNature.OCCASION)) return@mapNotNull null
                val median = OccasionFinder.median(past.map { it.second.amount.minor }.sorted())
                ExpectedOccasion(kind.first, Money(rupees(median * count)), stepDay(period.startsOn.plusDays(later[later.size / 2])))
            }.sortedBy { it.date }
        }

        private fun signature(o: Occasion): Pair<String?, String>? {
            val key = o.keys.minOrNull() ?: o.entries.firstNotNullOfOrNull { patterns.time.daypart(it) }?.name
            return key?.let { o.categoryId to it }
        }

        private fun occasionFlows(): List<Flow> =
            occasions.map { Flow(it.categoryId, SpendNature.OCCASION, listOf(Step(it.date, it.amount.minor))) }

        // Trajectories

        private fun categories(): List<CategoryForecast> {
            val spent = spentSoFar()
            val budgeted = slice.categories.values.filter { it.limit != null && it.id !in frame.exclusions.categoryIds }.map { it.id }
            val ids: List<String?> = (budgeted + spent.map { it.categoryId } + flows.map { it.categoryId }).distinct()
            return ids.map { id ->
                CategoryForecast(id, slice.name(id) ?: BehaviourEngine.UNCATEGORISED, profile.kind(id), trajectory({ it == id }, scoped = true))
            }.sortedWith(compareByDescending<CategoryForecast> { it.trajectory.excess }.thenByDescending { it.trajectory.total }.thenBy { it.name })
        }

        /** [scoped]: the plan is the limits of just these categories, and without any of them there is no plan. */
        private fun trajectory(wanted: (String?) -> Boolean, scoped: Boolean): Trajectory {
            val spent = spentSoFar().filter { wanted(it.categoryId) }
            val byDay = spent.groupBy { it.date }.mapValues { (_, list) -> list.sumOf { it.amount.minor } }
            var running = 0L
            val actualByDay = Coverage.days(period.startsOn, today).map { day ->
                running += byDay[day] ?: 0
                DayAmount(day, Money(running))
            }
            val mine = flows.filter { wanted(it.categoryId) }
            fun bucket(nature: SpendNature) = Money(mine.filter { it.nature == nature }.sumOf { it.total })
            val limits = slice.categories.values
                .filter { it.limit != null && it.id !in frame.exclusions.categoryIds && wanted(it.id) }
                .filter { SpendNature.COMMITTED !in frame.exclusions.natures || profile.kind(it.id)?.fixed != true }
            val plan = limits.takeIf { it.isNotEmpty() }?.let { list -> Money(list.sumOf { checkNotNull(it.limit).minor }) }
            val base = Trajectory(
                projected, Money(running), bucket(SpendNature.COMMITTED), bucket(SpendNature.ROUTINE), bucket(SpendNature.ORDINARY),
                bucket(SpendNature.OCCASION), plan.takeIf { scoped || it != null }, actualByDay, emptyList(),
            )
            if (!projected) return base
            val steps = mine.flatMap { it.steps }.groupBy { it.date }.mapValues { (_, list) -> list.sumOf { it.minor } }
            var ahead = running
            val forecast = listOf(DayAmount(today, Money(running))) + this.ahead.map { day ->
                ahead += steps[day] ?: 0
                DayAmount(day, Money(ahead))
            }
            // On the last day there is nothing ahead: a payment still due sits on today, so the line still ends at the total.
            val ending = if (this.ahead.isEmpty()) listOf(DayAmount(today, base.total)) else forecast
            val range = range(wanted, base)
            return base.copy(forecastByDay = ending, low = range?.first, high = range?.second)
        }

        /** §6.1 "about": the everyday part at the lowest and highest weekly rate of the latest weeks, around the middle value. */
        private fun range(wanted: (String?) -> Boolean, base: Trajectory): Pair<Money, Money>? {
            if (ahead.isEmpty()) return null
            val everyday = base.habits.minor + base.ordinary.minor
            val rates = (0 until rules.forecast.rangeWeeks).mapNotNull { back ->
                val to = today.minusDays(back * WEEK)
                val from = to.minusDays(WEEK - 1)
                val statuses = Coverage.statuses(slice, from, to, today, rules.coverage).values.filter { it.observed }
                if (statuses.size < rules.forecast.rangeMinWeekDays) return@mapNotNull null
                val sum = slice.counted
                    .filter { it.date in from..to && wanted(it.categoryId) && keeps(it) }
                    .filter { patterns.natureOf(it) == SpendNature.ROUTINE || patterns.natureOf(it) == SpendNature.ORDINARY }
                    .sumOf { it.amount.minor }
                rupees(divide(sum * ahead.size * 2, statuses.sumOf(::weight).toLong()))
            }
            if (rates.size < 2) return null
            val low = base.total.minor - everyday + minOf(rates.min(), everyday)
            val high = base.total.minor - everyday + maxOf(rates.max(), everyday)
            return if (low == high) null else Money(low) to Money(high)
        }

        // Why over, and what would change it (§6.5)

        private fun breakdown(overall: Trajectory): ExcessBreakdown? {
            if (!projected || !overall.over) return null
            val over = categories().filter { it.trajectory.over }
            val overIds = over.map { it.categoryId }.toSet()
            val parts = over.map { it.name to it.trajectory.excess }
            val rest = overall.excess.minor - parts.sumOf { it.second.minor }
            val outside = habits.filter { it.routine.categoryId !in overIds }.sumOf { it.monthEnd.minor }
            val habitsOutside = minOf(outside, rest.coerceAtLeast(0))
            return ExcessBreakdown(overall.excess, parts, Money(habitsOutside), Money(rest - habitsOutside))
        }

        private fun scenarios(result: ForecastResult): List<Scenario> {
            if (!result.anyOver) return emptyList()
            val material = result.materialHabits(rules.forecast).filter { it.flexible && it.remaining.minor > 0 }
            val halves = material.map { h -> scenario(result, ScenarioKind.HALVE_HABIT, half(h), habitId = h.id) }
            val stops = material.map { h -> scenario(result, ScenarioKind.STOP_HABIT, h.remaining.minor, habitId = h.id) }
            val allowances = result.categories.mapNotNull { allowanceFor(it) }
            val atAllowance = allowances.map { (id, rate, saving) ->
                scenario(result, ScenarioKind.AT_ALLOWANCE, saving, categoryId = id, rate = rate)
            }
            val singles = (halves + stops + atAllowance).filter { it.saving.minor > 0 }.sortedByDescending { it.saving }
            return singles + listOfNotNull(combined(result, material, allowances))
        }

        /** The rest of the period held to the daily allowance, for a flexible day-by-day category that is heading over. */
        private fun allowanceFor(category: CategoryForecast): Triple<String, Money, Long>? {
            val id = category.categoryId ?: return null
            val paced = category.kind == SpendKind.GRADUAL || category.kind == SpendKind.MIXED
            if (!paced || !category.trajectory.over || protectedCategory(id) || ahead.isEmpty()) return null
            val limit = slice.categories[id]?.limit ?: return null
            val all = Coverage.days(period.startsOn, period.endsOn)
            val ratio = profile.categories[id]?.weekendRatioPct
            val weekends = all.count { it.isWeekend() }
            val units = (all.size - weekends) * 100L + weekends * (ratio ?: 100).toLong()
            val weekday = limit.minor * 100 / units
            val weekend = weekday * (ratio ?: 100) / 100
            val allowed = ahead.sumOf { if (it.isWeekend()) weekend else weekday }
            val saving = rupees(category.trajectory.habits.minor + category.trajectory.ordinary.minor - allowed)
            return if (saving > 0) Triple(id, Money(weekday), saving) else null
        }

        /** All flexible habits halved and over categories at their allowance. Per category the two never save the same rupee. */
        private fun combined(result: ForecastResult, habits: List<HabitForecast>, allowances: List<Triple<String, Money, Long>>): Scenario? {
            if (habits.size + allowances.size < 2) return null
            val limited = allowances.associate { it.first to it.third }
            val saving = result.categories.sumOf { category ->
                val halved = habits.filter { it.routine.categoryId == category.categoryId }.sumOf(::half)
                maxOf(halved, limited[category.categoryId] ?: 0)
            }
            return if (saving > 0) scenario(result, ScenarioKind.COMBINED, saving) else null
        }

        private fun selected(result: ForecastResult): Scenario? {
            var saving = 0L
            var applied = false
            for (whatIf in frame.whatIfs) {
                val change = when (whatIf) {
                    is WhatIf.SkipHabit -> result.habits.firstOrNull { it.id == whatIf.habit }?.let { habit ->
                        val times = whatIf.times
                        if (times == null) habit.remaining.minor else minOf(habit.remaining.minor, habit.perTime.minor * times)
                    }
                    is WhatIf.MoreOccasion -> (whatIf.amount ?: biggestOccasion(result))?.let { -it.minor }
                    is WhatIf.WithoutOccasion ->
                        patterns.occasions
                            .filter { it.date == whatIf.date && it.date in period }
                            .flatMap { it.entries }
                            .filter { keeps(it) && (frame.categoryIds.isEmpty() || it.categoryId in frame.categoryIds) }
                            .takeIf { it.isNotEmpty() }
                            ?.sumOf { it.amount.minor }
                } ?: continue
                saving += change
                applied = true
            }
            return if (applied) scenario(result, ScenarioKind.SELECTED, saving) else null
        }

        private fun biggestOccasion(result: ForecastResult): Money? = patterns.occasions
            .filter { it.date in period && it.date <= today && (result.scopeNames.isEmpty() || it.categoryId in frame.categoryIds) }
            .maxOfOrNull { it.amount }

        /** The scope's line moved by the saving, reached evenly over the days ahead; extra spending is a step on the last day. */
        private fun scenario(
            result: ForecastResult,
            kind: ScenarioKind,
            saving: Long,
            habitId: String? = null,
            categoryId: String? = null,
            rate: Money? = null,
        ): Scenario {
            val line = result.scope.forecastByDay
            val last = line.lastIndex
            val moved = line.mapIndexed { i, point ->
                val change = when {
                    last == 0 -> saving
                    saving < 0 -> if (i == last) saving else 0
                    else -> saving * i / last
                }
                DayAmount(point.date, point.amount - Money(change))
            }
            val total = result.scope.total - Money(saving)
            return Scenario(kind, Money(saving), total, result.scope.plan, moved, habitId, categoryId, rate)
        }

        /** [total] spread evenly over [days], exactly: the running share after day i is total × i / n. */
        private fun spread(total: Long, days: List<LocalDate>): List<Step> = days.mapIndexed { i, day ->
            Step(day, total * (i + 1) / days.size - total * i / days.size)
        }

        /** Half as often, to the rupee. */
        private fun half(habit: HabitForecast) = rupees(habit.remaining.minor / 2)

        /** An estimate to the nearest rupee, half up. */
        private fun rupees(minor: Long) = Math.floorDiv(minor + PAISE / 2, PAISE) * PAISE

        /** Half up, for non-negative values. */
        private fun divide(value: Long, by: Long): Long = (value * 2 + by) / (by * 2)
    }

    private const val WEEK = 7L
    private const val PAISE = 100L
    private const val MIN_RECURRING_PERIODS = 2
}
