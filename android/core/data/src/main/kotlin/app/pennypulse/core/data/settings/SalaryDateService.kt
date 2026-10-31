package app.pennypulse.core.data.settings

import app.pennypulse.core.data.budget.PeriodService
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

class SalaryDateService @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) {
    private val periods = PeriodService(db, clock, ids)

    suspend fun updateSalaryDate(newDay: Int) = db.serializedTransaction {
        require(PeriodPlanner.isValidSalaryDay(newDay)) { "Salary date must be 1–28 or the last day of the month" }
        val profile = requireNotNull(db.profileDao().get()) { "Create a budget first" }
        if (newDay == profile.monthStartDay) return@serializedTransaction
        val planner = PeriodPlanner(clock)
        val today = planner.today()
        val now = Instant.now(clock).toDbTime()
        var all = db.budgetPeriodDao().all()
        require(all.isNotEmpty()) { "Create a budget first" }
        // An unopened month is resolved using the old salary day before applying the change.
        if (all.none { today in it.span() }) {
            periods.ensureFor(today)
            all = db.budgetPeriodDao().all()
        }
        val open = requireNotNull(all.firstOrNull { today in it.span() }) { "No current budget period" }
        val plan = planner.planSalaryChange(open.span(), all.map { it.span() }, newDay, ids.newId(), today)
        db.budgetPeriodDao().update(open.copy(endsOn = plan.stretchedOpen.endsOn.toString(), updatedAt = now, version = open.version + 1))
        db.budgetPeriodDao().insert(
            open.copy(
                id = plan.next.id,
                startsOn = plan.next.startsOn.toString(),
                endsOn = plan.next.endsOn.toString(),
                carriedFromBudgetPeriodId = open.id,
                reviewDismissedAt = null,
                metadata = "{}",
                createdAt = now,
                updatedAt = now,
                version = 1,
            ),
        )
        carryLimits(open.id, plan.next.id, now)
        planner.assertNoOverlap(db.budgetPeriodDao().all().map { it.span() })
        db.profileDao().update(
            profile.copy(monthStartDay = newDay, monthStartDayEffectiveFrom = plan.next.startsOn.toString(), updatedAt = now, version = profile.version + 1),
        )
    }

    private suspend fun carryLimits(from: String, to: String, now: String) = periods.carryLimits(from, to, now)

    private fun BudgetPeriodEntity.span() = PeriodSpan(id, LocalDate.parse(startsOn), LocalDate.parse(endsOn))
}
