package app.pennypulse.core.ai.context

import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.core.ai.tools.ToolCard
import app.pennypulse.core.ai.tools.ToolDescriptor
import app.pennypulse.core.ai.tools.ToolResult
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatSummary
import app.pennypulse.domain.memory.AdviceEntry
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class AgentLane { L0, L1, L2, L3 }

data class AgentUserCard(
    val tone: String,
    val intention: String? = null,
    val periodStartDay: Int? = null,
    val plan: String,
    val streak: Int? = null,
    val monthsUsing: Int,
)

data class TurnBudget(val turn: Int, val limit: Int, val toolsLeft: Int, val asksLeft: Int, val final: Boolean)

data class ContextInput(
    val lane: AgentLane,
    val question: PreparedInput,
    val user: AgentUserCard,
    val capabilityMap: List<String>,
    /** Cards are already ordered by relevance. Playbook cards are retained when trimming. */
    val offered: List<ToolDescriptor>,
    val playbookTools: Set<String> = emptySet(),
    val playbook: JsonObject? = null,
    val snapshot: SnapshotFacts? = null,
    val conversation: List<ChatMessage> = emptyList(),
    val currentMessageId: String? = null,
    /** What Penny remembers that bears on this question, and the last advice taken (LLD 22 §11.2). */
    val memory: List<MemoryLine> = emptyList(),
    val advice: List<AdviceEntry> = emptyList(),
    /** The chat's stored summary, once it is long or was reopened; it stands for the messages before the history that is sent. */
    val summary: ChatSummary? = null,
    val ledger: JsonObject,
    val latest: ToolResult? = null,
    val budget: TurnBudget,
    val includeToolIds: Boolean = false,
)

class AgentContext internal constructor(
    val lane: AgentLane,
    val layers: Map<ContextLayer, JsonElement>,
    val estimate: Int,
    private val privacy: AgentPrivacy,
) {
    /** C1 is selected on the relay by purpose/version. The phone sends C2 through C11 in order. */
    internal fun encode(): PennyResult<JsonObject> = privacy.check(wireContext(lane, layers))
}

class ContextBuilder(private val budgets: (String) -> ContextBudget, private val nearPercent: () -> Int = { DEFAULT_NEAR_PERCENT }) {
    fun build(input: ContextInput, privacy: AgentPrivacy): PennyResult<AgentContext> {
        if (input.question.locked) return PennyResult.Err(PennyError.Locked)
        val budget = budgets(input.user.plan)
        privacy.findPeople(input.question.text, input.question.categories.map { it.name })
        val question = question(input, privacy)
        input.latest?.let(privacy::include)
        val parts = Layers(input, privacy, nearPercent())
        val layers = linkedMapOf(
            ContextLayer.C1 to JsonPrimitive(TurnCodec.PROMPT_VERSION),
            ContextLayer.C2 to parts.tools,
            ContextLayer.C3 to user(input, privacy),
            ContextLayer.C4 to parts.learned,
            ContextLayer.C5 to parts.snapshot,
            ContextLayer.C6 to parts.conversation,
            ContextLayer.C7 to privacy.maskData(input.ledger),
            ContextLayer.C8 to question,
            ContextLayer.C9 to parts.scratchpad,
            ContextLayer.C11 to footer(input.budget),
        )
        limitLayers(layers, parts, budget)
        for (layer in TRIM_ORDER) {
            if (estimate(input.lane, layers, budget) <= budget.input) break
            compactLayer(layers, parts, layer) { estimate(input.lane, layers, budget) <= budget.input }
        }
        val used = estimate(input.lane, layers, budget)
        if (used > budget.input || TRIM_ORDER.any { size(layers.getValue(it)) > budget.forLayer(it) }) {
            return PennyResult.Err(PennyError.NotAllowed("agent_context_budget"))
        }
        return PennyResult.Ok(AgentContext(input.lane, layers.toMap(), used, privacy))
    }

    private fun limitLayers(layers: MutableMap<ContextLayer, JsonElement>, parts: Layers, budget: ContextBudget) {
        for (layer in TRIM_ORDER) {
            val fits = { size(layers.getValue(layer)) <= budget.forLayer(layer) }
            if (!fits()) compactLayer(layers, parts, layer, fits)
        }
    }

