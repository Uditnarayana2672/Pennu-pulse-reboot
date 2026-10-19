package app.pennypulse.feature.home

import app.pennypulse.core.data.budget.HomeData
import app.pennypulse.core.data.budget.ReminderInfo
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.HomeBoard
import app.pennypulse.domain.budget.HomeModel
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.streak.StreakSnapshot
import java.time.LocalDate

/** The comp's seed scenario on 2026-08-11: limits, the T1 spend per category and a 14-day streak. Test data only. */
object HomeFixtures {
    val period = PeriodSpan("p1", LocalDate.parse("2026-07-28"), LocalDate.parse("2026-08-27"))
    val today: LocalDate = LocalDate.parse("2026-08-11")
    private val limits = mapOf(
        "rent_housing" to 590_625L, "groceries" to 288_750L, "transport" to 157_500L, "bills" to 118_125L, "health" to 78_750L,
        "personal_care" to 52_500L, "other" to 26_250L, "food" to 315_000L, "shopping" to 236_250L, "entertainment" to 236_250L,
    )
    private val spent = mapOf(
        "rent_housing" to 590_000L, "bills" to 118_000L, "entertainment" to 119_900L, "food" to 253_000L, "groceries" to 322_000L,
        "health" to 45_000L, "transport" to 41_500L, "personal_care" to 58_000L, "other" to 0L, "shopping" to 234_900L,
    )

    fun streak(loggedToday: Boolean = false, missedYesterday: Boolean = false) = StreakSnapshot(
        currentThroughYesterday = 14, longest = 18, freezesLeft = 2,
        freezesResetOn = LocalDate.parse(
            "2026-08-01",
        ),
        lastActiveDate = LocalDate.parse("2026-08-10"),
        freezeDays = emptyList(), loggedToday = loggedToday, missedYesterday = missedYesterday, evaluatedThrough = LocalDate.parse("2026-08-10"),
    )

    fun boardLimits(withSpend: Boolean = true): List<BoardLimit> = DevData.templates.filter { it.key in limits }.map {
        BoardLimit(
            it.key, it.name, it.icon, it.bucket ?: Bucket.NEEDS, it.flexibility ?: 3, Money(limits.getValue(it.key)), Money.ZERO,
            Money(if (withSpend) spent.getValue(it.key) else 0L), RolloverMode.NONE,
        )
    }

    fun model(asOf: String = "2026-08-11", withSpend: Boolean = true, streak: StreakSnapshot? = streak()): HomeModel =
        HomeBoard.build(period, LocalDate.parse(asOf), boardLimits(withSpend), streak)

    fun data(model: HomeModel?, loggedToday: Boolean = false) = HomeData(
        model,
        hasProfile = true,
        loggedToday = loggedToday,
        reminder = ReminderInfo("21:30", "After I lock my phone for the night, I log my spending.", 14, 18, freezeCoveredYesterday = false),
    )

    /** The reference screenshots force a state over the same seed numbers; this does the same. */
    fun forced(state: HomeState): HomeModel {
        val base = model()
        return when (state) {
            HomeState.InsufficientData -> base.copy(state = state, forecast = base.forecast?.copy(daysUntilReady = 0))
            HomeState.NoTransactions -> base.copy(state = state, forecast = null, atRisk = emptyList(), nudge = null)
            else -> base.copy(state = state)
        }
    }
}
