package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.PolicyDecision
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.ai.privacy.AccountMasker
import app.pennypulse.core.ai.privacy.AccountName
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.TokenTable
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class Toolset(val capability: String) {
    RECORDS("Find entries, totals, date ranges and logging gaps"),
    CATEGORIES("List categories and see their usage"),
    ACCOUNTS("Read balances and spending by account"),
    BUDGETS("Check limits, pace and safe-to-spend"),
    ANALYSIS("Compare budget periods and see spending, savings and trends"),
    SETTINGS("Export a file from the Settings screen"),
    LEARNING("Read learned words, proposals and streaks"),
}

data class ToolArgument(
    val name: String,
    val type: String,
    val meaning: String,
    val default: JsonPrimitive? = null,
    val required: Boolean = false,
    val choices: List<String> = emptyList(),
    val minimum: Int? = null,
    val maximum: Int? = null,
) {
    internal fun schema() = buildJsonObject {
        put("description", meaning)
        if (type == "ids") {
            put("type", "array")
            put("items", buildJsonObject { put("type", "string") })
        } else {
            put("type", type)
        }
        default?.let { put("default", it) }
        if (choices.isNotEmpty()) put("enum", JsonArray(choices.map(::JsonPrimitive)))
        minimum?.let { put("minimum", it) }
        maximum?.let { put("maximum", it) }
    }
}

enum class ToolType(val unit: String? = null) {
    TEXT,
    ID,
    ACCOUNT,
    DATE,
    COUNT,
    FLAG,
    PERCENT("basis points, 10000 = 100%"),
    SHARE("0–1"),
    MONEY("INR minor units, ref"),
    MEASURE("money ref, count or share"),
}

data class ToolField(
    val key: String,
    val type: ToolType,
    val meaning: String,
    val source: String = key,
    val sensitivityOverride: Sensitivity? = null,
    val sensitivity: Sensitivity = Sensitivity.PUBLIC,
)

data class ToolReturns(
    val facts: List<String>,
    val fields: List<ToolField>,
    val rows: List<ToolField>,
    val meta: List<ToolField>,
    val comparison: List<ToolField>,
    val empty: String,
)

data class ToolDescriptor(
    internal val spec: ActionSpec,
    val purpose: String,
    val args: List<ToolArgument>,
    val returns: ToolReturns,
    val toolset: Toolset,
    val provider: String = "app",
    val offline: Boolean = true,
    val cost: Int = 1,
    val minAppVersion: String,
    val tags: Set<String>,
    /** Rows a result may carry; LLD 22 §8.1 says 10, the budget skills raise it so every category has a row. */
    val maxRows: Int = 10,
) {
    val id get() = spec.name.value
    val kind get() = spec.kind
    val lockSafe get() = spec.lockSafe
    val featureKey get() = spec.featureKey

    val outputSensitivity: Map<String, Sensitivity>
        get() = (returns.fields + returns.rows + returns.meta + returns.comparison).associate { it.key to it.sensitivity }

    val argsSchema: JsonObject get() = buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        put("properties", JsonObject(args.associate { it.name to it.schema() }))
        put("required", JsonArray(args.filter { it.required }.map { JsonPrimitive(it.name) }))
    }
}

/**
 * What behaviour findings let the model say (LLD 23 §5.10): each finding's claims by its ref prefix ("r1.F3"), the user's own words
 * that were sent (quoted notes and category names), and the claim-guard words config added. Kept on the phone.
 */
data class ClaimGrant(val findings: Map<String, Set<Claim>>, val userWords: List<String>, val extraWords: Map<String, Map<String, Set<String>>> = emptyMap())

/** Safe structured values and facts are separate from the values held on the phone. */
class ToolResult(
    val id: String,
    val facts: List<String>,
    val data: JsonObject,
    val refs: Map<String, Held>,
    val coreRefs: Set<String> = refs.keys,
    val claims: ClaimGrant? = null,
    /** The engine's complete local answer, for the phone only: it is never part of [modelPayload]. */
    val behaviour: BehaviourAnswer? = null,
    /** The affordability engine's answer with its report, for the phone only (LLD 24 N30): never part of [modelPayload]. */
    val afford: AffordLocal? = null,
) {
    fun modelPayload(): JsonObject = buildJsonObject {
        put("id", id)
        put("facts", JsonArray(facts.map(::JsonPrimitive)))
        put("data", data)
    }
}

