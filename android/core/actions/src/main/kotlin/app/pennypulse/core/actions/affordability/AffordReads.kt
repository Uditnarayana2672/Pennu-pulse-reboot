package app.pennypulse.core.actions.affordability

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.actions.behaviour.BehaviourLoader
import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.AffordEngine
import app.pennypulse.domain.affordability.AffordFacts
import app.pennypulse.domain.affordability.AffordFactsReader
import app.pennypulse.domain.affordability.AffordRequest
import app.pennypulse.domain.affordability.AffordRulesSource
import app.pennypulse.domain.affordability.CutOutcome
import app.pennypulse.domain.affordability.Decision
import app.pennypulse.domain.affordability.FinancialState
import app.pennypulse.domain.affordability.HabitInput
import app.pennypulse.domain.affordability.InsightBuilder
import app.pennypulse.domain.affordability.InsightPack
import app.pennypulse.domain.affordability.LayeredReport
import app.pennypulse.domain.affordability.PastOutcome
import app.pennypulse.domain.affordability.ReportBuilder
import app.pennypulse.domain.affordability.ScenarioEvent
import app.pennypulse.domain.affordability.SpendingChange
import app.pennypulse.domain.affordability.StateBuilder
import app.pennypulse.domain.affordability.Tier
import app.pennypulse.domain.affordability.Tiers
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.behaviour.FramePeriod
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.LocalDate

/*
 * The affordability READ skills (LLD 24 §13, LLD 22 §8.2): `afford_check`, `afford_scenario`, `emi_envelope`, `offer_check`, `cut_plan`.
 * The maths is in :core:domain/affordability; these only read the facts through the port, run the engine once and hand the answer back.
 * Nothing here writes (AF-C8): a proposal is built from the answer and saved through ActionExecutor by the chat, in part G.
 */

/** What a "what if" changes on top of the request: waiting, a bonus, or a different EMI length or down payment. */
data class ScenarioChange(
    val waitUntil: LocalDate? = null,
    val extraIncome: Long? = null,
    val extraIncomeOn: LocalDate? = null,
    val months: Int? = null,
    val downPaymentMinor: Long? = null,
)

/** The input of the five skills: the request the normaliser built, and, for `afford_scenario`, the change to try. */
data class AffordQuery(val request: AffordRequest, val change: ScenarioChange? = null, val case: AffordCase? = null)

/** What one run of the engine knows, kept together so the five skills show different views of the same answer. */
data class AffordAnswer(
    val request: AffordRequest,
    val state: FinancialState,
    val decision: Decision,
    val pack: InsightPack,
    val report: LayeredReport,
    val tier: Tier,
    /** `cut_plan` only: the cuts the optimiser suggests and what they free. */
    val cut: CutOutcome? = null,
    /** This period's effective limit by category id, so a cut can become a lower limit (N27, N33). */
    val limits: Map<String, Long> = emptyMap(),
)

/** The habits the behaviour engine saw this period, for the insight pack's levers. Empty until the user has history. */
fun interface AffordHabits {
    suspend fun habits(): List<HabitInput>

    companion object {
        val NONE = AffordHabits { emptyList() }
    }
}

/** The habits the behaviour engine sees in this period: a habit's own ledger amount may be said plainly (LLD 23 claims), so the claim is LEDGER. */
class BehaviourHabits(private val loader: BehaviourLoader) : AffordHabits {
    override suspend fun habits(): List<HabitInput> {
        val analysis = (loader.analyse(QuestionFrame(asks = setOf(SpendAsk.FORECAST), period = FramePeriod.ThisPeriod)) as? PennyResult.Ok)?.value
        return analysis?.forecast?.habits.orEmpty().filter { !it.hidden }.map { HabitInput(it.id, it.categoryName, it.monthEnd.minor, setOf(Claim.LEDGER)) }
    }
}

/** Reads the facts once, rebuilds the state and runs the engine, the insight pack and the report. */
class AffordRunner(
    private val facts: AffordFactsReader,
    private val rules: AffordRulesSource,
    private val behaviour: BehaviourRulesSource,
    private val habits: AffordHabits,
    private val clock: Clock,
    private val past: AffordPast = AffordPast.NONE,
    private val metrics: (String, Int) -> Unit = { _, _ -> },
) {
    suspend fun answer(
        query: AffordQuery,
        withCuts: Boolean = false,
    ): PennyResult<AffordAnswer> {
        val read = facts.read()
        val data = (read as? PennyResult.Ok)?.value ?: return (read as PennyResult.Err)
        val current = rules.rules()
        val request = apply(query)
        val case = query.case
        val facts = case?.overrides?.applyTo(data) ?: data
        val habitList = habits.habits()
        val before = clock.millis()
        val lastTime = past.latest(request)
        // AF-E70: the same question over the same data is not worked out again; the key is everything the answer is built from.
        val key = CacheKey(facts, request, case?.session?.cuts, withCuts, habitList, lastTime)
        last?.takeIf { it.first == key }?.let { return PennyResult.Ok(it.second) }
        val state = StateBuilder(clock, current, behaviour.rules()).build(facts, request)
        val engine = AffordEngine(current)
        val cut = if (withCuts) engine.suggestCuts(request, state) else null
        val decision = engine.evaluate(request, state, cut?.changes ?: case?.session?.cuts.orEmpty())
        val pack = InsightBuilder(current).build(request, state, decision, habitList, lastTime)
        val answer = AffordAnswer(
            request,
            state,
            decision,
            pack,
            ReportBuilder(current).build(request, state, decision, pack),
            Tiers.of(request, state, current),
            cut,
            facts.periods.first().lines.associate { it.categoryId to it.effective },
        )
        last = key to answer
        metrics("afford.evaluate_ms", (clock.millis() - before).toInt())
        return PennyResult.Ok(answer)
    }

    @Volatile
    private var last: Pair<CacheKey, AffordAnswer>? = null

    private data class CacheKey(
        val facts: AffordFacts,
        val request: AffordRequest,
        val cuts: List<SpendingChange>?,
        val withCuts: Boolean,
        val habits: List<HabitInput>,
        val past: PastOutcome?,
    )

    private fun apply(query: AffordQuery): AffordRequest {
        val base = query.case?.request ?: query.request
        val change = query.change ?: return base
        var request = base
        change.waitUntil?.let { request = request.copy(deadline = it) }
        val bonus = change.extraIncome
        val on = change.extraIncomeOn
        if (bonus != null && bonus > 0 && on != null) request = request.copy(scenario = request.scenario + ScenarioEvent(on, bonus, "scenario"))
        if (change.months != null || change.downPaymentMinor != null) {
            request = request.copy(
                offers = request.offers.map { o ->
                    o.copy(months = change.months ?: o.months, downPaymentMinor = change.downPaymentMinor ?: o.downPaymentMinor)
                },
            )
        }
        return request
    }
}

