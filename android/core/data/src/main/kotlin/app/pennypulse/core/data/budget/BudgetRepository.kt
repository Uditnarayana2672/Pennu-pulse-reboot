package app.pennypulse.core.data.budget

import androidx.room.withTransaction
import app.pennypulse.core.data.ClosedPeriodFreezer
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.budget.BoardModel
import app.pennypulse.domain.budget.BoardUnbudgeted
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.IncomeSplit
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.category.BudgetLimitValidator
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** One screenful for the Budget page. */
data class BoardData(
    val periodId: String,
    val span: PeriodSpan,
    val closed: Boolean,
    val isCurrent: Boolean,
    val hasPrevious: Boolean,
    /** S-BU-1 / C-15: forward is allowed from the current period or any earlier one, never from the +1 period. */
    val hasNext: Boolean,
    val percentages: BucketPercentages,
    val model: BoardModel,
    /** Starts after today (P7 §0.5): "An upcoming period. Limits you set here start when it begins." */
    val isUpcoming: Boolean = false,
    /** "Set budget from last month" is offered: this period has no limits and the one before it has some. */
    val canCopyPrevious: Boolean = false,
    /** The limits came from "Set budget from last month". */
    val copiedFromPrevious: Boolean = false,
)

/** What the limit sheet opens with. */
data class LimitSeed(
    val categoryId: String,
    val name: String,
    val icon: String,
    val bucket: Bucket,
    val exists: Boolean,
    val limit: Money?,
    val rollover: RolloverMode,
    val flexibility: Int,
    val categoryFlexibility: Int,
)

class ClosedPeriodException : IllegalStateException("Closed periods never change")

class BudgetRepository @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) : PeriodNavigator {
    private val periods = PeriodService(db, clock, ids)
    private val planner = PeriodPlanner(clock)

    /** The id of the period holding today, materialised if the clock has moved into a new one. Also settles provisional carry-ins. */
    override suspend fun prepareCurrent(): String = db.serializedTransaction {
        val current = periods.ensureFor(LocalDate.now(clock))
        periods.startPlan(current)
        db.budgetPeriodDao().all().filter { it.carriedFromBudgetPeriodId != null }.forEach { periods.refreshCarriedIn(db.budgetPeriodDao().get(it.id)!!) }
        current.id
    }

    /** Forward navigation, capped at +1 (C-15). Creates that one period on first use; returns null when forward is not allowed. */
    override suspend fun nextPeriodId(fromId: String): String? = db.serializedTransaction {
        val all = db.budgetPeriodDao().all()
        val from = all.firstOrNull { it.id == fromId } ?: return@serializedTransaction null
        val spans = all.map { with(periods) { it.span() } }
        if (!planner.canNavigateForward(spans.first { it.id == fromId }, spans)) return@serializedTransaction null
        val following = all.firstOrNull { it.startsOn > from.endsOn }
            ?: periods.ensureFor(LocalDate.parse(from.endsOn).plusDays(1))
        periods.refreshCarriedIn(following)
        following.id
    }

    override suspend fun previousPeriodId(fromId: String): String? = db.budgetPeriodDao().all().let { all ->
        val index = all.indexOfFirst { it.id == fromId }
        if (index > 0) all[index - 1].id else null
    }

    fun observeBoard(periodId: String): Flow<BoardData?> =
        db.invalidationTracker.createFlow("budget_period", "budget_limit", "txn", "category").map { db.withTransaction { board(periodId) } }

    private suspend fun board(periodId: String): BoardData? {
        val all = db.budgetPeriodDao().all()
        val period = all.firstOrNull { it.id == periodId } ?: return null
        val span = with(periods) { period.span() }
        val today = LocalDate.now(clock)
        val spans = all.map { with(periods) { it.span() } }
        val categories = db.categoryDao().allLive().associateBy { it.id }
        val limits = db.budgetLimitDao().forPeriod(periodId)
        val spent = db.txnDao().spentByCategory(periodId).associate { it.categoryId to it.spentMinor }
        val boardLimits = db.boardLimits(periodId, categories)
        val limited = limits.map { it.categoryId }.toSet()
        val unbudgeted = categories.values.filter {
            it.kind == "expense" &&
                !it.isArchived &&
                it.id !in limited &&
                it.mergedIntoCategoryId == null &&
                !(it.templateKey ?: "").startsWith("unaccounted_")
        }.map { BoardUnbudgeted(it.id, it.name, it.icon, Money(spent[it.id] ?: 0L)) }
        val pct = BucketPercentages(period.pctNeeds, period.pctWants, period.pctFuture, period.pctDebt)
        val model = BudgetBoardBuilder.build(
            span,
            today,
            Money(period.expectedIncomeMinor),
            pct,
            boardLimits,
            unbudgeted,
            period.carriedFromBudgetPeriodId != null,
        )
        val index = all.indexOfFirst { it.id == periodId }
        val previous = all.getOrNull(index - 1)
        val closed = periods.isClosed(period)
        return BoardData(
            periodId,
            span,
            closed = closed,
            isCurrent = today in span,
            hasPrevious = index > 0,
            hasNext = planner.canNavigateForward(span, spans, today),
            percentages = pct,
            model = model,
            isUpcoming = span.startsOn.isAfter(today),
            canCopyPrevious = !closed && limits.isEmpty() && previous != null && db.budgetLimitDao().forPeriod(previous.id).isNotEmpty(),
            copiedFromPrevious = periods.isCopied(period),
        )
    }

