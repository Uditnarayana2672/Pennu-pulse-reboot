package app.pennypulse.core.actions.behaviour

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.BehaviourEngine
import app.pennypulse.domain.behaviour.BehaviourProfile
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.domain.behaviour.CategoryFacts
import app.pennypulse.domain.behaviour.Exclusions
import app.pennypulse.domain.behaviour.FramePeriod
import app.pennypulse.domain.behaviour.FrameWindows
import app.pennypulse.domain.behaviour.LedgerSlice
import app.pennypulse.domain.behaviour.LinkedMoney
import app.pennypulse.domain.behaviour.ProfileBuilder
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.Recoveries
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendChoiceData
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.TxnLinkStore
import app.pennypulse.domain.behaviour.YearResolver
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.LocalDate
import java.time.MonthDay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * The behaviour engine's READ skills (LLD 23 §11.2, P17 part C). The maths is in :core:domain/behaviour; this file only gathers the
 * slice from the existing ports and keeps the profile cache. Nothing here writes.
 */

/** The action executor's write revision: any action write makes the cached profile stale (the money snapshot's rule, LLD 22 §9.3). */
fun interface WriteRevision {
    fun current(): Long
}

/** `overrun_status` input: a budget period and what to leave out ("apart from EMI"). */
data class OverrunQuery(val period: FramePeriod = FramePeriod.ThisPeriod, val exclusions: Exclusions = Exclusions())

/**
 * The behaviour profile (LLD 23 §5.1) for one budget period, kept until a write, a new day or a config change (LLD 23 DS-19: an edit
 * after an answer invalidates it, and the follow-up recomputes).
 */
class ProfileCache(private val revision: WriteRevision) {
    private data class Key(val periodId: String, val asOf: LocalDate, val revision: Long, val rules: BehaviourRules, val links: List<LinkedMoney>)

    private val mutex = Mutex()
    private var cached: Pair<Key, BehaviourProfile?>? = null

    suspend fun get(
        period: PeriodSpan,
        asOf: LocalDate,
        rules: BehaviourRules,
        links: List<LinkedMoney> = emptyList(),
        build: () -> BehaviourProfile?,
    ): BehaviourProfile? = mutex.withLock {
        val key = Key(period.id, asOf, revision.current(), rules, links)
        cached?.takeIf { it.first == key }?.let { return@withLock it.second }
        build().also { cached = key to it }
    }
}

/** Reads the ledger slice a frame needs: the frame's own window plus the three budget periods before its budget period (DS-25). */
class BehaviourLoader(
    private val ledger: LedgerReader,
    private val board: BudgetBoardReader,
    private val periods: PeriodNavigator,
    private val categories: CategoryReader,
    private val rules: BehaviourRulesSource,
    private val cache: ProfileCache,
    private val clock: Clock,
    private val engine: BehaviourEngine = BehaviourEngine(),
    /** The user's choices, names and hidden items. Read fresh every time: they aren't part of the cached profile. */
    private val choices: SpendChoiceStore? = null,
    /** Confirmed money back (LLD 23 §4.4): spending is read at personal cost, and what settled a payment isn't income. */
    private val links: TxnLinkStore? = null,
) {
    suspend fun analyse(frame: QuestionFrame): PennyResult<Analysis> {
        val today = LocalDate.now(clock)
        var history = ledger.history()
        if (history.periods.none { today in it }) {
            periods.prepareCurrent()
            history = ledger.history()
        }
        val spans = history.periods.sortedBy { it.startsOn }
        val window = FrameWindows.resolve(frame.period, spans, today) ?: return PennyResult.Err(PennyError.NotFound)
        val budget = window.budget
        val before = budget?.let { b -> spans.filter { it.endsOn < b.startsOn }.takeLast(HISTORY_PERIODS) }.orEmpty()
        val from = listOfNotNull(window.from, before.firstOrNull()?.startsOn, budget?.startsOn).min()
        val to = listOfNotNull(minOf(window.to, today), budget?.endsOn?.let { minOf(it, today) }).max()
        if (to < from) return PennyResult.Err(PennyError.NotFound)
        val read = ledger.entries(from, to)
        val current = rules.rules()
        val recoveries = Recoveries.of(links?.load().orEmpty())
        // Money for a payment near the end of the window may arrive after it (DS-12), so repayments are looked for a little past it.
        val lastRepayment = minOf(today, to.plusDays(current.repayment.windowDays.toLong()))
        val later = if (lastRepayment > to) LedgerSlice.income(ledger.entries(to.plusDays(1), lastRepayment)) else emptyList()
        val recorded = LedgerSlice(
            spans,
            LedgerSlice.spending(read),
            categoryFacts(budget),
            incoming = LedgerSlice.income(read) + later,
            choices = choices?.load() ?: SpendChoiceData(),
        )
        val slice = recoveries.net(recorded)
        val resolved = frame.copy(otherYear = frame.otherYear ?: otherYear(window.from, window.singleDay, today, slice))
        val asOf = budget?.let { minOf(today, it.endsOn) }
        val profile = if (budget != null && asOf != null) {
            cache.get(budget, asOf, current, recoveries.counted) { ProfileBuilder.build(slice, asOf, current, budget) }
        } else {
            null
        }
        return engine.analyse(slice, resolved, today, current, profile)?.let { PennyResult.Ok(it) } ?: PennyResult.Err(PennyError.NotFound)
    }

    /** Every expense category (archived too, so history keeps its names, DS-08), with the period's limits from the Budget board. */
    private suspend fun categoryFacts(budget: PeriodSpan?): Map<String, CategoryFacts> {
        val all = categories.observe(CategoryKind.EXPENSE).first().map { it.category }
        val rows = budget?.let { board.observeBoard(it.id).first() }?.model?.rows.orEmpty().associateBy { it.limit.categoryId }
        return all.associate { c ->
            val row = rows[c.id]
            c.id to CategoryFacts(
                id = c.id,
                name = c.name,
                templateKey = c.templateKey,
                flexibility = row?.limit?.flexibility?.takeIf { it != (c.flexibility ?: BOARD_DEFAULT_FLEXIBILITY) } ?: c.flexibility,
                limit = row?.figures?.effective,
                fixedOnBoard = row?.fixed == true,
                limitOverride = row?.limit?.flexibility?.takeIf { it != (c.flexibility ?: BOARD_DEFAULT_FLEXIBILITY) },
            )
        }
    }

    /** DS-18: a day the normaliser took as the nearest past one; the same day a year earlier also having entries is worth saying. */
    private suspend fun otherYear(day: LocalDate, singleDay: Boolean, today: LocalDate, slice: LedgerSlice): LocalDate? {
        if (!singleDay) return null
        val earlier = day.minusYears(1)
        val earlierHas = LedgerSlice.spending(ledger.entries(earlier, earlier)).isNotEmpty()
        val resolved = YearResolver.resolve(MonthDay.from(day), today) { date ->
            if (date == earlier) earlierHas else slice.entries.any { it.date == date }
        }
        return resolved.otherYear?.takeIf { resolved.date == day }
    }

    private companion object {
        const val HISTORY_PERIODS = 3

        /** What the Budget board shows for a category with no value of its own; it isn't an override. */
        const val BOARD_DEFAULT_FLEXIBILITY = 3
    }
}

