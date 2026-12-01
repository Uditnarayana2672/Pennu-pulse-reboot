package app.pennypulse.core.data.budget

import app.pennypulse.core.data.debt.DebtLimitSync
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.domain.budget.Rollover
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodResolution
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import org.json.JSONObject

/**
 * Period materialisation (architecture D6, amended by P7 §0.5) and rollover carrying (S-BU-11). Every function here must run inside the caller's
 * `serializedTransaction`; none of them opens one (the gate is not reentrant).
 */
class PeriodService @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) {
    private val planner = PeriodPlanner(clock)
    private val debt = DebtLimitSync(db, clock, ids)

    fun today(): LocalDate = planner.today()

    fun BudgetPeriodEntity.span() = PeriodSpan(id, LocalDate.parse(startsOn), LocalDate.parse(endsOn))

    /** A period is closed once its last day is before today. Closed periods never change (ADR-02, S-BU-9). */
    fun isClosed(period: BudgetPeriodEntity): Boolean = LocalDate.parse(period.endsOn).isBefore(today())

    /**
     * Debt limits are derived from the schedules, never copied (P18, DT-C4): a limit is derived if its category has a live schedule.
     * [syncDebtLimits] brings every open period's derived limits in line; the one-period form is for a period just created.
     */
    suspend fun syncDebtLimits() = debt.syncAll()

    suspend fun syncDebtLimits(period: BudgetPeriodEntity) = debt.syncPeriod(period)

    /** The limits the user plans by hand: a period's limits without the derived debt ones. What "empty" and "copy" mean (DT-C4). */
    suspend fun plannedLimits(periodId: String): List<BudgetLimitEntity> {
        val derived = db.debtDao().live().map { it.categoryId }.toSet()
        return db.budgetLimitDao().forPeriod(periodId).filter { it.categoryId !in derived }
    }

    /**
     * The period holding [date], creating whatever is missing (S-AD-12, C-07, C-08). Never falls back to "the last period".
     * P7 §0.5: every period is created EMPTY — limits are never carried forward on creation. A period gets its plan when the user
     * copies one ("Set budget from last month") or, if it is still empty, when it begins ([startPlan]).
     */
    suspend fun ensureFor(date: LocalDate): BudgetPeriodEntity {
        val profile = requireNotNull(db.profileDao().get()) { "Create a budget first" }
        var all = db.budgetPeriodDao().all()
        require(all.isNotEmpty()) { "Create a budget first" }
        val spans = all.map { it.span() }
        when (val resolution = planner.resolve(date, spans, profile.monthStartDay, ids::newId)) {
            is PeriodResolution.Existing -> return all.first { it.id == resolution.period.id }
            is PeriodResolution.Materialise -> {
                val now = Instant.now(clock).toDbTime()
                var template = if (resolution.carryLimitsInto != null) all.last() else all.first()
                for (span in resolution.toCreate) {
                    val next = template.copy(
                        id = span.id, startsOn = span.startsOn.toString(), endsOn = span.endsOn.toString(),
                        expectedIncomeMinor = profile.monthlyIncomeMinor ?: template.expectedIncomeMinor,
                        carriedFromBudgetPeriodId = null, reviewDismissedAt = null, metadata = "{}", createdAt = now, updatedAt = now, version = 1,
                    )
                    db.budgetPeriodDao().insert(next)
                    template = next
                }
                all = db.budgetPeriodDao().all()
                planner.assertNoOverlap(all.map { it.span() })
                return all.first { date in it.span() }
            }
        }
    }

    /**
     * P7 §0.5 (owner's answer to Q1): when a period BEGINS still empty, it takes the latest earlier plan — amounts, flexibility and
     * rollover — so nobody starts a month with "No budget yet". Runs once per period (marked in its metadata), so a user who removes
     * every limit later is not overridden. Carried amounts come from the rollover rules ([refreshCarriedIn]), and only from the period
     * right before: no rollover is invented across skipped months.
     */
    suspend fun startPlan(period: BudgetPeriodEntity) {
        if (meta(period).optBoolean(PLAN_STARTED, false)) return
        if (plannedLimits(period.id).isEmpty()) {
            val earlier = db.budgetPeriodDao().all().filter { it.startsOn < period.startsOn }.asReversed()
            val source = earlier.firstOrNull { plannedLimits(it.id).isNotEmpty() }
            if (source != null) copyPlan(source, period, adjacent = source.id == earlier.firstOrNull()?.id, copied = false)
        }
        val fresh = checkNotNull(db.budgetPeriodDao().get(period.id))
        db.budgetPeriodDao().update(fresh.copy(metadata = meta(fresh).put(PLAN_STARTED, true).toString(), version = fresh.version + 1))
    }

