package app.pennypulse.domain.home

import app.pennypulse.domain.budget.AtRisk
import app.pennypulse.domain.budget.FlexInput
import app.pennypulse.domain.budget.Forecast
import app.pennypulse.domain.budget.ForecastResult
import app.pennypulse.domain.budget.HomeMath
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.budget.PeriodClock
import app.pennypulse.domain.budget.SafeToSpend
import app.pennypulse.domain.budget.SafeToSpendResult
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.streak.StreakSnapshot
import java.time.LocalDate

/** One limit of the current period as Home needs it. [flexibility] is the effective one (override, else the category's). */
data class HomeLimit(
    val categoryId: String,
    val name: String,
    val icon: String,
    val bucket: Bucket,
    val flexibility: Int,
    val effective: Money,
    val spent: Money,
) {
    /** S-HO-3: committed money never counts as flexible. */
    val committed: Boolean get() = flexibility == 1 || bucket == Bucket.DEBT || bucket == Bucket.EXCLUDED
}

/** A "Moving too fast" row with its display names (S-HO-8). */
data class HomeRisk(val categoryId: String, val name: String, val icon: String, val figures: AtRisk)

/** S-HO-6. Shown when a budget exists, something has been logged this period, and nothing yet today. */
data class LogNudge(val streak: Int, val freezeAvailable: Boolean)

data class HomeModel(
    val state: HomeState,
    val span: PeriodSpan?,
    val clock: PeriodClock?,
    val safeToSpend: SafeToSpendResult?,
    /** Null unless [state] is Ready (S-HO-7). */
    val forecast: ForecastResult?,
    /** Days still needed before the forecast appears; shown in InsufficientData. */
    val forecastDaysToGo: Int,
    val atRisk: List<HomeRisk>,
    val nudge: LogNudge?,
    /** S-HO-12: offer the two-day catch-up (yesterday, then today). */
    val catchUp: Boolean,
    val streak: StreakSnapshot,
) {
    /** The over-pace variant of Ready (S-HO-1): flexible money is behind where the pace says it should be. */
    val overPace: Boolean get() = state == HomeState.Ready && safeToSpend?.ahead?.isNegative == true
}

object HomeBuilder {
    fun build(span: PeriodSpan?, today: LocalDate, limits: List<HomeLimit>, spentToDate: Money, streak: StreakSnapshot): HomeModel {
        if (span == null || limits.isEmpty()) {
            return HomeModel(HomeState.NoBudget, span, span?.let { PaceCalculator.clock(it, today) }, null, null, 0, emptyList(), null, false, streak)
        }
        val clock = PaceCalculator.clock(span, today)
        val state = HomeMath.state(hasLimits = true, spentToDate = spentToDate, clock = clock)
        val sts = SafeToSpend.compute(limits.map { FlexInput(it.effective, it.spent, it.committed) }, clock)
        val budgeted = Money(limits.sumOf { it.effective.minor })
        val forecast = Forecast.compute(spentToDate, budgeted, clock)
        val byId = limits.associateBy { it.categoryId }
        val risk = if (state == HomeState.Ready || state == HomeState.InsufficientData) {
            HomeMath.atRisk(limits.map { Triple(it.categoryId, it.effective, it.spent) }, clock).map {
                val l = byId.getValue(it.key)
                HomeRisk(l.categoryId, l.name, l.icon, it)
            }
        } else {
            emptyList()
        }
        val nudge = if (state != HomeState.NoTransactions && !streak.loggedToday) {
            LogNudge(streak.current, freezeAvailable = streak.missedYesterday && streak.freezeAvailable)
        } else {
            null
        }
        return HomeModel(
            state = state,
            span = span,
            clock = clock,
            safeToSpend = sts,
            forecast = forecast.takeIf { state == HomeState.Ready },
            forecastDaysToGo = forecast.daysUntilReady,
            atRisk = risk,
            nudge = nudge,
            catchUp = streak.missedYesterday,
            streak = streak,
        )
    }
}
