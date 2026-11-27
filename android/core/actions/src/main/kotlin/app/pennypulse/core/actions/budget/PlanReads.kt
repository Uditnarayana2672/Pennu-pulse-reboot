package app.pennypulse.core.actions.budget

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.budget.plan.Adjustment
import app.pennypulse.domain.budget.plan.BasisChoice
import app.pennypulse.domain.budget.plan.BasisReport
import app.pennypulse.domain.budget.plan.BudgetBasis
import app.pennypulse.domain.budget.plan.LimitSuggester
import app.pennypulse.domain.budget.plan.PlanCategory
import app.pennypulse.domain.budget.plan.PlanEntry
import app.pennypulse.domain.budget.plan.RecurringDetector
import app.pennypulse.domain.budget.plan.RecurringItem
import app.pennypulse.domain.budget.plan.Strategy
import app.pennypulse.domain.budget.plan.Suggestion
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/*
 * The three code skills of "set my budget for next month" (LLD 22 §14.3, P16a part D). All READ: they compute, they write nothing.
 * The maths is in :core:domain (`BudgetPlanning.kt`); this file only gathers the data from the existing ports.
 */

/** Which period the plan is for: the one holding today, or the next one (created on first use, C-15). */
enum class PlanTarget { THIS, NEXT }

data class BasisQuery(val basis: BasisChoice, val target: PlanTarget)

data class SuggestQuery(
    val basis: BasisChoice,
    val target: PlanTarget,
    val strategy: Strategy,
    val adjustments: List<Adjustment> = emptyList(),
    val savingsGoal: Money? = null,
    val includeSpikes: Boolean = false,
)

/** What the skills read once: the basis maths, the categories as the target period sees them, and the recurring bills. */
data class PlanningFacts(
    val basis: BasisReport,
    val categories: List<PlanCategory>,
    val targetPeriod: PeriodSpan,
    val recurring: List<RecurringItem>,
    /** The target period already has limits (BG-03). */
    val targetHasLimits: Boolean,
    val categoryNames: Map<String, String>,
)

data class SuggestResult(val facts: PlanningFacts, val suggestion: Suggestion)

data class RecurringReport(val items: List<RecurringItem>, val categoryNames: Map<String, String>)

internal class PlanningLoader(
    private val ledger: LedgerReader,
    private val board: BudgetBoardReader,
    private val periods: PeriodNavigator,
    private val profile: ProfileReader,
    private val clock: Clock,
) {
    suspend fun load(choice: BasisChoice, target: PlanTarget): PennyResult<PlanningFacts> {
        val today = LocalDate.now(clock)
        val currentId = periods.prepareCurrent()
        val targetId = if (target == PlanTarget.NEXT) periods.nextPeriodId(currentId) ?: return PennyResult.Err(PennyError.NotFound) else currentId
        val spans = ledger.history().periods.sortedBy { it.startsOn }
        val targetSpan = spans.firstOrNull { it.id == targetId } ?: return PennyResult.Err(PennyError.NotFound)
        val targetBoard = board.observeBoard(targetId).first() ?: return PennyResult.Err(PennyError.NotFound)
        val currentBoard = if (targetId == currentId) targetBoard else board.observeBoard(currentId).first()
        val window = spans.filter { it.endsOn < today }.takeLast(HISTORY_PERIODS) + listOfNotNull(spans.firstOrNull { today in it })
        val entries = if (window.isEmpty()) emptyList() else ledger.entries(window.minOf { it.startsOn }, today)
        val counted = entries.filter { e ->
            e.txn.direction == "out" && !e.txn.isExcluded && !e.needsReview && e.txn.categoryId != null && bucketOf(e.txn.bucket) != Bucket.EXCLUDED
        }
        val planEntries = counted.map { PlanEntry(it.txn.id, checkNotNull(it.txn.categoryId), it.txn.occurredOn, it.txn.amount, it.txn.note) }
        val recurring = RecurringDetector.fixedCategories(spans, planEntries)
        val seen = counted.associate { checkNotNull(it.txn.categoryId) to bucketOf(it.txn.bucket) }
        val currentLimits = currentBoard?.model?.rows.orEmpty().associateBy { it.limit.categoryId }.mapValues { it.value.limit }
        val targetLimits = targetBoard.model.rows.associateBy { it.limit.categoryId }.mapValues { it.value.limit }
        val unbudgeted = targetBoard.model.unbudgeted
        val ids = (targetLimits.keys + unbudgeted.map { it.categoryId } + currentLimits.keys).toList()
        val names = (targetLimits.values + currentLimits.values).associate { it.categoryId to it.name } + unbudgeted.associate { it.categoryId to it.name }
        val categories = ids.mapNotNull { id ->
            val own: BoardLimit? = targetLimits[id]
            val known = own ?: currentLimits[id]
            val bucket = known?.bucket ?: seen[id] ?: Bucket.WANTS
            if (bucket == Bucket.EXCLUDED) return@mapNotNull null
            PlanCategory(
                id = id,
                name = names.getValue(id),
                bucket = bucket,
                rollover = known?.rollover ?: RolloverMode.NONE,
                currentLimit = (own ?: known)?.limit?.takeIf { it.minor > 0 },
                fixed = id in recurring || known?.let { BudgetCommitted.isCommitted(it) } == true,
                spentInTarget = own?.spent ?: unbudgeted.firstOrNull { it.categoryId == id }?.spent ?: Money.ZERO,
            )
        }.sortedBy { it.name.lowercase() }
        val income = targetBoard.model.header.expectedIncome.takeIf { it.minor > 0 }
            ?: profile.profile.first()?.monthlyIncomeMinor?.takeIf { it > 0 }?.let(::Money)
        val report = BudgetBasis.compute(choice, today, spans, planEntries, categories, income)
        return PennyResult.Ok(
            PlanningFacts(
                report,
                categories,
                targetSpan,
                RecurringDetector.detect(spans, planEntries),
                targetLimits.isNotEmpty(),
                names,
            ),
        )
    }

    private fun bucketOf(stored: String?): Bucket? = stored?.let { runCatching { Bucket.parse(it) }.getOrNull() }
}