    /**
     * "Set budget from last month" (P7 §0.5.2): copies each of the previous period's limits — amount, flexibility, rollover — into
     * [periodId]. Only on an open period with no limits yet, so it never overwrites. Carried amounts are not copied: the rollover rules
     * compute them. Returns how many limits were copied.
     */
    suspend fun copyFromPrevious(periodId: String): Int = db.serializedTransaction {
        val period = openPeriod(periodId)
        require(db.budgetLimitDao().forPeriod(period.id).isEmpty()) { "This period already has limits" }
        val all = db.budgetPeriodDao().all()
        val previous = checkNotNull(all.getOrNull(all.indexOfFirst { it.id == period.id } - 1)) { "No previous period" }
        periods.copyPlan(previous, period, adjacent = true, copied = true)
        db.budgetLimitDao().forPeriod(period.id).size
    }

    suspend fun limitSeed(periodId: String, categoryId: String): LimitSeed = db.withTransaction {
        val c = checkNotNull(db.categoryDao().get(categoryId)) { "Category not found" }
        val l = db.budgetLimitDao().find(periodId, categoryId)
        // P7 §0.4.4: the category's stored default, else 1 for DEBT (committed) and 3 for the rest.
        val categoryFlex = c.flexibility ?: if (c.defaultBucket == Bucket.DEBT.name) 1 else DEFAULT_FLEX
        LimitSeed(
            categoryId = c.id, name = c.name, icon = c.icon,
            bucket =
            l?.let { ClosedPeriodFreezer.bucketOf(it, c.defaultBucket?.let(Bucket::parse) ?: Bucket.NEEDS) }
                ?: (c.defaultBucket?.let(Bucket::parse) ?: Bucket.NEEDS),
            exists = l != null, limit = l?.let { Money(it.limitMinor) }, rollover = l?.let { RolloverMode.parse(it.rollover) } ?: RolloverMode.NONE,
            flexibility = l?.flexibilityOverride ?: categoryFlex, categoryFlexibility = categoryFlex,
        )
    }

    /**
     * S-BU-8/9/13. Creates or updates ONE row, keyed on (period, category); no other period's row is read or written, and a closed
     * period is refused outright. [rollover] null leaves the stored mode (and cap) untouched, so a `carry_capped` limit is never
     * flattened by a UI that only offers two chips (ADR-04).
     */
    suspend fun saveLimit(periodId: String, categoryId: String, limit: Money, rollover: RolloverMode?, flexibility: Int?) = db.serializedTransaction {
        val period = openPeriod(periodId)
        require(limit.minor in 0..Money.MAX_ENTRY.minor) { "Enter a limit between ₹0 and ₹99,99,99,999" }
        require(flexibility == null || flexibility in 1..5) { "Flexibility is 1 to 5" }
        val category = checkNotNull(db.categoryDao().get(categoryId)?.takeIf { it.deletedAt == null }) { "Category not found" }
        BudgetLimitValidator.validate(CategoryKind.valueOf(category.kind.uppercase()), category.defaultBucket?.let(Bucket::parse))?.let {
            throw app.pennypulse.core.database.dao.RuleViolationException(it)
        }
        val now = Instant.now(clock).toDbTime()
        // ADR-02: the override is stored only when it differs from the category default, so an untouched control freezes nothing.
        val override = flexibility?.takeIf { it != category.flexibility }
        val existing = db.budgetLimitDao().find(period.id, categoryId)
        if (existing == null) {
            db.budgetLimitDao().insert(
                BudgetLimitEntity(
                    id = ids.newId(), userId = LocalUser.ID, budgetPeriodId = period.id, categoryId = categoryId, limitMinor = limit.minor,
                    flexibilityOverride = override, rollover = (rollover ?: RolloverMode.NONE).stored, createdAt = now, updatedAt = now,
                ),
            )
        } else {
            val mode = rollover ?: RolloverMode.parse(existing.rollover)
            db.budgetLimitDao().update(
                existing.copy(
                    limitMinor = limit.minor,
                    flexibilityOverride = if (flexibility == null) existing.flexibilityOverride else override,
                    rollover = mode.stored,
                    rolloverCapMinor = if (mode == RolloverMode.CARRY_CAPPED) existing.rolloverCapMinor else null,
                    updatedAt = now,
                    version = existing.version + 1,
                ),
            )
        }
    }

    suspend fun removeLimit(periodId: String, categoryId: String) = db.serializedTransaction {
        val period = openPeriod(periodId)
        db.budgetLimitDao().find(period.id, categoryId)?.let { db.budgetLimitDao().softDelete(it.id, Instant.now(clock).toDbTime()) }
        Unit
    }

    /** S-BU-3: this period only. The baseline in Settings is untouched. */
    suspend fun saveIncomeSplit(periodId: String, income: Money, pct: BucketPercentages) = db.serializedTransaction {
        val period = openPeriod(periodId)
        require(income.minor in 1..Money.MAX_ENTRY.minor) { "Enter your expected income" }
        require(IncomeSplit.isValid(pct)) { "BUCKET_PERCENTAGES_INVALID" }
        db.budgetPeriodDao().update(
            period.copy(
                expectedIncomeMinor = income.minor,
                pctNeeds = pct.needs,
                pctWants = pct.wants,
                pctFuture = pct.future,
                pctDebt = pct.debt,
                updatedAt = Instant.now(clock).toDbTime(),
                version = period.version + 1,
            ),
        )
    }

    suspend fun period(periodId: String): BudgetPeriodEntity? = db.budgetPeriodDao().get(periodId)

    private suspend fun openPeriod(periodId: String): BudgetPeriodEntity {
        val period = checkNotNull(db.budgetPeriodDao().get(periodId)?.takeIf { it.deletedAt == null }) { "Period not found" }
        if (periods.isClosed(period)) throw ClosedPeriodException()
        return period
    }
}
