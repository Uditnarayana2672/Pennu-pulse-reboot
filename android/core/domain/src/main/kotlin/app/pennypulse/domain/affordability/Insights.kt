package app.pennypulse.domain.affordability

import app.pennypulse.domain.behaviour.Claim
import java.time.LocalDate

/*
 * The insight pack (LLD 24 N29, AF18): the engine's facts for the answer. A plain domain type with Long money, so part E can map it to the
 * app-wide AnswerBrief and the tools can turn every amount into a ref. Only insights that are true for this case are present.
 */

/** One line of the waterfall: a commitment's own ref (a name or a code) and what it takes. */
data class WaterfallLine(val ref: String, val amount: Long)

/**
 * "balance 38,000 → bike EMI −4,200 → rest of December −14,000 → cushion −15,000 = 4,800 free until salary" (N29). It adds up:
 * `open + income − commitments − spending − cushion = free`, and [free] is the headroom on [upTo], the binding day.
 */
data class Waterfall(
    val upTo: LocalDate,
    val open: Long,
    val income: Long,
    val commitments: List<WaterfallLine>,
    val spending: Long,
    val cushion: Long,
    val free: Long,
) {
    val commitmentsTotal: Long get() = commitments.sumOf { it.amount }
}

/** The lowest point of the plain projection, which is what limits "safe today" (N17). */
data class BindingDay(val date: LocalDate, val headroom: Long, val dayBeforeSalary: Boolean)

/** What would change the answer (N29): the smallest moves that flip or soften the verdict. */
sealed interface Change {
    /** [gap] more money today would let the user pay in full. */
    data class MoreToday(val gap: Long) : Change

    data class WaitUntil(val date: LocalDate) : Change

    /** A first instalment on or after [date] removes the late-salary risk. */
    data class FirstEmiOnOrAfter(val date: LocalDate) : Change

    /** Keeping [amount] aside (rounded up) covers the stress shortfall. */
    data class KeepAside(val amount: Long) : Change
}

enum class Risk { SAFE, TIGHT, UNSAFE }

/**
 * Each option in everyday terms (N29). [extraCost] is what the option adds to the price; [extraInDays] says it as days of usual spending.
 * The monthly figures are present only for an instalment plan.
 */
data class OptionTerms(
    val index: Int,
    val method: Method,
    val offerId: String?,
    val totalShown: Long,
    val extraCost: Long,
    val extraInDays: Int?,
    val monthly: Long?,
    val months: Int?,
    val monthlyDebtBefore: Long?,
    val monthlyDebtAfter: Long?,
    val debtShareAfterBps: Int?,
    val freeBefore: Long?,
    val freeAfter: Long?,
    val lastPayment: LocalDate?,
)

data class MonthBalance(val monthEnd: LocalDate, val balance: Long)

/** End-of-month balances for one option until its plan ends (N29). */
data class OptionMonths(val index: Int, val months: List<MonthBalance>)

/** One row of the comparison: full vs EMI vs wait (N29). */
data class OptionRow(
    val index: Int,
    val method: Method,
    val offerId: String?,
    val totalShown: Long,
    val extraCost: Long,
    val lowestPoint: Long,
    val lowestDate: LocalDate,
    val risk: Risk,
    val eligible: Boolean,
    val chosen: Boolean,
    val failReasons: List<FailReason>,
    val warnings: List<Warning>,
)

data class CushionImpact(val used: Long)

data class OverPaceLine(val categoryId: String, val name: String, val projected: Long, val limit: Long)

/** A habit the behaviour engine found (LLD 23). Only findings whose claims allow a plain amount statement become levers. */
data class HabitInput(val findingId: String, val name: String, val monthlyAverage: Long, val claims: Set<Claim>)

/** "₹350 less a month for six months covers the EMI's extra cost." */
data class HabitLever(val findingId: String, val name: String, val monthlyAverage: Long, val cutPerMonth: Long, val months: Int)

/** What happened the last time the user asked about something similar (N35, the advice log of part H). */
sealed interface PastOutcome {
    data class WaitedThenBought(val days: Int) : PastOutcome

    data object WaitedAndSkipped : PastOutcome

    data object BoughtAtOnce : PastOutcome
}

