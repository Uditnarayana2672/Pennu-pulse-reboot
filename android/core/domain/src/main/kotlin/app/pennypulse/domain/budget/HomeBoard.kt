package app.pennypulse.domain.budget

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.streak.StreakSnapshot
import java.time.LocalDate

data class AtRiskRow(val limit: BoardLimit, val risk: AtRisk)

/** S-HO-6: shown when nothing has been logged today. */
data class LogNudge(val streakDays: Int, val freezeAvailable: Boolean)

data class HomeModel(
    val state: HomeState,
    val span: PeriodSpan,
    val clock: PeriodClock,
    val safe: SafeToSpendResult?,
    val forecast: ForecastResult?,
    val atRisk: List<AtRiskRow>,
    val nudge: LogNudge?,
    val streak: StreakSnapshot?,
) {
    /** "₹x ahead of pace" vs "₹x behind pace": the over-pace variant of S-HO-1 is just a negative [SafeToSpendResult.ahead]. */
    val behindPace: Boolean get() = safe?.ahead?.isNegative == true
}

object HomeBoard {
    /**
     * S-HO-1..S-HO-8. [limits] are the current period's limits with their spend. The forecast and the "moving too fast" list use
     * only limited categories, like the comp. A period with no limits is `no_budget`; the safe-to-spend figure is never derived from
     * a bank balance.
     */
    fun build(period: PeriodSpan, asOf: LocalDate, limits: List<BoardLimit>, streak: StreakSnapshot?): HomeModel {
        val clock = PaceCalculator.clock(period, asOf)
        val spent = Money(limits.sumOf { it.spent.minor })
        val state = HomeMath.state(limits.isNotEmpty(), spent, clock)
        val safe = if (state == HomeState.NoBudget) {
            null
        } else {
            SafeToSpend.compute(
                limits.map { FlexInput(it.limit + it.carriedIn, it.spent, it.spentToday, BudgetBoardBuilder.isCommitted(it.bucket, it.flexibility)) },
                clock,
            )
        }
        val forecast = if (state == HomeState.Ready || state == HomeState.InsufficientData) {
            Forecast.compute(spent, Money(limits.sumOf { it.limit.minor + it.carriedIn.minor }), clock)
        } else {
            null
        }
        val byKey = limits.associateBy { it.categoryId }
        val atRisk = if (state == HomeState.NoBudget || state == HomeState.NoTransactions) {
            emptyList()
        } else {
            HomeMath.atRisk(limits.map { Triple(it.categoryId, it.limit + it.carriedIn, it.spent) }, clock)
                .mapNotNull { r -> byKey[r.key]?.let { AtRiskRow(it, r) } }
        }
        val nudge = if ((state == HomeState.Ready || state == HomeState.InsufficientData) && streak != null && !streak.loggedToday) {
            LogNudge(streak.currentThroughYesterday, freezeAvailable = streak.missedYesterday)
        } else {
            null
        }
        return HomeModel(state, period, clock, safe, forecast, atRisk, nudge, streak)
    }
}
