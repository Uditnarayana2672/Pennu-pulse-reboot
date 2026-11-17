package app.pennypulse.core.data.budget

import androidx.room.withTransaction
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.HomeBoard
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.budget.HomeView
import app.pennypulse.domain.budget.ReminderInfo
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Home's read side (S-HO-1..S-HO-14): the same limit query as the Budget page, then the pure [HomeBoard]. */
class HomeRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : HomeReader {
    private val calculator = StreakCalculator(clock)

    override fun observe(): Flow<HomeView> =
        db.invalidationTracker.createFlow("budget_period", "budget_limit", "txn", "category", "profile", "streak")
            .map { db.withTransaction { load() } }

    private suspend fun load(): HomeView {
        val today = LocalDate.now(clock)
        val profile = db.profileDao().get()
        val dates = db.txnDao().manualCreatedDates().map(LocalDate::parse).toSet()
        val snapshot = (calculator.evaluate(dates) as? StreakEvaluation.Evaluated)?.snapshot
        val period = db.budgetPeriodDao().covering(today.toString())
        val model = period?.let {
            val span = PeriodSpan(it.id, LocalDate.parse(it.startsOn), LocalDate.parse(it.endsOn))
            HomeBoard.build(span, today, db.boardLimits(it.id, db.categoryDao().allLive().associateBy { c -> c.id }, today.toString()), snapshot)
        }
        return HomeView(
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