private fun spec(name: ActionName, vararg fields: Pair<String, Sensitivity>) =
    ActionSpec(name, ActionKind.READ, FeatureKey.READS_BASIC, lockSafe = false, outputFields = fields.map { OutputField(it.first, it.second) })

/** `diagnose_spending` (READ, LLD 23 §8.4): one engine call for a frame; every ask but CUT (part G). */
class DiagnoseSpendingAction(private val loader: BehaviourLoader) : Action<QuestionFrame, Analysis> {
    override val spec = spec(
        NAME,
        "from" to Sensitivity.PUBLIC, "to" to Sensitivity.PUBLIC, "total" to Sensitivity.CORE, "entries" to Sensitivity.PUBLIC,
        "observed_days" to Sensitivity.PUBLIC, "days" to Sensitivity.PUBLIC, "review_waiting" to Sensitivity.PUBLIC,
        "finding" to Sensitivity.PUBLIC, "type" to Sensitivity.PUBLIC, "category" to Sensitivity.PUBLIC, "amount" to Sensitivity.CORE,
        "date" to Sensitivity.PUBLIC,
    )

    override suspend fun run(input: QuestionFrame, ctx: ActionContext): PennyResult<Analysis> = loader.analyse(input)

    companion object {
        val NAME = ActionName("diagnose_spending")
    }
}

/** `overrun_status` (READ, LLD 23 §11.2): every budgeted category's verdict by kind; replaces `budget_pace` inside playbooks. */
class OverrunStatusAction(private val loader: BehaviourLoader) : Action<OverrunQuery, Analysis> {
    override val spec = spec(
        NAME,
        "from" to Sensitivity.PUBLIC, "to" to Sensitivity.PUBLIC, "period_elapsed" to Sensitivity.PUBLIC, "plan" to Sensitivity.CORE,
        "spent" to Sensitivity.CORE, "category" to Sensitivity.PUBLIC, "kind" to Sensitivity.PUBLIC, "verdict" to Sensitivity.PUBLIC,
        "limit" to Sensitivity.CORE, "spent_pct" to Sensitivity.PUBLIC, "overrun" to Sensitivity.CORE, "crossing" to Sensitivity.PUBLIC,
        "fixed" to Sensitivity.PUBLIC,
    )

    override suspend fun run(input: OverrunQuery, ctx: ActionContext): PennyResult<Analysis> =
        loader.analyse(QuestionFrame(asks = setOf(SpendAsk.OVERRUN), period = input.period, exclusions = input.exclusions))

    companion object {
        val NAME = ActionName("overrun_status")
    }
}

/** `spend_forecast` (READ, LLD 23 §6, §11.2): where the running period is heading, why, and what a what-if would change. Nothing is written. */
class SpendForecastAction(private val loader: BehaviourLoader) : Action<QuestionFrame, Analysis> {
    override val spec = spec(
        NAME,
        "from" to Sensitivity.PUBLIC, "to" to Sensitivity.PUBLIC, "projected" to Sensitivity.PUBLIC, "actual" to Sensitivity.CORE,
        "total" to Sensitivity.CORE, "plan" to Sensitivity.CORE, "over" to Sensitivity.CORE, "low" to Sensitivity.CORE,
        "high" to Sensitivity.CORE, "habit" to Sensitivity.PUBLIC, "category" to Sensitivity.PUBLIC, "so_far" to Sensitivity.CORE,
        "remaining" to Sensitivity.CORE, "month_end" to Sensitivity.CORE,
    )

    override suspend fun run(input: QuestionFrame, ctx: ActionContext): PennyResult<Analysis> {
        val asks = if (input.whatIfs.isEmpty()) setOf(SpendAsk.FORECAST) else setOf(SpendAsk.FORECAST, SpendAsk.WHAT_IF)
        return loader.analyse(input.copy(asks = asks, period = FramePeriod.ThisPeriod))
    }

    companion object {
        val NAME = ActionName("spend_forecast")
    }
}
