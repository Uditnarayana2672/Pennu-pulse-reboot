package app.pennypulse.core.ai.context

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class TurnToolCall(val id: String, val args: JsonObject, val goal: String? = null)

data class AnswerPart(val goal: String, val text: String, val visual: JsonObject?, val followups: List<String>)

data class TurnAskOption(val label: String, val value: String, val hint: String?)

data class PlanStep(val tool: String, val args: JsonObject, val why: String)

data class PlanSkip(val id: String, val why: String)

data class PlanReplace(val id: String, val step: PlanStep)

data class TurnPlanUpdate(val add: List<PlanStep>, val skip: List<PlanSkip>, val replace: List<PlanReplace>, val reason: String?)

data class ModelTurn(val action: TurnAction, val note: String, val planUpdate: TurnPlanUpdate?, val goals: List<String> = emptyList())

sealed interface TurnAction {
    data class Tools(val calls: List<TurnToolCall>) : TurnAction

    data class Ask(
        val kind: String,
        val text: String,
        val options: List<TurnAskOption>,
        val whyUserOnly: String,
        val lookedAt: List<String>,
        /** An affordability ask's card, form or cut picker (LLD 24 §7.4). Phone-side only: never written to the loop's saved turns. */
        val sheet: app.pennypulse.core.ai.afford.AskSheet? = null,
    ) : TurnAction

    /** One proposed write, or several of the same action in [more] (a budget plan is one row per category; at most [MAX_ROWS] in all). */
    data class Propose(val action: String, val args: JsonObject, val why: String, val more: List<JsonObject> = emptyList()) : TurnAction {
        val rows: List<JsonObject> get() = listOf(args) + more
    }

    data class Expand(val toolset: String, val why: String) : TurnAction

    data class Answer(
        val text: String,
        val covers: List<String>,
        val visual: JsonObject?,
        val followups: List<String>,
        val sections: List<AnswerPart> = emptyList(),
    ) : TurnAction

    data class Stop(val reason: String, val goal: String?) : TurnAction
}

/** Wire shapes for one agent turn. Parts C and D enforce permissions, budgets and argument semantics. */
object TurnCodec {
    const val PURPOSE = "agent_turn"
    const val PROMPT_VERSION = "agent_turn.v1"

    fun encode(context: AgentContext): PennyResult<JsonObject> = context.encode()

    fun decode(json: String): PennyResult<ModelTurn> {
        if (json.length > MAX_REPLY_CHARS) return invalid()
        return try {
            val root = Reader(Json.parseToJsonElement(json).obj())
            val action = root.text("action")
            root.only("action", "note", "plan_update", "goals", action)
            val note = root.text("note", allowBlank = true)
            val plan = root.optionalObject("plan_update")?.plan()
            PennyResult.Ok(ModelTurn(action(root, action), note, plan, root.strings("goals")))
        } catch (_: BadTurn) {
            invalid()
        } catch (_: SerializationException) {
            invalid()
        }
    }

    private fun action(root: Reader, name: String): TurnAction {
        if (name == "tools") return TurnAction.Tools(root.array(name).takeIf { it.size in 1..3 }?.map(::tool) ?: throw BadTurn())
        val body = root.objectAt(name)
        return when (name) {
            "ask" -> ask(body)
            "propose" -> propose(body)
            "expand" -> {
                body.only("toolset", "why")
                TurnAction.Expand(body.text("toolset"), body.text("why"))
            }
            "answer" -> {
                body.only("text", "covers", "visual", "followups", "sections")
                val sections = body.optionalArray("sections").map { item ->
                    val s = Reader(item.obj())
                    s.only("goal", "text", "visual", "followups")
                    AnswerPart(s.text("goal"), s.text("text"), s.optionalObject("visual")?.value, s.strings("followups"))
                }
                TurnAction.Answer(
                    body.text("text"),
                    body.array("covers").map {
                        it.text()
                    },
                    body.optionalObject("visual")?.value,
                    body.strings("followups"),
                    sections,
                )
            }
            "stop" -> {
                body.only("reason", "goal")
                TurnAction.Stop(body.text("reason"), body.optionalText("goal"))
            }
            else -> throw BadTurn()
        }
    }

