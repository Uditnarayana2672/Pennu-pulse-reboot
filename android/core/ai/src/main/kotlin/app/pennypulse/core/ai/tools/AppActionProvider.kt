package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.DenyReason
import app.pennypulse.core.actions.PolicyDecision
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.analysis.CompareQuery
import app.pennypulse.core.actions.analysis.SpendingQuery
import app.pennypulse.core.actions.analysis.TopCategoriesQuery
import app.pennypulse.core.actions.analysis.TrendQuery
import app.pennypulse.core.actions.budget.BasisQuery
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.BudgetStatusReport
import app.pennypulse.core.actions.budget.PlanTarget
import app.pennypulse.core.actions.budget.SafeToSpendQuery
import app.pennypulse.core.actions.budget.SuggestQuery
import app.pennypulse.core.actions.records.BiggestQuery
import app.pennypulse.core.actions.records.SearchQuery
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.domain.budget.plan.Adjustment
import app.pennypulse.domain.budget.plan.BasisChoice
import app.pennypulse.domain.budget.plan.Strategy
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/** Routes reads through the normal executor. Only the agent-facing boundary changes the existing read output shape. */
class AppActionProvider(actions: ActionCatalog, private val executor: ActionExecutor, private val ledger: LedgerReader, private val policy: PolicyEngine) :
    ToolProvider {
    private val byId = actions.all().filter { it.kind == ActionKind.READ }.associate { spec ->
        val definition = READ_DEFINITIONS.getValue(spec.name.value)
        spec.name.value to definition.descriptor(spec)
    }

    override fun descriptors(): List<ToolDescriptor> = byId.values.toList()

    override suspend fun run(tool: String, resultId: String, args: JsonObject, input: ToolInput, locked: Boolean): PennyResult<ToolResult> {
        val descriptor = byId[tool] ?: return PennyResult.Err(PennyError.NotFound)
        if (!ToolsetSelector.offerable(descriptor)) return PennyResult.Err(PennyError.NotAllowed("not_offered"))
        val ctx = ActionContext(Channel.AGENT, locked || input.prepared.locked)
        val decision = policy.decide(descriptor.spec, ctx)
        if (decision is PolicyDecision.Deny) {
            return PennyResult.Err(if (decision.reason == DenyReason.LOCKED) PennyError.Locked else PennyError.NotAllowed(decision.reason.key))
        }
        if (!RESULT_ID.matches(resultId)) return PennyResult.Err(PennyError.Validation(mapOf("id" to "invalid_tool_result_id")))
        val resolved = try {
            Arguments(descriptor, args, input).bind(tool, ledger)
        } catch (e: BadArg) {
            return PennyResult.Err(PennyError.Validation(mapOf(e.key to "invalid_tool_argument")))
        } catch (_: NoPeriod) {
            return PennyResult.Ok(project(tool, resultId, input, null, empty = true))
        }
        val result = executor.execute(descriptor.spec.name, resolved, ctx)
        return when (result) {
            is PennyResult.Ok -> PennyResult.Ok(project(tool, resultId, input, Arguments(descriptor, args, input).narrow(tool, result.value)))
            is PennyResult.Err -> if (result.error == PennyError.NotFound) {
                PennyResult.Ok(project(tool, resultId, input, null, empty = true))
            } else {
                result
            }
        }
    }

    internal fun project(tool: String, id: String, input: ToolInput, raw: Any?, empty: Boolean = false): ToolResult {
        val builder = Projection(byId.getValue(tool), id, input)
        if (empty) builder.empty = true else READ_DEFINITIONS.getValue(tool).project(builder, raw)
        return builder.finish()
    }

    private companion object {
        val RESULT_ID = Regex("""r[1-9][0-9]*""")
    }
}

private suspend fun Arguments.bind(tool: String, ledger: LedgerReader): Any? = when (tool) {
    "query_ledger" -> ledgerQuery()
    "diagnose_spending" -> spendFrame()
    "overrun_status" -> overrunQuery(ledger)
    "spend_forecast" -> forecastFrame()
    "get_entry" -> requireText("id")
    "get_spending" -> SpendingQuery(period("period", ledger), text("category"))
    "top_categories" -> TopCategoriesQuery(period("period", ledger), int("count"))
    "compare_months" -> CompareQuery(period("period_a", ledger), period("period_b", ledger), text("category"))
    "get_income", "savings_this_month", "spending_by_day", "get_budget_status", "budget_pace", "days_left_in_period",
    "spending_by_account", "unusual_entries", "logging_gaps", "no_spend_days",
    -> period("period", ledger)
    "search_transactions" -> SearchQuery(requireText("words"), period("period", ledger))
    "category_trend" -> TrendQuery(text("category"), int("months"))
    "safe_to_spend" -> SafeToSpendQuery(amount("amount"))
    "biggest_entries" -> BiggestQuery(period("period", ledger), text("category"), int("count"))
    "last_entries" -> int("count")
    "list_categories" -> enum<CategoryKind>("kind")
    "get_balance" -> accountId(requireText("account"), "account")
    "budget_basis" -> BasisQuery(enum("basis"), planTarget())
    "suggest_limits" -> suggestQuery()
    "afford_check", "offer_check", "emi_envelope", "cut_plan" -> affordQuery(ledger, scenario = false)
    "afford_scenario" -> affordQuery(ledger, scenario = true)
    "list_accounts", "list_open_proposals", "list_learned", "streak_status", "recurring_detector" -> Unit
    else -> error("No argument binding for $tool")
}

