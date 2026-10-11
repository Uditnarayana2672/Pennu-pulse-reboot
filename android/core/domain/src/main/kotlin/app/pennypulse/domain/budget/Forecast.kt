package app.pennypulse.domain.budget

import app.pennypulse.domain.money.Money

enum class ForecastStatus(val label: String) {
    OnTrack("On track"),
    OverBudget("Over budget"),
    UnderBudget("Under budget"),
}

data class ForecastResult(
    val spent: Money,
    val projected: Money,
    val budgeted: Money,
    val variance: Money,
    val status: ForecastStatus,
    /** Days of data still needed before the forecast is shown (S-HO-7). */
    val daysUntilReady: Int,
)

object Forecast {
    const val MIN_DAYS = 5

    fun compute(
        spent: Money,
        budgeted: Money,
        clock: PeriodClock,
    ): ForecastResult {
        val projected = Money(Math.floorDiv(2 * spent.minor * clock.daysInPeriod + clock.elapsed, 2L * clock.elapsed))
        val variance = projected - budgeted
        // "On track" is within ±2% of budgeted: |variance| × 50 <= budgeted.
        val status =
            when {
                Math.abs(variance.minor) * 50 <= budgeted.minor -> ForecastStatus.OnTrack
                variance.minor > 0 -> ForecastStatus.OverBudget
                else -> ForecastStatus.UnderBudget
            }
        return ForecastResult(spent, projected, budgeted, variance, status, maxOf(0, MIN_DAYS - clock.elapsed))
    }
}

enum class HomeState { NoBudget, NoTransactions, InsufficientData, Ready }

/** One entry of "Moving too fast" (S-HO-8). */
data class AtRisk(
    val key: String,
    val spent: Money,
    val effective: Money,
    val spentPct: Percent,
    val gap: Percent,
    /** Null when nothing has been spent. */
    val daysToBreach: Int?,
    val overBy: Money?,
)

object HomeMath {
    fun state(
        hasLimits: Boolean,
        spentToDate: Money,
        clock: PeriodClock,
    ): HomeState =
        when {
            !hasLimits -> HomeState.NoBudget
            spentToDate.isZero -> HomeState.NoTransactions
            clock.elapsed < Forecast.MIN_DAYS -> HomeState.InsufficientData
            else -> HomeState.Ready
        }

    /** Up to three categories whose used% runs ahead of pace, largest gap first. */
    fun atRisk(
        entries: List<Triple<String, Money, Money>>,
        clock: PeriodClock,
        max: Int = 3,
    ): List<AtRisk> =
        entries
            .mapNotNull { (key, effective, spent) ->
                val pct = if (effective.minor > 0) Percent.ratio(spent.minor.coerceAtLeast(0), effective.minor) else Percent(0)
                val gap = pct - clock.pace
                if (gap.tenths <= 0) return@mapNotNull null
                val over = spent > effective
                val days =
                    if (spent.minor > 0) {
                        // burn = spent/elapsed; days = ceil((effective - spent) / burn)
                        val room = (effective - spent).minor
                        maxOf(0L, Math.floorDiv(room * clock.elapsed + spent.minor - 1, spent.minor)).toInt()
                    } else {
                        null
                    }
                AtRisk(key, spent, effective, pct, gap, days, if (over) spent - effective else null)
            }.sortedByDescending { it.gap }
            .take(max)
}
