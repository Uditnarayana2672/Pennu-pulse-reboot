package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.ai.privacy.AccountMasker
import app.pennypulse.core.ai.privacy.AccountName
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.privacy.IdentityScrubber
import app.pennypulse.core.ai.privacy.UUID_PATTERN
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal data class ToolDefinition(
    val toolset: Toolset,
    val purpose: String,
    val args: List<ToolArgument>,
    val fields: List<ToolField>,
    val rows: List<ToolField>,
    val meta: List<ToolField>,
    val comparison: List<ToolField>,
    val fact: String,
    val empty: String,
    val maxRows: Int = 10,
    val project: Projection.(Any?) -> Unit,
) {
    fun descriptor(spec: ActionSpec): ToolDescriptor {
        val rowMeta = if (rows.isEmpty()) {
            emptyList()
        } else {
            listOf(
                count("row_count", "Rows before truncation"),
                flag("rows_truncated", "More rows matched than returned"),
            )
        }
        return ToolDescriptor(
            spec,
            purpose,
            args,
            ToolReturns(listOf(fact), checked(spec, fields), checked(spec, rows), checked(spec, meta) + rowMeta, checked(spec, comparison), empty),
            toolset,
            minAppVersion = "0.3.0",
            tags = setOf(toolset.name.lowercase(), spec.name.value) + toolset.tags(),
            maxRows = maxRows,
        )
    }

    private fun checked(spec: ActionSpec, fields: List<ToolField>): List<ToolField> = fields.map { field ->
        val source = spec.outputFields.single { it.key == field.source }
        field.copy(sensitivity = field.sensitivityOverride ?: source.sensitivity)
    }
}

private fun Toolset.tags(): Set<String> = when (this) {
    Toolset.RECORDS -> setOf("ledger", "entries", "transactions", "search", "notes", "dates")
    Toolset.CATEGORIES -> setOf("category")
    Toolset.ACCOUNTS -> setOf("account", "balance")
    Toolset.BUDGETS -> setOf("budget", "pace", "affordability")
    Toolset.ANALYSIS -> setOf("spending", "compare", "trend", "income", "savings")
    Toolset.SETTINGS -> setOf("export")
    Toolset.LEARNING -> setOf("learned", "review", "streak")
}

internal inline fun <reified T> definition(
    set: Toolset,
    purpose: String,
    args: List<ToolArgument> = emptyList(),
    fields: List<ToolField> = emptyList(),
    rows: List<ToolField> = emptyList(),
    meta: List<ToolField> = emptyList(),
    comparison: List<ToolField> = emptyList(),
    fact: String = "Found {count} rows",
    empty: String = "No data",
    maxRows: Int = 10,
    crossinline project: Projection.(T) -> Unit,
) = ToolDefinition(set, purpose, args, fields, rows, meta, comparison, fact, empty, maxRows, { value -> project(value as T) })

internal data class AccountValue(val name: String, val id: String? = null)

internal class Projection(private val descriptor: ToolDescriptor, private val id: String, private val input: ToolInput) {
    private val tokens = input.tokens
    private val fields = linkedMapOf<String, JsonElement>()
    private val rows = mutableListOf<JsonObject>()
    private val meta = linkedMapOf<String, JsonElement>()
    private val comparison = linkedMapOf<String, JsonElement>()
    private val refs = linkedMapOf<String, Held>()
    private val coreRefs = mutableSetOf<String>()
    private val extraFacts = mutableListOf<String>()
    private var rowCount = 0
    var empty = false
    var matchedRows: Int? = null
    var claims: ClaimGrant? = null
    var behaviour: BehaviourAnswer? = null
    var afford: AffordLocal? = null
    val request: BehaviourRequest? get() = input.behaviour

    /** The question's language and day, for fact sentences written on the phone (LLD 23 SB3). */
    val language get() = input.prepared.language
    val today get() = input.prepared.today
    val resultId get() = id

    fun field(vararg pairs: Pair<String, Any?>) = project(fields, descriptor.returns.fields, "", pairs)

    fun meta(vararg pairs: Pair<String, Any?>) = project(meta, descriptor.returns.meta, "meta.", pairs)