    private fun compactLayer(
        layers: MutableMap<ContextLayer, JsonElement>,
        parts: Layers,
        layer: ContextLayer,
        fits: () -> Boolean,
    ) {
        for (candidate in parts.smaller(layer, layers.getValue(layer))) {
            layers[layer] = candidate
            if (fits()) return
        }
    }

    private fun estimate(lane: AgentLane, layers: Map<ContextLayer, JsonElement>, budget: ContextBudget): Int =
        size(wireContext(lane, layers)) + budget.forLayer(ContextLayer.C1)

    private fun user(input: ContextInput, privacy: AgentPrivacy) = buildJsonObject {
        put("name", "{USER_NAME}")
        put("language", input.question.language.stored)
        put("tone", privacy.mask(input.user.tone))
        input.user.intention?.let { put("intention", privacy.mask(it)) }
        input.user.periodStartDay?.let { put("period_start_day", it) }
        put("plan", privacy.mask(input.user.plan))
        (input.user.streak ?: input.snapshot?.streak?.current)?.let { put("streak", it) }
        put("months_using", input.user.monthsUsing)
    }

    private fun question(input: ContextInput, privacy: AgentPrivacy) = buildJsonObject {
        val q = input.question
        put("text", privacy.maskQuestion(q))
        if (input.includeToolIds) {
            put("categories", JsonObject(q.categories.filterNot { it.archived }.associate { privacy.wireId(it.id) to JsonPrimitive(privacy.mask(it.name)) }))
            put("accounts", JsonArray(q.accounts.map { JsonPrimitive(privacy.mask(it.name)) }))
        }
        put("language", q.language.stored)
        put("today", q.today.toString())
        input.snapshot?.let {
            put("period_from", it.period.startsOn.toString())
            put("period_to", it.period.endsOn.toString())
        }
        if (q.dates.isNotEmpty()) put("dates", buildJsonObject { q.dates.forEach { put(it.id, it.value.toString()) } })
        if (q.dateRanges.isNotEmpty()) {
            put(
                "ranges",
                buildJsonObject {
                    q.dateRanges.forEach {
                        put(
                            it.id,
                            buildJsonObject {
                                it.from?.let { from -> put("from", from.toString()) }
                                it.to?.let { to -> put("to", to.toString()) }
                                it.period?.let { period -> put("period", period.name.lowercase()) }
                                if (it.weekdays.isNotEmpty()) put("weekdays", JsonArray(it.weekdays.map { day -> JsonPrimitive(day.name.take(3).lowercase()) }))
                            },
                        )
                    }
                },
            )
        }
        if (q.amounts.isNotEmpty()) {
            put(
                "amount_candidates",
                buildJsonObject {
                    q.amounts.forEach { put(it.id, JsonArray(listOf(JsonPrimitive(it.words.first), JsonPrimitive(it.words.last)))) }
                },
            )
        }
    }

    private fun footer(budget: TurnBudget) = buildJsonObject {
        put("turn", budget.turn)
        put("limit", budget.limit)
        put("tools_left", budget.toolsLeft)
        put("asks_left", budget.asksLeft)
        put("final", budget.final)
        if (budget.final) put("must", "answer")
    }
}

private class Layers(private val input: ContextInput, private val privacy: AgentPrivacy, private val near: Int) {
    val tools = cards(input.offered)

    // Memory first, so a trimmed layer keeps what the user said over words learned from edits.
    val learned = JsonArray(
        input.memory.map { line -> buildJsonObject { put("memory", privacy.remember(line.textMasked, line.values)) } } +
            input.advice.map { entry ->
                buildJsonObject {
                    put("advice", privacy.remember(entry.textMasked, entry.values))
                    entry.outcome?.let { put("outcome", privacy.mask(it)) }
                }
            } +
            input.question.learned.mapNotNull { hint ->
                val category = input.question.categories.firstOrNull { it.id == hint.targetId }
                val account = input.question.accounts.firstOrNull { it.id == hint.targetId }
                val target = (category?.name ?: account?.name)?.let(privacy::mask) ?: return@mapNotNull null
                buildJsonObject {
                    put("word", privacy.mask(hint.word))
                    put("target", target)
                }
            }.take(10),
    )
    val snapshot = projectSnapshot(detail = true)

