package app.pennypulse.core.ai.afford

import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.domain.affordability.AskKind
import app.pennypulse.domain.affordability.AskPlan
import app.pennypulse.domain.affordability.ComposedAsk
import app.pennypulse.domain.affordability.ComposedField
import app.pennypulse.domain.affordability.ComposedOption
import app.pennypulse.domain.affordability.InputKind
import app.pennypulse.domain.ai.Language
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** What the composer knows about the call: the question's own id (so the call is never counted again), the trace and the language. */
class AskComposeContext(val requestId: String, val language: Language, val trace: RunTrace? = null, val leakCheck: (String) -> List<String> = { emptyList() })

/** One composed ask, or the reason none came back (offline, locked, no allowance, privacy, malformed). The caller then uses the template. */
sealed interface AskComposed {
    data class Asks(val asks: List<ComposedAsk?>) : AskComposed

    data class Unavailable(val reason: String) : AskComposed
}

/**
 * The ask composer (LLD 24 §7.4, purpose `afford_ask`, cloud.small): words the engine's asks in the user's language. Several asks raised
 * at once go in one call. It never sees money, balances, names or the person's words, only fact names, neutral hints and candidate ids.
 */
fun interface AskComposer {
    suspend fun compose(
        plans: List<AskPlan>,
        context: AskComposeContext,
        topic: String,
    ): AskComposed

    companion object {
        val NONE = AskComposer { _, _, _ -> AskComposed.Unavailable("no_cloud") }
    }
}

/** The wire format of purpose `afford_ask`, in one place so the client and the tests agree. */
object AskWire {
    /** The masked input of the model call (§7.4 "Input to the model"). */
    fun request(
        plans: List<AskPlan>,
        language: Language,
        topic: String,
    ): JsonObject =
        buildJsonObject {
            putJsonArray("asks") {
                plans.forEach { p ->
                    add(
                        buildJsonObject {
                            put("id", p.id.name)
                            put("fact", p.spec.facts.firstOrNull()?.name?.lowercase().orEmpty())
                            put("purpose", p.spec.reason.name.lowercase())
                            put("answer_type", answerType(p))
                            put("required", p.required)
                            put("context", topic)
                            put("multi_allowed", p.multiAllowed)
                            putJsonArray("kind_allowed") { p.kindsAllowed.forEach { add(JsonPrimitive(it.name.lowercase())) } }
                            putJsonArray("candidates") { p.candidates.forEach { add(candidate(it.id, it.hint, it.numbers)) } }
                            putJsonArray("may_add") { p.extras.forEach { add(JsonPrimitive(it)) } }
                            put("other_input", p.other?.name?.lowercase()?.let { JsonPrimitive(it) } ?: JsonPrimitive(null as String?))
                            putJsonArray("fields") {
                                p.fields.forEach { f ->
                                    add(
                                        buildJsonObject {
                                            put("key", f.key)
                                            put("fact", f.fact.name.lowercase())
                                            put("input", f.input.name.lowercase())
                                            putJsonArray("options") { f.options.forEach { add(candidate(it.id, it.hint, it.numbers)) } }
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            }
            put("language", language.stored)
        }

    private fun candidate(
        id: String,
        hint: String,
        numbers: Set<String>,
    ) = buildJsonObject {
        put("id", id)
        put("label_hint", hint)
        putJsonArray("numbers") { numbers.sorted().forEach { add(JsonPrimitive(it)) } }
    }

    private fun answerType(p: AskPlan) =
        when {
            p.fields.isNotEmpty() -> "form"
            p.rows.isNotEmpty() -> "facts"
            p.candidates.isNotEmpty() -> if (p.multiAllowed) "multi_choice" else "choice"
            else -> p.other?.name?.lowercase() ?: "text"
        }

    /** The asks the model wrote, in the order sent; an entry that is malformed is null (the caller uses its template). */
    fun parse(
        text: String,
        plans: List<AskPlan>,
    ): List<ComposedAsk?> {
        val root = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(text.trim().removeSurrounding("```json", "```").trim()) }.getOrNull()
        val asks = (root as? JsonObject)?.get("asks") as? JsonArray ?: return plans.map { null }
        return plans.mapIndexed { i, plan ->
            val item =
                asks.firstOrNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull == plan.id.name } as? JsonObject
                    ?: asks.getOrNull(i) as? JsonObject
            item?.let { runCatching { one(it, plan) }.getOrNull() }
        }
    }

    private fun one(
        o: JsonObject,
        plan: AskPlan,
    ): ComposedAsk {
        val other = o["other"] as? JsonObject
        return ComposedAsk(
            kind = AskKind.valueOf(o.getValue("kind").jsonPrimitive.content.uppercase()),
            question = o.getValue("question").jsonPrimitive.content,
            reason = o["reason"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            options = options(o["options"]),
            minSelect = o["min_select"]?.jsonPrimitive?.intOrNull ?: 1,
            maxSelect = o["max_select"]?.jsonPrimitive?.intOrNull ?: 1,
            otherAllowed = other?.get("allowed")?.jsonPrimitive?.booleanOrNull ?: false,
            otherInput = other?.get("input")?.jsonPrimitive?.contentOrNull?.let { name -> InputKind.entries.firstOrNull { it.name.equals(name, true) } }
                ?: plan.other.takeIf { other?.get("allowed")?.jsonPrimitive?.booleanOrNull == true },
            skippable = o["skippable"]?.jsonPrimitive?.booleanOrNull ?: !plan.required,
            fields = (o["fields"] as? JsonArray).orEmpty().map { f ->
                val fo = f.jsonObject
                ComposedField(fo.getValue("key").jsonPrimitive.content, fo.getValue("label").jsonPrimitive.content, options(fo["options"]))
            },
        )
    }

    private fun options(e: JsonElement?): List<ComposedOption> =
        (e as? JsonArray).orEmpty().map {
            ComposedOption(it.jsonObject.getValue("id").jsonPrimitive.content, it.jsonObject.getValue("label").jsonPrimitive.content)
        }
}