/** Filters a read's own output by the card's narrowing arguments, the same way the v1 runner does (WorkflowBindings). */
private fun Arguments.narrow(tool: String, value: Any?): Any? = when (tool) {
    "budget_pace" -> (value as BudgetPaceReport).narrow(text("only") == "over_pace", categoryName())
    "get_budget_status" -> (value as BudgetStatusReport).forCategory(categoryName())
    else -> value
}

internal class BadArg(val key: String) : IllegalArgumentException()

private class NoPeriod : IllegalArgumentException()

internal class Arguments(descriptor: ToolDescriptor, args: JsonObject, val input: ToolInput) {
    private val values = mutableMapOf<String, JsonElement>()

    init {
        val schema = descriptor.args.associateBy { it.name }
        for ((key, value) in args) {
            val rule = schema[key] ?: throw BadArg(key)
            if (!rule.accepts(value)) throw BadArg(key)
            values[key] = value
        }
        for ((key, rule) in schema) {
            if (key !in values) {
                rule.default?.let { values[key] = it }
                if (rule.required && key !in values) throw BadArg(key)
            }
        }
    }

    fun text(key: String): String? = (values[key] as? JsonPrimitive)?.content
    fun requireText(key: String): String = text(key) ?: throw BadArg(key)
    fun int(key: String): Int = requireText(key).toInt()
    fun bool(key: String): Boolean = requireText(key).toBooleanStrict()
    fun ids(key: String): Set<String> = (values[key] as? JsonArray).orEmpty().map { (it as JsonPrimitive).content }.toSet()

    inline fun <reified T : Enum<T>> enum(key: String): T = enumValueOf(requireText(key).uppercase())

    fun amount(key: String): Money? {
        val id = text(key) ?: return null
        val value = input.prepared.amounts.firstOrNull { it.id == id }?.takeIf { amount ->
            amount.strong || input.prepared.dateRanges.none { range -> amount.words.any { it in range.words } }
        }?.value
            ?: (input.refs[id.removePrefix("{").removeSuffix("}")] as? Held.Amount)?.money
            ?: throw BadArg(key)
        return value.takeIf { it.minor >= 0 } ?: throw BadArg(key)
    }

    fun accountId(token: String, key: String): String {
        val normalized = token.removePrefix("{").removeSuffix("}")
        if (!ACCOUNT_TOKEN.matches(normalized)) throw BadArg(key)
        val name = (input.tokens.valueOf(normalized) as? Held.Text)?.let { it.standsFor ?: it.text }
        return input.accounts.singleOrNull { it.name == name }?.id ?: throw BadArg(key)
    }

    suspend fun period(key: String, reader: LedgerReader): String {
        val candidate = requireText(key)
        val periods = reader.history().periods
        val today = input.prepared.today
        val period = when (candidate) {
            "this" -> periods.firstOrNull { today in it }
            "last" -> periods.lastOrNull { it.endsOn < today }
            else -> periods.firstOrNull { it.id == candidate.removePrefix("period:") }
        }
        return period?.id ?: throw NoPeriod()
    }

    fun planTarget(): PlanTarget = enum("target_period")

    /** The `category` argument as a name: a slot resolves to a category id, the model may send the name. */
    fun categoryName(): String? = text("category")?.let { value -> input.prepared.categories.firstOrNull { it.id == value }?.name ?: value }

    fun suggestQuery(): SuggestQuery {
        val adjustments = buildList {
            amount("save_more")?.let { add(Adjustment.SaveMore(it)) }
            val cut = int("cut_percent")
            if (cut > 0) ids("cut_category").forEach { add(Adjustment.Cut(it, cut)) }
            ids("keep").forEach { add(Adjustment.Keep(it)) }
        }
        return SuggestQuery(
            enum<BasisChoice>("basis"),
            planTarget(),
            enum<Strategy>("strategy"),
            adjustments,
            amount("savings_goal"),
            bool("include_spikes"),
        )
    }

    private companion object {
        val ACCOUNT_TOKEN = Regex("""ACCOUNT_[1-9][0-9]*""")
    }
}

private fun ToolArgument.accepts(value: JsonElement): Boolean = when (type) {
    "ids" -> value is JsonArray && value.all { it is JsonPrimitive && it.isString && it.content.isNotBlank() }
    "string" -> value is JsonPrimitive && value.isString && value.content.isNotBlank() && (choices.isEmpty() || value.content in choices)
    "integer" ->
        value is JsonPrimitive &&
            !value.isString &&
            value.intOrNull?.let { it >= (minimum ?: Int.MIN_VALUE) && it <= (maximum ?: Int.MAX_VALUE) } == true
    "boolean" -> value is JsonPrimitive && !value.isString && value.booleanOrNull != null
    else -> false
}