    private fun propose(body: Reader): TurnAction.Propose {
        body.only("action", "args", "rows", "why")
        val rows = when {
            "args" in body.value && "rows" !in body.value -> listOf(body.objectAt("args").value)
            "rows" in body.value && "args" !in body.value -> body.array("rows").map { it.obj() }
            else -> emptyList()
        }
        if (rows.isEmpty() || rows.size > MAX_ROWS) throw BadTurn()
        return TurnAction.Propose(body.text("action"), rows.first(), body.text("why"), rows.drop(1))
    }

    private fun ask(body: Reader): TurnAction.Ask {
        body.only("kind", "text", "options", "why_user_only", "looked_at")
        return TurnAction.Ask(
            body.text("kind"),
            body.text("text"),
            body.array("options").map { element ->
                val option = Reader(element.obj())
                option.only("label", "value", "hint")
                TurnAskOption(option.text("label"), option.text("value"), option.optionalText("hint"))
            },
            body.text("why_user_only"),
            body.array("looked_at").map { it.text() },
        )
    }

    private fun tool(element: JsonElement): TurnToolCall {
        val tool = Reader(element.obj())
        tool.only("id", "args", "goal")
        return TurnToolCall(tool.text("id"), tool.objectAt("args").value, tool.optionalText("goal"))
    }

    private fun Reader.plan(): TurnPlanUpdate {
        only("add", "skip", "replace", "reason")
        return TurnPlanUpdate(
            optionalArray("add").map { Reader(it.obj()).step() },
            optionalArray("skip").map {
                val skip = Reader(it.obj())
                skip.only("id", "why")
                PlanSkip(skip.text("id"), skip.text("why"))
            },
            optionalArray("replace").map {
                val replacement = Reader(it.obj())
                replacement.only("id", "tool", "args", "why")
                PlanReplace(replacement.text("id"), replacement.step(replacing = true))
            },
            optionalText("reason", allowBlank = true),
        )
    }

    private fun Reader.step(replacing: Boolean = false): PlanStep {
        if (!replacing) only("tool", "args", "why")
        return PlanStep(text("tool"), optionalObject("args")?.value ?: JsonObject(emptyMap()), text("why"))
    }

    private fun invalid() = PennyResult.Err(PennyError.Validation(mapOf("turn" to "invalid_agent_turn")))

    private const val MAX_REPLY_CHARS = 24_000
    const val MAX_ROWS = 20
}

private class BadTurn : IllegalArgumentException()

private class Reader(val value: JsonObject) {
    fun only(vararg keys: String) {
        if (!value.keys.all { it in keys }) throw BadTurn()
    }

    fun text(key: String, allowBlank: Boolean = false): String = value[key].text(allowBlank)

    fun optionalText(key: String, allowBlank: Boolean = false): String? = value[key]?.text(allowBlank)

    fun objectAt(key: String): Reader = Reader(value[key].obj())

    fun optionalObject(key: String): Reader? = value[key]?.let { Reader(it.obj()) }

    fun array(key: String): JsonArray = value[key] as? JsonArray ?: throw BadTurn()

    fun optionalArray(key: String): List<JsonElement> = if (key in value) array(key) else emptyList()

    fun strings(key: String): List<String> = optionalArray(key).map { it.text() }
}

private fun JsonElement?.obj(): JsonObject = this as? JsonObject ?: throw BadTurn()

private fun JsonElement?.text(allowBlank: Boolean = false): String =
    (this as? JsonPrimitive)?.takeIf { it.isString && (allowBlank || it.content.isNotBlank()) }?.content ?: throw BadTurn()