/** The balance line the chart draws (LLD 23 "forecast"): weekly points to the plan's end, the cushion, and the payments. */
data class ChartData(val points: List<MonthBalance>, val cushion: Long, val payments: List<Payment>)

data class InsightPack(
    val waterfall: Waterfall?,
    val binding: BindingDay?,
    val changes: List<Change>,
    val terms: List<OptionTerms>,
    val months: List<OptionMonths>,
    val rows: List<OptionRow>,
    val cushionImpact: CushionImpact?,
    val overPace: List<OverPaceLine>,
    val budgetCarriedAsPlan: Boolean,
    val habits: List<HabitLever>,
    val pastOutcome: PastOutcome?,
    val assumptions: List<Assumption>,
    val grade: Grade,
    /** What is free on the earliest full-payment date: "after salary you'll have ₹48,600 free" (N29 and the worked example). */
    val freeOnFullDate: Long?,
    val chart: ChartData?,
    /** Money usually spent in a day, the unit "about 3 days of your usual spending" is counted in. */
    val usualPerDay: Long,
)

/** N29: builds the [InsightPack] for a decision. Deterministic and pure; it re-projects the state once for the shape of the case. */
class InsightBuilder(private val rules: AffordRules = AffordRules()) {
    private val projector = CashProjector(rules)
    private val optimiser = CutOptimiser(rules)

    fun build(
        request: AffordRequest,
        state: FinancialState,
        decision: Decision,
        habits: List<HabitInput> = emptyList(),
        pastOutcome: PastOutcome? = null,
    ): InsightPack {
        val base = projector.project(state, null)
        val binding = binding(base)
        val perDay = usualPerDay(state)
        val chosenIndex = decision.options.indexOfFirst { it === decision.chosen }.takeIf { it >= 0 }
        val terms = decision.options.mapIndexed { i, o -> terms(i, o, request, state, base, perDay) }
        return InsightPack(
            waterfall = waterfall(state, base, binding),
            binding = binding,
            changes = changes(request, state, decision, base),
            terms = terms,
            months = decision.options.mapIndexedNotNull { i, o -> months(i, o, state, base) },
            rows = decision.options.mapIndexed { i, o -> row(i, o, i == chosenIndex, request) },
            cushionImpact = cushionImpact(decision.chosen, state),
            overPace = state.spending.overPace.map { p ->
                OverPaceLine(p.categoryId, state.categories.firstOrNull { it.id == p.categoryId }?.name ?: p.categoryId, p.projected, p.effectiveLimit)
            },
            budgetCarriedAsPlan = state.spending.planFallbackPeriods.isNotEmpty(),
            habits = levers(habits, decision.chosen, request),
            pastOutcome = pastOutcome,
            assumptions = decision.assumptions,
            grade = decision.confidence,
            freeOnFullDate = decision.earliestFullDate?.takeIf { it > state.today }?.let { base.suffixMin()[base.dayOf(it).coerceIn(0, base.lastDay)] },
            chart = decision.chosen?.let { chart(it, state, base) },
            usualPerDay = perDay,
        )
    }

    private fun binding(base: Projection): BindingDay? {
        var day = 0
        for (d in 1..base.lastDay) if (base.headroom[d] < base.headroom[day]) day = d
        val date = base.days[day]
        val salaryNext = base.events.any { it.kind == EventKind.SALARY && it.date == date.plusDays(1) }
        return BindingDay(date, base.headroom[day], salaryNext)
    }

    private fun waterfall(
        state: FinancialState,
        base: Projection,
        binding: BindingDay?,
    ): Waterfall? {
        binding ?: return null
        val upTo = binding.date
        val income = base.events.filter { it.kind == EventKind.SALARY && it.date <= upTo }.sumOf { it.amount }
        val lines = base.events.filter { it.kind == EventKind.COMMITMENT && it.date <= upTo }
            .groupBy { it.ref }
            .map { (ref, events) -> WaterfallLine(ref, -events.sumOf { it.amount }) }
            .sortedWith(compareByDescending<WaterfallLine> { it.amount }.thenBy { it.ref })
        val commitments = lines.sumOf { it.amount }
        val spending = state.opening + income - commitments - base.cushion - binding.headroom
        return Waterfall(upTo, state.opening, income, lines, spending, base.cushion, binding.headroom)
    }