    fun compare(vararg pairs: Pair<String, Any?>) = project(comparison, descriptor.returns.comparison, "compare.", pairs)

    fun row(vararg pairs: Pair<String, Any?>) {
        rowCount++
        if (rows.size >= descriptor.maxRows) return
        val row = linkedMapOf<String, JsonElement>()
        project(row, descriptor.returns.rows, "row$rowCount.", pairs)
        rows += JsonObject(row)
    }

    fun fact(text: String) {
        extraFacts += text
    }

    fun finish(): ToolResult {
        val fact = if (empty || descriptor.returns.rows.isNotEmpty() && rowCount == 0 && fields.isEmpty()) {
            descriptor.returns.empty
        } else {
            val template = descriptor.returns.facts.single()
            PLACEHOLDER.replace(template) { match ->
                val key = match.groupValues[1]
                (fields[key] as? JsonPrimitive)?.content ?: if (key == "count") rowCount.toString() else "unavailable"
            }
        }
        val data = buildJsonObject {
            fields.forEach { (key, value) -> put(key, value) }
            if (descriptor.returns.rows.isNotEmpty()) put("rows", JsonArray(rows))
            if (comparison.isNotEmpty()) put("compare", JsonObject(comparison))
            if (descriptor.returns.rows.isNotEmpty()) {
                val count = matchedRows ?: rowCount
                meta["row_count"] = JsonPrimitive(count)
                meta["rows_truncated"] = JsonPrimitive(count > rows.size)
            }
            if (meta.isNotEmpty()) put("meta", JsonObject(meta))
        }
        return ToolResult(id, listOf(fact) + extraFacts, data, refs.toMap(), coreRefs.toSet(), claims, behaviour, afford)
    }

    private fun project(
        target: MutableMap<String, JsonElement>,
        schema: List<ToolField>,
        prefix: String,
        pairs: Array<out Pair<String, Any?>>,
    ) {
        for ((key, value) in pairs) {
            if (value == null) continue
            val field = schema.single { it.key == key }
            val projected = projectValue("$id.$prefix$key", field, value)
            if (projected != null) target[key] = projected
        }
    }

    private fun projectValue(key: String, field: ToolField, value: Any): JsonElement? = when {
        field.sensitivity == Sensitivity.IDENTITY -> null
        value is Money -> ref(key, Held.Amount(value), field.sensitivity == Sensitivity.CORE)
        value is AccountValue -> JsonPrimitive(AccountMasker.tokenFor(AccountName(value.id.orEmpty(), value.name), tokens))
        // MEASURE numeric values are also used for CORE ledger amounts. Only derived counts and shares are literal.
        field.sensitivity == Sensitivity.CORE && !(field.type == ToolType.MEASURE && value is JsonPrimitive && !value.isString) ->
            ref(key, Held.Text(value.toString()), core = true)
        value is JsonPrimitive -> value
        value is Number -> JsonPrimitive(value)
        value is Boolean -> JsonPrimitive(value)
        value is LocalDate -> JsonPrimitive(value.toString())
        value is String -> JsonPrimitive(if (field.type == ToolType.TEXT && !(field.key == "key" && UUID_PATTERN.matches(value))) quoted(value) else value)
        else -> error("Unsupported tool field ${field.key}")
    }

    /** An amount inside a fact sentence (HL5): the model sees only the reference, the phone fills it. */
    fun moneyRef(key: String, money: Money): String = ref("$id.$key", Held.Amount(money), core = true).content

    /** The user's words inside a fact, masked like a text field (names, accounts). */
    fun quoted(value: String): String {
        val scrubbed = IdentityScrubber.scrub(value, input.identity, nameToken = "{USER_NAME}")
        return AccountMasker.mask(if (scrubbed.kept.isEmpty()) value else scrubbed.text, input.accounts, tokens, keepWords = true)
    }

    private fun ref(key: String, held: Held, core: Boolean): JsonPrimitive {
        if (core) coreRefs += key
        refs[key] = held
        return JsonPrimitive("{$key}")
    }

    companion object {
        private val PLACEHOLDER = Regex("""\{([a-z_]+)\}""")
    }
}
