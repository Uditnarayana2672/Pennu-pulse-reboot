package app.pennypulse.core.data.settings

import app.pennypulse.core.data.adapterEdge
import app.pennypulse.core.data.budget.PeriodService
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.SalaryDateChanger
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.settings.SettingsProblem
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

class SalaryDateService @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) : SalaryDateChanger {
    private val periods = PeriodService(db, clock, ids)

    override suspend fun changeSalaryDate(day: Int): PennyResult<Unit> = adapterEdge { updateSalaryDate(day) }

    suspend fun updateSalaryDate(newDay: Int) = db.serializedTransaction {
        if (!PeriodPlanner.isValidSalaryDay(newDay)) throw SettingsProblem.SALARY_DAY_INVALID.input("Salary date must be 1–28 or the last day of the month")
        val profile = db.profileDao().get() ?: throw SettingsProblem.NO_BUDGET.input("Create a budget first")
        if (newDay == profile.monthStartDay) return@serializedTransaction
        val planner = PeriodPlanner(clock)
        val today = planner.today()
        val now = Instant.now(clock).toDbTime()
        var all = db.budgetPeriodDao().all()
        if (all.isEmpty()) throw SettingsProblem.NO_BUDGET.input("Create a budget first")
        // An unopened month is resolved using the old salary day before applying the change.
        if (all.none { today in it.span() }) {
            periods.ensureFor(today)
            all = db.budgetPeriodDao().all()
        }
        val open = all.firstOrNull { today in it.span() } ?: throw SettingsProblem.NO_CURRENT_PERIOD.input("No current budget period")
        val plan = planner.planSalaryChange(open.span(), all.map { it.span() }, newDay, ids.newId(), today)
        db.budgetPeriodDao().update(open.copy(endsOn = plan.stretchedOpen.endsOn.toString(), updatedAt = now, version = open.version + 1))
        db.budgetPeriodDao().insert(
            open.copy(
                id = plan.next.id,
                startsOn = plan.next.startsOn.toString(),
                endsOn = plan.next.endsOn.toString(),
                // P7 §0.5: the period the new salary day starts is an upcoming one, so it starts empty, like any other.
                carriedFromBudgetPeriodId = null,
                reviewDismissedAt = null,
                metadata = "{}",
                createdAt = now,
                updatedAt = now,
                version = 1,
            ),
        )
        planner.assertNoOverlap(db.budgetPeriodDao().all().map { it.span() })
        // The stretched period's end moved and a new period began: their EMI due dates are not where they were (P18, DT-C4).
        periods.syncDebtLimits()
        db.profileDao().update(
            profile.copy(monthStartDay = newDay, monthStartDayEffectiveFrom = plan.next.startsOn.toString(), updatedAt = now, version = profile.version + 1),
        )
    }

    private fun BudgetPeriodEntity.span() = PeriodSpan(id, LocalDate.parse(startsOn), LocalDate.parse(endsOn))
}