    // The summary and the messages are all masked before any repeated figure is hidden, so the order they are read in doesn't matter.
    private val summaryText = input.summary?.let { privacy.remember(it.textMasked, it.values) }
    private val spoken = input.conversation.takeWhile { it.id != input.currentMessageId }.filter(ConversationWindow::isHistory).map {
        it.role.name.lowercase() to if (it.role == ChatRole.ASSISTANT) privacy.maskAnswer(it.text) else privacy.mask(it.text)
    }
    private val summaryTurn = summaryText?.let { historyTurn("summary", it) }
    val conversation = JsonArray(listOfNotNull(summaryTurn) + spoken.map { (role, text) -> historyTurn(role, text) })

    private fun historyTurn(role: String, masked: String) = buildJsonObject {
        put("role", role)
        put("text", privacy.hideRepeats(masked))
    }
    val scratchpad = input.latest?.let { privacy.maskData(it.modelPayload()) } ?: JsonNull

    fun smaller(layer: ContextLayer, current: JsonElement): Sequence<JsonElement> = when (layer) {
        ContextLayer.C9 -> sequenceOf(factsOnly(current))
        ContextLayer.C2 -> {
            val playbook = input.offered.filter { it.id in input.playbookTools }
            val extras = input.offered.filterNot { it.id in input.playbookTools }
            val existingSize = ((current as JsonObject).getValue("cards") as JsonArray).size
            (minOf(3, extras.size, existingSize - playbook.size) downTo 0).asSequence().map { cards(playbook + extras.take(it)) }
        }
        ContextLayer.C4 -> {
            val hints = current as JsonArray
            (minOf(5, hints.size) downTo 0).asSequence().map { JsonArray(hints.take(it)) }
        }
        ContextLayer.C6 -> {
            // The oldest messages go first; the summary of what came before them goes last.
            val turns = current as JsonArray
            val head = listOfNotNull(summaryTurn?.takeIf { it in turns })
            val rest = turns.drop(head.size)
            (1..rest.size).asSequence().map { JsonArray(head + rest.drop(it)) } + sequenceOf(JsonArray(emptyList()))
        }
        ContextLayer.C5 -> sequenceOf(projectSnapshot(detail = false))
        else -> emptySequence()
    }

    private fun cards(offered: List<ToolDescriptor>) = buildJsonObject {
        put("capabilities", JsonArray(input.capabilityMap.map(::JsonPrimitive)))
        put("cards", JsonArray(offered.map { JsonPrimitive(ToolCard.render(it)) }))
    }

    private fun projectSnapshot(detail: Boolean): JsonElement {
        val money = input.snapshot?.project(privacy, detail, near)
        val playbook = input.playbook?.let(privacy::maskData)
        if (money == null && playbook == null) return JsonNull
        return buildJsonObject {
            money?.let { put("money", it) }
            playbook?.let { put("playbook", it) }
        }
    }

    private fun factsOnly(current: JsonElement): JsonElement = (current as? JsonObject)?.let { full ->
        JsonObject(full.filterKeys { it == "id" || it == "facts" })
    } ?: JsonNull
}

private fun size(value: JsonElement): Int = estimatedTokens(value.toString())

private fun wireContext(lane: AgentLane, layers: Map<ContextLayer, JsonElement>) = buildJsonObject {
    put("prompt_version", TurnCodec.PROMPT_VERSION)
    put("lane", lane.name)
    put("layers", JsonObject(layers.filterKeys { it != ContextLayer.C1 }.mapKeys { it.key.name }))
}

// LLD 22 §9.4. C10 is out of scope. C6 is the chat's summary and recent messages (§9.5, [ConversationWindow]); when even those are
// over budget, the oldest messages are dropped first.
private val TRIM_ORDER = listOf(ContextLayer.C9, ContextLayer.C2, ContextLayer.C4, ContextLayer.C6, ContextLayer.C5)
