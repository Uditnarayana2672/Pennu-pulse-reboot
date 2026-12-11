package app.pennypulse.domain.affordability

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** N15: how far a plan has to be checked. */
object Horizon {
    /**
     * `clamp(max(today + 90d, lastPayment + 1 pay cycle, deadline + 1 pay cycle), max = today + 365d)`, as a day index from today.
     * A plan whose last payment drains the account right before a big commitment next month has to see that month.
     */
    fun endDay(
        rules: AffordRules,
        cycleDays: Int,
        lastPaymentDay: Int? = null,
        deadlineDay: Int? = null,
    ): Int {
        val wanted = maxOf(rules.horizonMinDays, (lastPaymentDay ?: 0) + cycleDays, (deadlineDay ?: 0) + cycleDays)
        return wanted.coerceAtMost(rules.horizonMaxDays)
    }
}

/**
 * The projected balance by day (N16). Day 0 is today. `balance[d]` is the money at the end of day d; `headroom[d] = balance[d] − cushion`.
 * [spending] and [events] are kept so the insight pack can explain the shape.
 */
class Projection(
    val start: LocalDate,
    val days: List<LocalDate>,
    val balance: LongArray,
    val headroom: LongArray,
    val cushion: Long,
    val events: List<CashEvent>,
    val spending: LongArray,
) {
    val lastDay: Int get() = days.size - 1

    fun dayOf(date: LocalDate): Int = ChronoUnit.DAYS.between(start, date).toInt()

    /** `M(t) = min over d in t..horizon of headroom(d)`, for t in 0..horizon, in one backward pass (N16). */
    fun suffixMin(horizon: Int = lastDay): LongArray {
        require(horizon in 0..lastDay) { "afford_horizon_range" }
        val out = LongArray(horizon + 1)
        var running = Long.MAX_VALUE
        for (d in horizon downTo 0) {
            running = minOf(running, headroom[d])
            out[d] = running
        }
        return out
    }
}

/** N16: the day-by-day balance from the state. Pure and deterministic (AF-C4). */
class CashProjector(private val rules: AffordRules) {
    fun project(
        state: FinancialState,
        request: AffordRequest? = null,
        cushion: Long = state.cushion.amount,
        includeScenario: Boolean = false,
        horizonDays: Int = rules.horizonMaxDays,
    ): Projection {
        val today = state.today
        val days = (0..horizonDays).map { today.plusDays(it.toLong()) }
        val delta = LongArray(horizonDays + 1)
        val events = mutableListOf<CashEvent>()

        fun add(
            date: LocalDate,
            amount: Long,
            kind: EventKind,
            ref: String,
            dated: Boolean,
        ) {
            val day = ChronoUnit.DAYS.between(today, date).toInt()
            if (day < 0 || day > horizonDays) return
            delta[day] += amount
            events += CashEvent(date, amount, kind, ref, dated)
        }

        state.income.forEach { add(it.date, it.amount, EventKind.SALARY, it.ref, true) }
        for (c in state.commitments) {
            when (c) {
                is Commitment.Dated -> add(maxOf(c.date, today), -c.amount, EventKind.COMMITMENT, c.ref, true)
                // Front-loaded to the period's salary event; the current period's is today (AF7).
                is Commitment.Undated -> add(maxOf(c.periodStart, today), -c.amount, EventKind.COMMITMENT, c.ref, false)
            }
        }
        val spending = state.spending.dailyOutflows(today, horizonDays)
        for (d in 0..horizonDays) delta[d] -= spending[d]
        if (request?.recurringEvery != null) {
            recurring(request, today, horizonDays).forEach { add(it, -request.amount, EventKind.REQUEST, "request", true) }
        }
        if (includeScenario) request?.scenario?.forEach { add(it.date, it.amount, EventKind.SCENARIO, it.label, true) }

        val balance = LongArray(horizonDays + 1)
        val headroom = LongArray(horizonDays + 1)
        var running = state.opening
        for (d in 0..horizonDays) {
            running += delta[d]
            balance[d] = running
            headroom[d] = running - cushion
        }
        return Projection(today, days, balance, headroom, cushion, events, spending)
    }

    /** A recurring request's dates: from its start (the deadline if given, else today) at its cadence, to the horizon (AF-E09). */
    private fun recurring(
        request: AffordRequest,
        today: LocalDate,
        horizonDays: Int,
    ): List<LocalDate> {
        val first = request.deadline?.takeIf { !it.isBefore(today) } ?: today
        val end = today.plusDays(horizonDays.toLong())
        val dates = mutableListOf<LocalDate>()
        var i = 0L
        while (true) {
            val date = when (request.recurringEvery) {
                Cadence.WEEKLY -> first.plusWeeks(i)
                Cadence.MONTHLY -> first.plusMonths(i)
                Cadence.YEARLY -> first.plusYears(i)
                null -> return dates
            }
            if (date.isAfter(end)) return dates
            dates += date
            i++
        }
    }
}
