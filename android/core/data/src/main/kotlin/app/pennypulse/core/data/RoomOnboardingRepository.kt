package app.pennypulse.core.data

import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.entity.DebtDetailEntity
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.core.database.entity.StreakEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.category.NameNormalizer
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.onboarding.OnboardingPlan
import app.pennypulse.domain.repo.OnboardingRepository
import java.time.Clock
import java.time.YearMonth
import javax.inject.Inject

class RoomOnboardingRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : OnboardingRepository {

    override suspend fun templates(): List<CategoryTemplate> = db.templateDao().active().map { it.toDomain() }

    override suspend fun counts(): DataCounts = DataCounts(
        transactions = db.txnDao().count(),
        categories = db.categoryDao().count(),
        periods = db.budgetPeriodDao().count(),
        limits = db.budgetLimitDao().rowCount(),
    )

    override suspend fun profileExists(): Boolean = db.profileDao().count() > 0

    /**
     * S-ON-5: profile, categories, first period, limits and the streak row are written together or not at all.
     * The guard is re-checked inside the transaction so a double tap or a replay cannot create a second budget.
     */
    override suspend fun create(plan: OnboardingPlan) = db.serializedTransaction {
        check(!counts().hasAny) { "A budget already exists: use the replay guard and delete all data first (S-ON-9)" }
        val now = plan.profile.completedAt.toDbTime()

        // ADR-12: a first run stamps both columns; a replay on a profile that survived moves only onboarding_completed_at.
        val existing = db.profileDao().get()
        if (existing == null) {
            db.profileDao().insert(
                ProfileEntity(
                    userId = LocalUser.ID,
                    timezone = plan.profile.timezone,
                    monthlyIncomeMinor = plan.profile.monthlyIncome.minor,
                    monthStartDay = plan.profile.salaryDay,
                    monthStartDayEffectiveFrom = plan.profile.effectiveFrom.toString(),
                    onboardingCompletedAt = now,
                    onboardingFirstCompletedAt = now,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } else {
            db.profileDao().update(
                existing.copy(
                    monthlyIncomeMinor = plan.profile.monthlyIncome.minor,
                    monthStartDay = plan.profile.salaryDay,
                    monthStartDayEffectiveFrom = plan.profile.effectiveFrom.toString(),
                    onboardingCompletedAt = now,
                    updatedAt = now,
                    version = existing.version + 1,
                ),
            )
        }

        val swatchCount = db.iconDao().swatches().size
        db.categoryDao().insertAll(
            plan.categories.map { pc ->
                val t = pc.template
                CategoryEntity(
                    id = pc.id,
                    userId = LocalUser.ID,
                    name = t.name,
                    nameNormalized = NameNormalizer.normalize(t.name),
                    shortLabel = t.shortLabel,
                    icon = t.icon,
                    colour = t.colour.ifEmpty { "#889096" },
                    kind = if (t.kind == CategoryKind.EXPENSE) "expense" else "income",
                    defaultBucket = t.bucket?.name,
                    flexibility = t.flexibility.takeIf { t.kind == CategoryKind.EXPENSE },
                    isPinned = pc.pinned,
                    isSystem = t.isSystem,
                    templateKey = t.key.takeUnless { t.isCustom },
                    sortOrder = t.sortOrder,
                    createdAt = now,
                    updatedAt = now,
                )
            },
        )
        check(swatchCount >= 0)

        db.budgetPeriodDao().insert(
            BudgetPeriodEntity(
                id = plan.period.id,
                userId = LocalUser.ID,
                startsOn = plan.period.startsOn.toString(),
                endsOn = plan.period.endsOn.toString(),
                expectedIncomeMinor = plan.income.minor,
                pctNeeds = plan.percentages.needs,
                pctWants = plan.percentages.wants,
                pctFuture = plan.percentages.future,
                pctDebt = plan.percentages.debt,
                createdAt = now,
                updatedAt = now,
            ),
        )
        // Goes through the guarded DAO: the same rule the deployed trigger enforced (income / EXCLUDED are never budgeted).
        val debtIds = plan.debts.map { it.categoryId }.toSet()
        for (l in plan.limits) {
            db.budgetLimitDao().insert(
                BudgetLimitEntity(
                    flexibilityOverride = if (l.categoryId in debtIds) 1 else null, // DT-C3
                    id = l.id,
                    userId = LocalUser.ID,
                    budgetPeriodId = plan.period.id,
                    categoryId = l.categoryId,
                    limitMinor = l.limit.minor,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
        // P18: the schedules of the debts added at onboarding; their first-period limits are already among the planned limits.
        for (d in plan.debts) {
            db.debtDao().upsert(
                DebtDetailEntity(
                    categoryId = d.categoryId, debtType = d.input.type.stored, emiAmountMinor = d.input.emiAmount?.minor,
                    lastDueMonth = d.input.lastDueMonth?.toString(), dueDay = d.input.dueDay, totalOwedMinor = d.input.totalOwed?.minor,
                    counterpartyName = d.input.counterparty?.trim()?.ifEmpty { null }, dueOn = d.input.dueOn?.toString(),
                    createdAt = now, updatedAt = now, deletedAt = null, version = 1,
                ),
            )
        }
        // The launch-time rollover may already have written a streak row before any profile existed: start it afresh, not twice.
        val streak = StreakEntity(
            userId = LocalUser.ID,
            freezesResetOn = YearMonth.from(plan.profile.completedAt.atZone(clock.zone)).atDay(1).toString(),
            updatedAt = now,
        )
        if (db.streakDao().get() == null) db.streakDao().insert(streak) else db.streakDao().update(streak)
    }

    override suspend fun deleteAllData() = db.serializedTransaction { db.maintenanceDao().clearAllUserData() }
}
