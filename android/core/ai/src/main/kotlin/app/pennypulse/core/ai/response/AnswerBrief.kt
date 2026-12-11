package app.pennypulse.core.ai.response

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The answer brief (LLD 24 §21.4, docs/formats/answer-brief.md, format version [VERSION]): everything the composer is allowed to
 * know about one answer, built by code. Money is only ever a reference (`{r1.low}`); meanings are plain proportions, dates and counts,
 * because they reveal no amount. A brief never holds a balance, an income or a goal amount as a number.
 */
data class AnswerBrief(
    val intent: String,
    val shape: Shape,
    val headline: Headline,
    val facts: List<BriefFact> = emptyList(),
    val person: BriefPerson = BriefPerson(),
    val moods: List<Mood> = emptyList(),
    val mustInclude: List<String> = emptyList(),
    val mayInclude: List<String> = emptyList(),
    val visual: BriefVisual? = null,
    val followups: List<String> = emptyList(),
    val language: String = "en",
    /** True when the answer opens with a one-line heads-up first (near broke). */
    val headsUpPrefix: Boolean = false,
    /** Set when estimates or defaults were used, so the basis line is allowed (§21.8 rule 7). */
    val basis: String? = null,
) {
    /** The word range the composer must keep to: the shape's own, with the ±15% the lint allows added when it checks. */
    val length: IntRange get() = shape.min..shape.max

    fun toJson(): JsonObject = buildJsonObject {
        put("v", VERSION)
        put("intent", intent)
        put("shape", shape.name)
        putJsonObject("headline") {
            put("code", headline.code)
            put("polarity", headline.polarity.name)
            headline.text?.let { put("text", it) }
            putJsonArray("refs") { headline.refs.forEach { add(JsonPrimitive(it)) } }
        }
        put(
            "facts",
            buildJsonArray {
                facts.forEach { f ->
                    add(
                        buildJsonObject {
                            put("id", f.id)
                            put("text_key", f.textKey)
                            f.text?.let { put("text", it) }
                            f.role?.let { put("role", it) }
                            f.ref?.let { put("ref", it) }
                            f.date?.let { put("date", it) }
                            putJsonObject("meaning") { f.meaning.forEach { (k, v) -> put(k, v) } }
                        },
                    )
                }
            },
        )
        putJsonObject("person") {
            put(
                "goals",
                buildJsonArray {
                    person.goals.forEach { g ->
                        add(
                            buildJsonObject {
                                put("name_ref", g.nameRef)
                                g.targetRef?.let { put("target_ref", it) }
                                g.due?.let { put("due", it) }
                            },
                        )
                    }
                },
            )
            putJsonArray("preferences") { person.preferences.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("context") { person.context.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("thread_links") { person.threadLinks.forEach { add(JsonPrimitive(it)) } }
        }
        putJsonArray("mood") { moods.forEach { add(JsonPrimitive(it.key)) } }
        putJsonArray("must_include") { mustInclude.forEach { add(JsonPrimitive(it)) } }
        putJsonArray("may_include") { mayInclude.forEach { add(JsonPrimitive(it)) } }
        visual?.let {
            putJsonObject("visual") {
                put("kind", it.kind)
                it.variant?.let { v -> put("variant", v) }
                it.from?.let { f -> put("from", f) }
            }
        }
        putJsonArray("followups") { followups.forEach { add(JsonPrimitive(it)) } }
        putJsonObject("length") {
            put("min_words", shape.min)
            put("max_words", shape.max)
        }
        put("language", language)
        if (headsUpPrefix) put("heads_up_prefix", true)
        basis?.let { put("basis", it) }
    }

    companion object {
        const val VERSION = 1
        val KEYS = listOf(
            "v", "intent", "shape", "headline", "facts", "person", "mood", "must_include", "may_include", "visual", "followups", "length",
            "language", "heads_up_prefix", "basis",
        )

        fun fromJson(json: JsonObject): AnswerBrief? {
            if ((json["v"] as? JsonPrimitive)?.content?.toIntOrNull() != VERSION) return null
            fun str(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.content
            fun strings(o: JsonObject, k: String) = (o[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
            val head = json["headline"] as? JsonObject ?: return null
            val person = json["person"] as? JsonObject
            val shape = Shape.of(str(json, "shape")) ?: return null
            return AnswerBrief(
                intent = str(json, "intent") ?: return null,
                shape = shape,
                headline = Headline(
                    str(head, "code") ?: return null,
                    strings(head, "refs"),
                    Polarity.entries.firstOrNull { it.name == str(head, "polarity") } ?: Polarity.NEUTRAL,
                    str(head, "text"),
                ),
                facts = (json["facts"] as? JsonArray).orEmpty().mapNotNull { e ->
                    val f = e as? JsonObject ?: return@mapNotNull null
                    BriefFact(
                        id = str(f, "id") ?: return@mapNotNull null,
                        textKey = str(f, "text_key") ?: return@mapNotNull null,
                        ref = str(f, "ref"),
                        date = str(f, "date"),
                        meaning = (f["meaning"] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() },
                        text = str(f, "text"),
                        role = str(f, "role"),
                    )
                },
                person = BriefPerson(
                    goals = (person?.get("goals") as? JsonArray).orEmpty().mapNotNull { e ->
                        val g = e as? JsonObject ?: return@mapNotNull null
                        BriefGoal(str(g, "name_ref") ?: return@mapNotNull null, str(g, "target_ref"), str(g, "due"))
                    },
                    preferences = person?.let { strings(it, "preferences") }.orEmpty(),
                    context = person?.let { strings(it, "context") }.orEmpty(),
                    threadLinks = person?.let { strings(it, "thread_links") }.orEmpty(),
                ),
                moods = strings(json, "mood").mapNotNull { k -> Mood.entries.firstOrNull { it.key == k } },
                mustInclude = strings(json, "must_include"),
                mayInclude = strings(json, "may_include"),
                visual = (json["visual"] as? JsonObject)?.let { BriefVisual(str(it, "kind") ?: return null, str(it, "variant"), str(it, "from")) },
                followups = strings(json, "followups"),
                language = str(json, "language") ?: "en",
                headsUpPrefix = str(json, "heads_up_prefix") == "true",
                basis = str(json, "basis"),
            )
        }
    }
}

/** How the verdict reads: lets the verdict guard catch a lead that says the opposite of the engine (§21.11). */
enum class Polarity { POSITIVE, NEGATIVE, NEUTRAL }

/** [text] is the code-written lead sentence (refs in it stay refs); the template renderer shows it and the model may reword it. */
data class Headline(val code: String, val refs: List<String> = emptyList(), val polarity: Polarity = Polarity.NEUTRAL, val text: String? = null)

/**
 * One fact. [ref] is a reference token for a money value; [meaning] is plain (`vs_plan_pct` = "24", `trend` = "rising", `days_to_salary` = "4").
 * [text] is the code-written sentence for this fact (with refs), used by the template renderer and as the model's reference wording.
 */
data class BriefFact(
    val id: String,
    val textKey: String,
    val ref: String? = null,
    val date: String? = null,
    val meaning: Map<String, String> = emptyMap(),
    val text: String? = null,
    /** Where the fact sits in the shape: why, option, risk, change, goal, cause, lever, step, safe, diff, fix, number, unlock, support, heads_up. */
    val role: String? = null,
)

data class BriefGoal(val nameRef: String, val targetRef: String? = null, val due: String? = null)

data class BriefPerson(
    val goals: List<BriefGoal> = emptyList(),
    val preferences: List<String> = emptyList(),
    val context: List<String> = emptyList(),
    val threadLinks: List<String> = emptyList(),
)

data class BriefVisual(val kind: String, val variant: String? = null, val from: String? = null)