private object BudgetCommitted {
    /** One idea of committed for the board, pace and planning (LLD 23 §4.3): the board's fixed flag, or the existing committed rule. */
    fun isCommitted(limit: BoardLimit): Boolean =
        limit.fixed || app.pennypulse.domain.budget.BudgetBoardBuilder.isCommitted(limit.bucket, limit.flexibility)
}

private const val HISTORY_PERIODS = 3

private fun read(name: ActionName, vararg fields: Pair<String, Sensitivity>) =
    ActionSpec(name, ActionKind.READ, FeatureKey.READS_BASIC, lockSafe = false, outputFields = fields.map { OutputField(it.first, it.second) })

private val BASIS_FIELDS = arrayOf(
    "basis" to Sensitivity.PUBLIC, "days_used" to Sensitivity.PUBLIC, "days_total" to Sensitivity.PUBLIC, "projected" to Sensitivity.PUBLIC,
    "total_spent" to Sensitivity.CORE, "income" to Sensitivity.CORE, "savings" to Sensitivity.CORE, "days_of_data" to Sensitivity.PUBLIC,
    "periods_of_data" to Sensitivity.PUBLIC, "thin_data" to Sensitivity.PUBLIC, "target_starts_on" to Sensitivity.PUBLIC,
    "target_ends_on" to Sensitivity.PUBLIC, "target_has_limits" to Sensitivity.PUBLIC,
    "category" to Sensitivity.PUBLIC, "category_id" to Sensitivity.PUBLIC, "spent" to Sensitivity.CORE, "average_3" to Sensitivity.CORE,
    "current_limit" to Sensitivity.CORE, "fixed" to Sensitivity.PUBLIC, "rollover" to Sensitivity.PUBLIC, "trend" to Sensitivity.PUBLIC,
    "spike_count" to Sensitivity.PUBLIC, "spike_total" to Sensitivity.CORE,
)

/** `budget_basis` (READ): per category what the basis period spent (projected when unfinished), the 3-period average, spikes and trend. */
class BudgetBasisAction internal constructor(private val loader: PlanningLoader) : Action<BasisQuery, PlanningFacts> {
    constructor(ledger: LedgerReader, board: BudgetBoardReader, periods: PeriodNavigator, profile: ProfileReader, clock: Clock) :
        this(PlanningLoader(ledger, board, periods, profile, clock))

    override val spec = read(NAME, *BASIS_FIELDS)

    override suspend fun run(input: BasisQuery, ctx: ActionContext): PennyResult<PlanningFacts> = loader.load(input.basis, input.target)

    companion object {
        val NAME = ActionName("budget_basis")
    }
}

/** `suggest_limits` (READ): one suggested limit per category, computed here. The model picks the strategy and never writes an amount. */
class SuggestLimitsAction internal constructor(private val loader: PlanningLoader) : Action<SuggestQuery, SuggestResult> {
    constructor(ledger: LedgerReader, board: BudgetBoardReader, periods: PeriodNavigator, profile: ProfileReader, clock: Clock) :
        this(PlanningLoader(ledger, board, periods, profile, clock))

    override val spec = read(
        NAME,
        "category" to Sensitivity.PUBLIC, "category_id" to Sensitivity.PUBLIC, "limit" to Sensitivity.CORE, "change" to Sensitivity.PUBLIC,
        "reason" to Sensitivity.PUBLIC, "total" to Sensitivity.CORE, "ceiling" to Sensitivity.CORE, "scaled_to_income" to Sensitivity.PUBLIC,
        "freed" to Sensitivity.CORE, "shortfall" to Sensitivity.CORE, "no_history" to Sensitivity.PUBLIC,
    )

    override suspend fun run(input: SuggestQuery, ctx: ActionContext): PennyResult<SuggestResult> =
        when (val facts = loader.load(input.basis, input.target)) {
            is PennyResult.Err -> facts
            is PennyResult.Ok -> PennyResult.Ok(
                SuggestResult(
                    facts.value,
                    LimitSuggester.suggest(
                        input.strategy,
                        input.adjustments,
                        facts.value.basis,
                        facts.value.categories,
                        input.savingsGoal ?: Money.ZERO,
                        input.includeSpikes,
                    ),
                ),
            )
        }

    companion object {
        val NAME = ActionName("suggest_limits")
    }
}

/** `recurring_detector` (READ): bills that come back every period, by category. */
class RecurringDetectorAction internal constructor(private val loader: PlanningLoader) : Action<Unit, RecurringReport> {
    constructor(ledger: LedgerReader, board: BudgetBoardReader, periods: PeriodNavigator, profile: ProfileReader, clock: Clock) :
        this(PlanningLoader(ledger, board, periods, profile, clock))

    override val spec = read(
        NAME,
        "category" to Sensitivity.PUBLIC,
        "label" to Sensitivity.NOTE,
        "typical" to Sensitivity.CORE,
        "periods_seen" to Sensitivity.PUBLIC,
    )

    override suspend fun run(input: Unit, ctx: ActionContext): PennyResult<RecurringReport> =
        when (val facts = loader.load(BasisChoice.LAST_PERIOD, PlanTarget.THIS)) {
            is PennyResult.Err -> facts
            is PennyResult.Ok -> PennyResult.Ok(RecurringReport(facts.value.recurring, facts.value.categoryNames))
        }

    companion object {
        val NAME = ActionName("recurring_detector")
    }
}