    /**
     * Copies [from]'s limits into the empty period [to] (P7 §0.5.2): amount, the flexibility override and the rollover mode (with its
     * cap). carried_in starts at 0; when the periods are adjacent, [to] is linked to [from] so [refreshCarriedIn] computes the carry by
     * the rollover rules. Limits on archived or merged categories are not copied. [copied] marks a user's "Set budget from last month".
     */
    suspend fun copyPlan(from: BudgetPeriodEntity, to: BudgetPeriodEntity, adjacent: Boolean, copied: Boolean) {
        val now = Instant.now(clock).toDbTime()
        val derived = db.debtDao().live().map { it.categoryId }.toSet()
        val live = db.categoryDao().allLive().filter { !it.isArchived && it.mergedIntoCategoryId == null }.map { it.id }.toSet() - derived
        for (limit in db.budgetLimitDao().forPeriod(from.id).filter { it.categoryId in live }) {
            db.budgetLimitDao().insert(
                limit.copy(id = ids.newId(), budgetPeriodId = to.id, carriedInMinor = 0, metadata = "{}", createdAt = now, updatedAt = now, version = 1),
            )
        }
        val target = checkNotNull(db.budgetPeriodDao().get(to.id))
        val metadata = meta(target).also { if (copied) it.put(COPIED, true) }
        db.budgetPeriodDao().update(
            target.copy(
                carriedFromBudgetPeriodId = if (adjacent) from.id else null,
                metadata = metadata.toString(),
                updatedAt = now,
                version = target.version + 1,
            ),
        )
        if (adjacent) refreshCarriedIn(checkNotNull(db.budgetPeriodDao().get(to.id)))
    }

    fun isCopied(period: BudgetPeriodEntity): Boolean = meta(period).optBoolean(COPIED, false)

    private fun meta(period: BudgetPeriodEntity) = runCatching { JSONObject(period.metadata) }.getOrDefault(JSONObject())

    /**
     * A period created early (the salary-date change, or "next period" browsing) is built from a predecessor that is still
     * collecting spend, so its carried_in is provisional. Recompute it until the predecessor has closed, then settle it for good.
     */
    suspend fun refreshCarriedIn(period: BudgetPeriodEntity) {
        if (isSettled(period)) return
        val previousId = period.carriedFromBudgetPeriodId ?: return
        val previous = db.budgetPeriodDao().get(previousId) ?: return
        val spent = db.txnDao().spentByCategory(previousId).associate { it.categoryId to it.spentMinor }
        val before = db.budgetLimitDao().forPeriod(previousId).associateBy { it.categoryId }
        val now = Instant.now(clock).toDbTime()
        for (limit in db.budgetLimitDao().forPeriod(period.id)) {
            val prior = before[limit.categoryId] ?: continue
            val carry = Rollover.carriedIn(
                RolloverMode.parse(prior.rollover),
                prior.rolloverCapMinor?.let(::Money),
                Money(prior.limitMinor + prior.carriedInMinor),
                Money(spent[limit.categoryId] ?: 0L),
            ).minor
            if (carry != limit.carriedInMinor) db.budgetLimitDao().update(limit.copy(carriedInMinor = carry, updatedAt = now, version = limit.version + 1))
        }
        if (isClosed(previous)) {
            val meta = runCatching { JSONObject(period.metadata) }.getOrDefault(JSONObject()).put(SETTLED, true)
            db.budgetPeriodDao().update(period.copy(metadata = meta.toString(), updatedAt = now, version = period.version + 1))
        }
    }

    private fun isSettled(period: BudgetPeriodEntity) = runCatching { JSONObject(period.metadata).optBoolean(SETTLED, false) }.getOrDefault(false)

    private companion object {
        const val SETTLED = "carry_settled"
        const val PLAN_STARTED = "plan_started"
        const val COPIED = "copied_from_previous"
    }
}