data class ToolInput(
    val prepared: PreparedInput,
    val tokens: TokenTable,
    val refs: Map<String, Held> = emptyMap(),
    val identity: Identity = Identity(),
    /** The frame the phone built, used in place of `diagnose_spending`'s arguments when set. */
    val behaviour: BehaviourRequest? = null,
    /** The affordability case so far (what the user answered), used in place of the arguments' request when set. Phone-side only. */
    val afford: app.pennypulse.domain.affordability.AffordCase? = null,
) {
    internal val accounts: List<AccountName> = prepared.accounts.map { AccountName(it.id, it.name) }

    init {
        accounts.forEach { AccountMasker.tokenFor(it, tokens) }
    }
}

interface ToolProvider {
    fun descriptors(): List<ToolDescriptor>

    suspend fun run(tool: String, resultId: String, args: JsonObject, input: ToolInput, locked: Boolean): PennyResult<ToolResult>
}

class ToolCatalog(vararg providers: ToolProvider) {
    private val entries = providers.flatMap { provider -> provider.descriptors().map { it to provider } }
    private val byId = entries.associateBy { (descriptor, _) -> descriptor.id }

    init {
        require(byId.size == entries.size) { "Duplicate tool id" }
    }

    val descriptors: List<ToolDescriptor> = entries.map { it.first }.sortedBy { it.id }

    fun find(id: String): ToolDescriptor? = byId[id]?.first

    suspend fun run(tool: String, resultId: String, args: JsonObject, input: ToolInput, locked: Boolean): PennyResult<ToolResult> =
        byId[tool]?.second?.run(tool, resultId, args, input, locked)
            ?: PennyResult.Err(PennyError.NotFound)
}

object ToolCard {
    fun render(tool: ToolDescriptor): String = buildString {
        appendLine("${tool.id} — ${tool.purpose}")
        appendLine("  args: ${tool.argsSchema}")
        appendLine("  facts: ${tool.returns.facts.joinToString(" | ")}")
        val sections = listOf(
            "fields" to tool.returns.fields,
            "rows (≤${tool.maxRows})" to tool.returns.rows,
            "compare" to tool.returns.comparison,
            "meta" to tool.returns.meta,
        )
        for ((label, fields) in sections) {
            if (fields.isNotEmpty()) appendLine("  $label: ${fields.joinToString("; ", transform = ::field)}")
        }
        val emptyRows = if (tool.returns.rows.isEmpty()) "" else " · rows=[]"
        val emptyRange = if (tool.id == "query_ledger") " · meta: dates used and exclusions when available" else ""
        appendLine("  empty: ${tool.returns.empty}$emptyRows$emptyRange")
        append("  money: resolve refs on this phone")
    }

    private fun field(field: ToolField): String =
        "${field.key} (${field.type.name.lowercase()}${field.type.unit?.let { ", $it" }.orEmpty()}) ${field.meaning}"
}

@ConsistentCopyVisibility
data class ToolSelection internal constructor(val offered: List<ToolDescriptor>, val expanded: Boolean = false)

class ToolsetSelector(private val catalog: ToolCatalog, private val policy: PolicyEngine) {
    fun select(locked: Boolean, extraTools: Set<String>? = null, intentTags: Set<String> = emptySet()): ToolSelection {
        val allowed = allowed(locked)
        val tags = intentTags.map(String::lowercase).toSet()
        val matching = allowed.filter { tool ->
            if (extraTools != null) tool.id in extraTools else tool.tags.any { it in tags }
        }
        return ToolSelection(
            if (extraTools == null && matching.isEmpty()) allowed.filter { it.toolset == Toolset.RECORDS } else matching,
        )
    }

    fun expand(selection: ToolSelection, toolset: Toolset, locked: Boolean): ToolSelection {
        val allowed = allowed(locked)
        val retained = selection.offered.filter { it in allowed }
        if (selection.expanded) return selection.copy(offered = retained)
        val added = allowed.filter { it.toolset == toolset && it !in retained }
        return ToolSelection(retained + added, expanded = added.isNotEmpty())
    }

    fun capabilityMap(): List<String> = catalog.descriptors.filter(::offerable).groupBy { it.toolset }.keys.sorted().map { toolset ->
        "${toolset.name.lowercase().replaceFirstChar(Char::uppercase)} — ${toolset.capability} (expand)"
    }

    private fun allowed(locked: Boolean) = catalog.descriptors.filter {
        offerable(it) && policy.decide(it.spec, ActionContext(Channel.AGENT, locked)) == PolicyDecision.Run
    }

    internal companion object {
        fun offerable(tool: ToolDescriptor) = tool.kind == ActionKind.READ && tool.id != "export_data"
    }
}
