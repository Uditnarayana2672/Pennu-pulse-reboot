package app.pennypulse.core.data.debt

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.entity.DebtDetailEntity
import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.debt.DebtTypeRules
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/**
 * Derived debt limits (P18, DT-C4). A limit is derived if, and only if, its category has a live `debt_detail` row: there is no marker.
 * This brings those limits of every open period (today's and later ones) in line with the schedules; closed periods never change.
 * Hand-set limits on a Debt category without a schedule are never touched. Every function must run inside the caller's transaction.
 */
class DebtLimitSync @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) {
    private val schedule = DebtSchedule(clock)

    /** Every period that has not closed. */
    suspend fun syncAll() {
        db.budgetPeriodDao().all().filterNot(::isClosed).forEach { syncPeriod(it) }
    }

    /** One period: its derived limits are written, rewritten or removed to match the schedules. */
    suspend fun syncPeriod(period: BudgetPeriodEntity) {
        if (isClosed(period)) return
        val span = PeriodSpan(period.id, LocalDate.parse(period.startsOn), LocalDate.parse(period.endsOn))
        val categories = db.categoryDao().allLive().filter { !it.isArchived && it.mergedIntoCategoryId == null }.associateBy { it.id }
        val now = Instant.now(clock).toDbTime()
        for (row in db.debtDao().live()) {
            if (row.categoryId !in categories) continue
            val detail = row.toDomain()
            val before = Money(db.debtDao().spentBetween(row.categoryId, detail.createdOn.toString(), span.startsOn.toString()))
            val amount = schedule.periodLimit(detail, span, before)
            val existing = db.budgetLimitDao().find(period.id, row.categoryId)
            when {
                amount == null || amount.minor <= 0L -> existing?.let { db.budgetLimitDao().softDelete(it.id, now) }
                existing == null -> db.budgetLimitDao().insert(
                    BudgetLimitEntity(
                        id = ids.newId(), userId = period.userId, householdId = period.householdId, budgetPeriodId = period.id,
                        categoryId = row.categoryId, limitMinor = amount.minor, flexibilityOverride = DebtTypeRules.DEBT_FLEXIBILITY,
                        createdAt = now, updatedAt = now,
                    ),
                )
                existing.limitMinor != amount.minor ||
                    existing.flexibilityOverride != DebtTypeRules.DEBT_FLEXIBILITY ||
                    existing.carriedInMinor != 0L ||
                    existing.rollover != "none" ->
                    db.budgetLimitDao().update(
                        existing.copy(
                            limitMinor = amount.minor,
                            carriedInMinor = 0,
                            flexibilityOverride = DebtTypeRules.DEBT_FLEXIBILITY,
                            rollover = "none",
                            rolloverCapMinor = null,
                            updatedAt = now,
                            version = existing.version + 1,
                        ),
                    )
            }
        }
    }

    /** DT-C9: the schedule is gone, so its limits stop from the current period on. Closed periods keep theirs. */
    suspend fun stop(categoryId: String) {
        val now = Instant.now(clock).toDbTime()
        for (period in db.budgetPeriodDao().all().filterNot(::isClosed)) {
            db.budgetLimitDao().find(period.id, categoryId)?.let { db.budgetLimitDao().softDelete(it.id, now) }
        }
    }

    private fun isClosed(period: BudgetPeriodEntity) = LocalDate.parse(period.endsOn).isBefore(schedule.today())

    private fun DebtDetailEntity.toDomain() = toDebtDetail(clock.zone)
}

internal fun DebtDetailEntity.toDebtDetail(zone: java.time.ZoneId): DebtDetail = DebtDetail(
    categoryId = categoryId,
    type = DebtType.parse(debtType) ?: DebtType.ONE_TIME,
    createdOn = Instant.parse(createdAt).atZone(zone).toLocalDate(),
    emiAmount = emiAmountMinor?.let(::Money),
    lastDueMonth = lastDueMonth?.let(YearMonth::parse),
    dueDay = dueDay,
    totalOwed = totalOwedMinor?.let(::Money),
    counterparty = counterpartyName,
    dueOn = dueOn?.let(LocalDate::parse),
)