private fun affordSpec(name: ActionName) =
    ActionSpec(name, ActionKind.READ, FeatureKey.READS_BASIC, lockSafe = false, outputFields = COMMON.map { OutputField(it.first, it.second) })

private val COMMON = arrayOf(
    "status" to Sensitivity.PUBLIC, "method" to Sensitivity.PUBLIC, "tier" to Sensitivity.PUBLIC, "grade" to Sensitivity.PUBLIC,
    "safe_today" to Sensitivity.CORE, "full_date" to Sensitivity.PUBLIC, "amount" to Sensitivity.CORE, "needs" to Sensitivity.PUBLIC,
    "lowest" to Sensitivity.CORE, "lowest_date" to Sensitivity.PUBLIC, "option" to Sensitivity.PUBLIC, "total" to Sensitivity.CORE,
    "extra" to Sensitivity.CORE, "risk" to Sensitivity.PUBLIC, "eligible" to Sensitivity.PUBLIC, "why" to Sensitivity.PUBLIC,
    "free" to Sensitivity.CORE, "until" to Sensitivity.PUBLIC, "open" to Sensitivity.CORE, "commitments" to Sensitivity.CORE,
    "spending" to Sensitivity.CORE, "cushion" to Sensitivity.CORE, "change" to Sensitivity.PUBLIC, "value" to Sensitivity.CORE,
    "assumption" to Sensitivity.PUBLIC, "months" to Sensitivity.PUBLIC, "monthly" to Sensitivity.CORE, "category" to Sensitivity.PUBLIC,
    "reduce_by" to Sensitivity.CORE, "freed" to Sensitivity.CORE, "gap" to Sensitivity.CORE, "safe_by" to Sensitivity.PUBLIC,
)

/** `afford_check`: the decision for a request, its insight pack and its layered report (N15 to N30). */
class AffordCheckAction(private val runner: AffordRunner) : Action<AffordQuery, AffordAnswer> {
    override val spec = affordSpec(NAME)

    override suspend fun run(
        input: AffordQuery,
        ctx: ActionContext,
    ): PennyResult<AffordAnswer> = runner.answer(input)

    companion object {
        val NAME = ActionName("afford_check")
    }
}

/** `afford_scenario`: the same, with one change tried ("what if I wait till 1 Jan", "if I get my bonus"). */
class AffordScenarioAction(private val runner: AffordRunner) : Action<AffordQuery, AffordAnswer> {
    override val spec = affordSpec(NAME)

    override suspend fun run(
        input: AffordQuery,
        ctx: ActionContext,
    ): PennyResult<AffordAnswer> = runner.answer(input)

    companion object {
        val NAME = ActionName("afford_scenario")
    }
}

/** `emi_envelope`: the largest monthly payment that keeps the cushion, per number of months (N17), for a shopper with no offer yet. */
class EmiEnvelopeAction(private val runner: AffordRunner) : Action<AffordQuery, AffordAnswer> {
    override val spec = affordSpec(NAME)

    override suspend fun run(
        input: AffordQuery,
        ctx: ActionContext,
    ): PennyResult<AffordAnswer> = runner.answer(input)

    companion object {
        val NAME = ActionName("emi_envelope")
    }
}

/** `offer_check`: an offer the user quoted, run through G1 to G7 with its real cost (N19, N25). */
class OfferCheckAction(private val runner: AffordRunner) : Action<AffordQuery, AffordAnswer> {
    override val spec = affordSpec(NAME)

    override suspend fun run(
        input: AffordQuery,
        ctx: ActionContext,
    ): PennyResult<AffordAnswer> = runner.answer(input)

    companion object {
        val NAME = ActionName("offer_check")
    }
}

/** `cut_plan`: the fewest spending cuts that make paying in full safe by the date (N27). */
class CutPlanAction(private val runner: AffordRunner) : Action<AffordQuery, AffordAnswer> {
    override val spec = affordSpec(NAME)

    override suspend fun run(
        input: AffordQuery,
        ctx: ActionContext,
    ): PennyResult<AffordAnswer> = runner.answer(input, withCuts = true)

    companion object {
        val NAME = ActionName("cut_plan")
    }
}