    /** What the user usually spends in a day: the modelled variable spending over the days it covers, plus the unlogged add-on. */
    private fun usualPerDay(state: FinancialState): Long {
        val days = state.spending.periods.sumOf { java.time.temporal.ChronoUnit.DAYS.between(it.firstDay, it.spanEnd) + 1 }
        val total = state.spending.periods.sumOf { it.total }
        return (if (days > 0) total / days else 0L) + state.spending.residualPerDay
    }

    /** What one pay cycle leaves after the salary, commitments and usual spending (N29's "free money a month"); null with fewer than two salaries. */
    private fun freePerCycle(base: Projection): Long? {
        val salaries = base.events.filter { it.kind == EventKind.SALARY }.map { it.date }.distinct().sorted()
        if (salaries.size < 2) return null
        val first = base.dayOf(salaries[0])
        val second = base.dayOf(salaries[1])
        if (first < 0 || second > base.lastDay) return null
        return base.balance[second] - base.balance[first]
    }

    private fun terms(
        index: Int,
        o: PlanOption,
        request: AffordRequest,
        state: FinancialState,
        base: Projection,
        perDay: Long,
    ): OptionTerms {
        val extra = (o.totalShown - request.amount).coerceAtLeast(0L)
        val instalments = o.method == Method.EMI_OFFER && o.payments.isNotEmpty()
        val monthly = if (instalments) o.payments.maxOf { it.amount } else null
        val before = state.monthlyDebt.takeIf { instalments }
        val after = monthly?.let { state.monthlyDebt + it }
        val freeNow = freePerCycle(base)
        return OptionTerms(
            index = index,
            method = o.method,
            offerId = o.offerId,
            totalShown = o.totalShown,
            extraCost = extra,
            extraInDays = if (extra > 0 && perDay > 0) ((extra + perDay / 2) / perDay).toInt().coerceAtLeast(1) else null,
            monthly = monthly,
            months = if (instalments) o.payments.size else null,
            monthlyDebtBefore = before,
            monthlyDebtAfter = after,
            debtShareAfterBps = after?.takeIf { state.monthlyTakeHome > 0 }?.let { (it * BPS / state.monthlyTakeHome).toInt() },
            freeBefore = freeNow.takeIf { instalments },
            freeAfter = if (instalments && freeNow != null && monthly != null) freeNow - monthly else null,
            lastPayment = o.payments.maxOfOrNull { it.date },
        )
    }

    private fun months(
        index: Int,
        o: PlanOption,
        state: FinancialState,
        base: Projection,
    ): OptionMonths? {
        if (o.payments.isEmpty()) return null
        val projection = if (o.cuts.isEmpty()) {
            base
        } else {
            val target = o.payments.minOf { it.date }
            projector.project(optimiser.apply(state, o.cuts, maxOf(target, state.today)), null)
        }
        val last = o.payments.maxOf { it.date }
        val points = ArrayList<MonthBalance>()
        var month = state.today.withDayOfMonth(1)
        var done = false
        while (!done && points.size < MAX_MONTHS) {
            val end = month.withDayOfMonth(month.lengthOfMonth())
            val day = projection.dayOf(end)
            done = day > projection.lastDay
            if (!done) {
                points += MonthBalance(end, balanceAfter(projection, day, o.payments))
                done = end >= last.withDayOfMonth(last.lengthOfMonth())
                month = month.plusMonths(1)
            }
        }
        return OptionMonths(index, points)
    }

    private fun balanceAfter(
        p: Projection,
        day: Int,
        payments: List<Payment>,
    ): Long = p.balance[day] - payments.filter { p.dayOf(it.date) <= day }.sumOf { it.amount }

    private fun row(
        index: Int,
        o: PlanOption,
        chosen: Boolean,
        request: AffordRequest,
    ): OptionRow = OptionRow(
        index = index,
        method = o.method,
        offerId = o.offerId,
        totalShown = o.totalShown,
        extraCost = (o.totalShown - request.amount).coerceAtLeast(0L),
        lowestPoint = o.lowestPoint.headroom,
        lowestDate = o.lowestPoint.date,
        risk = when {
            !o.safe -> Risk.UNSAFE
            o.tight -> Risk.TIGHT
            else -> Risk.SAFE
        },
        eligible = o.eligible,
        chosen = chosen,
        failReasons = o.failReasons,
        warnings = o.warnings,
    )

