package app.pennypulse.core.data.budget

import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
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
 * Period materialisation (architecture D6) and rollover carrying (S-BU-11). Every function here must run inside the caller's
 * `serializedTransaction`; none of them opens one (the gate is not reentrant).
 */
class PeriodService @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) {
    private val planner = PeriodPlanner(clock)

    fun today(): LocalDate = planner.today()

    fun BudgetPeriodEntity.span() = PeriodSpan(id, LocalDate.parse(startsOn), LocalDate.parse(endsOn))

    /** A period is closed once its last day is before today. Closed periods never change (ADR-02, S-BU-9). */
    fun isClosed(period: BudgetPeriodEntity): Boolean = LocalDate.parse(period.endsOn).isBefore(today())

    /**
     * The period holding [date], creating whatever is missing (S-AD-12, C-07, C-08). Forward chains carry limits only into the
     * first new period; going backwards creates periods with no limits. Never falls back to "the last period".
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
                        carriedFromBudgetPeriodId = if (span.id == resolution.carryLimitsInto?.id) template.id else null,
                        reviewDismissedAt = null, metadata = "{}", createdAt = now, updatedAt = now, version = 1,
                    )
                    db.budgetPeriodDao().insert(next)
                    if (span.id == resolution.carryLimitsInto?.id) carryLimits(template.id, next.id, now)
                    template = next
                }
                // D6 carries limits only into the first period of a chain. When the app was closed for months, the period holding today
                // is the LAST of the chain and would open with no limits ("No budget yet" on Home). It gets the plan as it stood, with no
                // carried-in (rollover across skipped months is not invented).
                val target = resolution.toCreate.last()
                if (resolution.carryLimitsInto != null && resolution.toCreate.size > 1 && target.id != resolution.carryLimitsInto?.id) {
                    copyLimits(all.last().id, target.id, now)
                }
                all = db.budgetPeriodDao().all()
                planner.assertNoOverlap(all.map { it.span() })
                return all.first { date in it.span() }
            }
        }
    }

    /** Copies [from]'s limits into [to] with each carried_in computed from the closing figures (S-BU-11). */
    suspend fun carryLimits(from: String, to: String, now: String) {
        val spent = db.txnDao().spentByCategory(from).associate { it.categoryId to it.spentMinor }
        for (limit in db.budgetLimitDao().forPeriod(from)) {
            val carry = Rollover.carriedIn(
                RolloverMode.parse(limit.rollover),
                limit.rolloverCapMinor?.let(::Money),
                Money(limit.limitMinor + limit.carriedInMinor),
                Money(spent[limit.categoryId] ?: 0L),
            )
            db.budgetLimitDao().insert(
                limit.copy(id = ids.newId(), budgetPeriodId = to, carriedInMinor = carry.minor, createdAt = now, updatedAt = now, version = 1),
            )
        }
    }

    /** The previous plan's limits without any rollover (used when whole periods were skipped). */
    private suspend fun copyLimits(from: String, to: String, now: String) {
        for (limit in db.budgetLimitDao().forPeriod(from)) {
            db.budgetLimitDao().insert(limit.copy(id = ids.newId(), budgetPeriodId = to, carriedInMinor = 0, createdAt = now, updatedAt = now, version = 1))
        }
    }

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
    }
}
