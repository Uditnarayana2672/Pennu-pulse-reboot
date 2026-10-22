package app.pennypulse.core.data.budget

import androidx.room.withTransaction
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.HomeBoard
import app.pennypulse.domain.budget.HomeModel
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What the bell sheet shows (S-HO-14: a read-only preview in Phase 1). */
data class ReminderInfo(val timeLocal: String?, val intention: String?, val streakDays: Int, val longest: Int, val freezeCoveredYesterday: Boolean)

data class HomeData(val model: HomeModel?, val hasProfile: Boolean, val loggedToday: Boolean, val reminder: ReminderInfo)

/** Home's read side (S-HO-1..S-HO-14): the same limit query as the Budget page, then the pure [HomeBoard]. */
class HomeRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) {
    private val calculator = StreakCalculator(clock)

    fun observe(): Flow<HomeData> =
        db.invalidationTracker.createFlow("budget_period", "budget_limit", "txn", "category", "profile", "streak")
            .map { db.withTransaction { load() } }

    private suspend fun load(): HomeData {
        val today = LocalDate.now(clock)
        val profile = db.profileDao().get()
        val dates = db.txnDao().manualCreatedDates().map(LocalDate::parse).toSet()
        val snapshot = (calculator.evaluate(dates) as? StreakEvaluation.Evaluated)?.snapshot
        val period = db.budgetPeriodDao().covering(today.toString())
        val model = period?.let {
            val span = PeriodSpan(it.id, LocalDate.parse(it.startsOn), LocalDate.parse(it.endsOn))
            HomeBoard.build(span, today, db.boardLimits(it.id, db.categoryDao().allLive().associateBy { c -> c.id }, today.toString()), snapshot)
        }
        return HomeData(
            model = model?.takeIf { profile != null } ?: model?.copy(state = HomeState.NoBudget),
            hasProfile = profile != null,
            loggedToday = snapshot?.loggedToday ?: false,
            reminder = ReminderInfo(
                profile?.notifyTimeLocal,
                profile?.implementationIntention,
                snapshot?.current ?: 0,
                snapshot?.longest ?: 0,
                snapshot?.missedYesterday == true,
            ),
        )
    }
}