    private fun changes(
        request: AffordRequest,
        state: FinancialState,
        decision: Decision,
        base: Projection,
    ): List<Change> {
        val out = mutableListOf<Change>()
        val chosen = decision.chosen
        val fullNow = chosen?.method == Method.FULL_NOW || chosen?.method == Method.CUTS
        if (decision.status != Status.AFFORDABLE_NOW && !fullNow) {
            val gap = request.amount - decision.amountSafeToPay
            if (gap > 0) out += Change.MoreToday(gap)
        }
        decision.earliestFullDate?.takeIf { it > state.today && chosen?.method != Method.WAIT_FULL }?.let { out += Change.WaitUntil(it) }
        val stress = chosen?.stress?.takeIf { !it.passed }
        val first = chosen?.firstPaymentDate
        if (stress != null && first != null && stress.scenario == StressScenario.SALARY_LATE) {
            val salary = base.events.filter { it.kind == EventKind.SALARY && it.date <= first }.maxOfOrNull { it.date }
            if (salary != null) out += Change.FirstEmiOnOrAfter(salary.plusDays(rules.stressSalaryDelayDays + 1L))
        }
        if (stress != null && stress.shortfall > 0) out += Change.KeepAside(roundUp(stress.shortfall))
        return out
    }

    private fun roundUp(amount: Long): Long = (amount + rules.envelopeRoundMinor - 1) / rules.envelopeRoundMinor * rules.envelopeRoundMinor

    private fun cushionImpact(
        chosen: PlanOption?,
        state: FinancialState,
    ): CushionImpact? {
        chosen ?: return null
        if (!chosen.usesCushion) return null
        val kept = state.cushionKept.amount
        val used = (kept - chosen.lowestPoint.headroom.coerceAtLeast(0L)).coerceIn(0L, kept)
        return CushionImpact(used).takeIf { used > 0 }
    }

    /**
     * A habit lever (N29): the biggest habit whose plain amount may be stated, cut by enough a month to cover the chosen plan's extra cost over
     * its months. Never more than a third of that habit's own average, and only when there is an extra cost to cover.
     */
    private fun levers(
        habits: List<HabitInput>,
        chosen: PlanOption?,
        request: AffordRequest,
    ): List<HabitLever> {
        chosen ?: return emptyList()
        val extra = chosen.totalShown - request.amount
        val months = chosen.payments.size
        if (extra <= 0 || months < 1) return emptyList()
        val perMonth = roundUp50(extra / months + if (extra % months > 0) 1 else 0)
        return habits.filter { Claim.LEDGER in it.claims && it.monthlyAverage > 0 && perMonth <= it.monthlyAverage / LEVER_SHARE_DIVISOR }
            .sortedWith(compareByDescending<HabitInput> { it.monthlyAverage }.thenBy { it.findingId })
            .take(1)
            .map { HabitLever(it.findingId, it.name, it.monthlyAverage, perMonth, months) }
    }

    private fun roundUp50(amount: Long): Long = (amount + FIFTY_RUPEES - 1) / FIFTY_RUPEES * FIFTY_RUPEES

    private fun chart(
        chosen: PlanOption,
        state: FinancialState,
        base: Projection,
    ): ChartData {
        val last = chosen.payments.maxOfOrNull { it.date } ?: state.today
        val end = minOf(maxOf(last.plusMonths(1), state.today.plusDays(rules.horizonMinDays.toLong())), base.days.last())
        val points = ArrayList<MonthBalance>()
        var d = state.today
        while (d <= end) {
            points += MonthBalance(d, balanceAfter(base, base.dayOf(d), chosen.payments))
            d = d.plusDays(WEEK)
        }
        return ChartData(points, base.cushion, chosen.payments)
    }

    private companion object {
        const val BPS = 10_000L
        const val MAX_MONTHS = 12
        const val WEEK = 7L
        const val FIFTY_RUPEES = 5_000L
        const val LEVER_SHARE_DIVISOR = 3
    }
}
