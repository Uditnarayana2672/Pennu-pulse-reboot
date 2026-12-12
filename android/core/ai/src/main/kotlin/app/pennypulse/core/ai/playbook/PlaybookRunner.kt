package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.afford.AffordDialogue
import app.pennypulse.core.ai.afford.DialogueNext
import app.pennypulse.core.ai.afford.FactProposals
import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.core.ai.context.ContextInput
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnToolCall
import app.pennypulse.core.ai.harness.AffordRouting
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.ProposalDesk
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.loop.AgentLoop
import app.pennypulse.core.ai.loop.AgentRequest
import app.pennypulse.core.ai.loop.LedgerStep
import app.pennypulse.core.ai.loop.LocalAnswer
import app.pennypulse.core.ai.loop.LoopGoal
import app.pennypulse.core.ai.loop.LoopOutcome
import app.pennypulse.core.ai.loop.ProposalFields
import app.pennypulse.core.ai.loop.TurnValidator
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.response.Shape
import app.pennypulse.core.ai.tools.AffordLocal
import app.pennypulse.core.ai.tools.BehaviourAnswer
import app.pennypulse.core.ai.tools.BehaviourRequest
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolResult
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.AskPlan
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.getOrNull
import app.pennypulse.domain.review.Proposal
import app.pennypulse.formats.PlaybookFile
import app.pennypulse.formats.PlaybookSlot
import app.pennypulse.formats.Playbooks
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** One question handed to a playbook. [slots] are what the understanding step filled; the runner resolves the rest (LLD 22 §7.4). */
data class PlaybookRequest(
    val id: String,
    val context: ContextInput,
    val privacy: AgentPrivacy,
    val goals: List<LoopGoal>,
    val slots: Map<String, String> = emptyMap(),
    val owner: String? = null,
    val topicChanged: () -> Boolean = { false },
    /** The question frame for `diagnose_spending`, built on the phone. */
    val behaviour: BehaviourRequest? = null,
    /** What the next follow-up may refer to, once the engine has answered. */
    val answered: (SpendSession) -> Unit = {},
    /** The affordability case so far: what was answered, asked and chosen (LLD 24 N34). Null on the first run. */
    val afford: AffordCase? = null,
)

sealed interface PlaybookOutcome {
    /** The answer, or the template, was shown. */
    data object Done : PlaybookOutcome

    /** A required slot no resolver could fill: the caller asks the question the slot names (the playbook's `ask`). */
    data class NeedsSlot(val slot: PlaybookSlot) : PlaybookOutcome

    /** The model asked something only the user knows; the caller shows the ask card and calls [PlaybookRunner.run] again with the reply. */
    data class Ask(val ask: TurnAction.Ask) : PlaybookOutcome

    /** Rows are waiting in the review form. */
    data class Proposed(val batchIds: List<String>, val rows: Int) : PlaybookOutcome

    data object Locked : PlaybookOutcome

    /**
     * The affordability dialogue needs one more thing from the user (LLD 24 N22). The caller shows [ask], reads the reply against [plan],
     * and runs the playbook again with the case [AffordDialogue.resolve] returns.
     */
    data class AffordAsk(val plan: AskPlan, val ask: TurnAction.Ask, val case: AffordCase) : PlaybookOutcome
}

/**
 * Runs a v2 playbook (LLD 22 §6.2): slots by resolver before any ask, the opening steps on the phone (together, since they only read
 * and never depend on each other), then the agent loop with the playbook card. A proposal becomes review rows filled from the
 * references, so the model never writes an amount. When the cloud cannot answer, the loop shows the template and the facts; for a
 * budget plan that also puts "copy last month's budget" in the form, free (BG-10).
 */
class PlaybookRunner(
    private val tools: ToolCatalog,
    private val selector: ToolsetSelector,
    private val loop: AgentLoop,
    private val desk: ProposalDesk,
    private val ids: IdGenerator,
    private val resolver: SlotResolver,
    private val periods: PeriodNavigator,
    private val texts: Texts,
    private val lock: AppLockState,
    val dialogue: AffordDialogue? = null,
) {
    suspend fun run(file: PlaybookFile, request: PlaybookRequest, trace: RunTrace, askReply: String? = null, restored: Boolean = false): PlaybookOutcome {
        if (lock.isLocked() || request.context.question.locked) {
            trace.emit(HarnessEvent.Stopped(Stop.AppLocked))
            return PlaybookOutcome.Locked
        }
        val slots = HashMap<String, String>()
        fillSlots(file, request, slots)?.let { return it }
        val language = request.context.question.language
        val template = file.answer.template?.let { texts.line(it, language) } ?: BUILT_IN_TEMPLATES[file.id]
        val opening = if (askReply == null && !restored) openingSteps(file, slots, request) else Opening(emptyList(), null)
        val dialogueNext = opening.afford?.let { dialogueFor(file, it, request, language, trace) }
        if (dialogueNext is DialogueNext.Ask) {
            AgentMetrics.record("ask.${dialogueNext.plan.id.name.lowercase()}")
            return PlaybookOutcome.AffordAsk(dialogueNext.plan, dialogueNext.ask, request.afford ?: AffordCase(opening.afford.answer.request))
        }
        val case = (dialogueNext as? DialogueNext.Report)?.case
        val shown = opening.afford?.let { affordLocal(it, request, trace) }
        val local = opening.behaviour?.let { local(it, request) } ?: shown?.let { withBalanceChip(it, case, language) }
        // The model is asked to reword only what it can reword; otherwise the phone's answer is the answer.
        val phoneOnly = file.agent.mode == Playbooks.MODE_NONE || local != null && !request.privacy.canBeReworded(local.text)
        if (local != null) show(local, phoneOnly, request, trace)
        if (case != null) offerSaves(case, opening.afford, request, trace)
        if (local != null && phoneOnly) {
            AgentMetrics.record("answer.local_only")
            return PlaybookOutcome.Done
        }
        if (file.agent.mode == Playbooks.MODE_NONE) {
            val facts = opening.steps.filter { it.status == "done" }.joinToString("\n") { it.result }
            trace.emit(HarnessEvent.Replied(listOfNotNull(template, facts.takeIf { it.isNotBlank() }).joinToString("\n")))
            return PlaybookOutcome.Done
        }
        val toolIds = (file.open.map { it.action } + file.agent.extraTools).toSet()
        val context = request.context.copy(
            lane = AgentLane.L2,
            playbook = card(file, slots),
            offered = selector.select(false, extraTools = toolIds).offered,
            playbookTools = toolIds,
            latest = opening.last ?: request.context.latest,
        )
        val agent = AgentRequest(
            id = request.id,
            context = context,
            goals = request.goals,
            privacy = request.privacy,
            opening = opening.steps,
            mayRevisePlan = file.agent.mayRevisePlan,
            mayAsk = if (file.agent.mayAsk) TurnValidator.ASK_KINDS else emptySet(),
            mayPropose = proposals(file),
            template = template,
            owner = request.owner,
            maxCalls = file.agent.maxExtraSteps,
            topicChanged = request.topicChanged,
            local = local,
            playbookId = file.id,
            shape = file.answer.shape,
        )
        val target = slots["target_period"]?.takeIf { it == NEXT }?.let { periods.nextPeriodId(periods.prepareCurrent()) }
        return finish(loop.run(agent, trace, askReply), file, request, target, trace)
    }

    private suspend fun finish(
        outcome: LoopOutcome,
        file: PlaybookFile,
        request: PlaybookRequest,
        target: String?,
        trace: RunTrace,
    ): PlaybookOutcome = when (outcome) {
        is LoopOutcome.Ask -> PlaybookOutcome.Ask(outcome.ask)
        LoopOutcome.Locked -> {
            trace.emit(HarnessEvent.Stopped(Stop.AppLocked))
            PlaybookOutcome.Locked
        }
        is LoopOutcome.Proposal -> propose(outcome.proposal, request, target, trace, file.id)
        is LoopOutcome.Reply -> {
            if (outcome.degraded != null &&
                outcome.degraded != "topic_change" &&
                COPY_LAST in file.agent.mayPropose
            ) {
                copyInstead(request, target, trace, file.id)
            } else {
                PlaybookOutcome.Done
            }
        }
    }

    /** With no model turn it is the reply; else, local first (§8.2), it is on screen while the model turn runs. */
    private suspend fun show(local: LocalAnswer, final: Boolean, request: PlaybookRequest, trace: RunTrace) {
        val text = request.privacy.fill(local.text).text
        trace.emit(
            if (final) {
                HarnessEvent.Replied(text, local.chips, local.visuals)
            } else {
                HarnessEvent.Draft(text, local.visuals)
            },
        )
    }

    /** The engine's own answer: every sentence, the cards and the chips. Remembers what a follow-up may point at. */
    private fun local(answer: BehaviourAnswer, request: PlaybookRequest): LocalAnswer? {
        if (answer.lines.isEmpty()) return null
        AgentMetrics.record("findings.shown", answer.lines.size)
        request.answered(SpendReply.session(answer, request.context.question.language, request.context.question.today.year))
        val question = request.context.question
        return LocalAnswer(
            answer.lines.joinToString("\n"),
            SpendReply.visuals(answer, question.language, question.today.year),
            SpendReply.chips(answer, question.language, question.today.year),
        )
    }

    /** The affordability engine's own answer (LLD 24 N30): the layered report in the user's language, and the trace lines of §15. */
    private suspend fun affordLocal(
        afford: AffordLocal,
        request: PlaybookRequest,
        trace: RunTrace,
    ): LocalAnswer? {
        AffordTrace.lines(afford).forEach { trace.begin(StepName.RUN, Where.PHONE, it.tool).finish(it.text) }
        return AffordReply(texts).answer(afford, request.context.question.language)
    }

    /** Fills [slots] from the request, the resolvers and the defaults; returns the first required slot still missing. */
    private suspend fun fillSlots(file: PlaybookFile, request: PlaybookRequest, slots: HashMap<String, String>): PlaybookOutcome.NeedsSlot? {
        for (slot in file.slots) {
            val value = request.slots[slot.name]?.takeIf { it.isNotBlank() }
                ?: slot.resolve?.let { resolver.resolve(it, request.context.question) }?.takeIf { it.isNotBlank() }
                ?: slot.default.orEmpty()
            if (value.isBlank() && slot.required) {
                AgentMetrics.record("ask")
                return PlaybookOutcome.NeedsSlot(slot)
            }
            slots[slot.name] = value
        }
        return null
    }

    /** What the affordability dialogue wants after this run (N22); null for any other playbook or when the dialogue is not wired. */
    private suspend fun dialogueFor(
        file: PlaybookFile,
        afford: AffordLocal,
        request: PlaybookRequest,
        language: Language,
        trace: RunTrace,
    ): DialogueNext? {
        if (dialogue == null || file.id != AffordRouting.PLAYBOOK) return null
        return dialogue.next(afford, request.afford ?: AffordCase(afford.answer.request), language, request.id, trace)
    }

    private fun withBalanceChip(
        local: LocalAnswer,
        case: AffordCase?,
        language: Language,
    ): LocalAnswer = case?.let { FactProposals.balanceChip(it, language) }?.let { local.copy(chips = local.chips + it) } ?: local

    /** The Save cards after the answer (N13, N14) and the limit changes the chosen cuts make (N27): rows in the review form, nothing written. */
    private suspend fun offerSaves(
        case: AffordCase,
        afford: AffordLocal,
        request: PlaybookRequest,
        trace: RunTrace,
    ) {
        val rows = FactProposals.rows(case, afford.answer.limits, afford.answer.state.categories, request.context.question.language, ids)
        if (rows.isEmpty()) return
        val batches = desk.propose(request.context.question.text, rows, null)
        if (batches.isNotEmpty()) trace.emit(HarnessEvent.Proposed(batches, rows.size, joined = false))
    }

    private class Opening(val steps: List<LedgerStep>, val last: ToolResult?, val behaviour: BehaviourAnswer? = null, val afford: AffordLocal? = null)

    private suspend fun openingSteps(file: PlaybookFile, slots: Map<String, String>, request: PlaybookRequest): Opening {
        val input = request.privacy.toolInput(request.context.question)
        AgentMetrics.record("tool_calls", file.open.size)
        val results = coroutineScope {
            file.open.map { step ->
                async {
                    val framed = request.behaviour?.takeIf { step.action == SpendReply.PLAYBOOK }
                    val args = framed?.let { SpendReply.wireArgs(it.frame) }
                        ?: args(step.action, step.args.mapValues { (_, v) -> if (v.startsWith("$")) slots[v.drop(1)].orEmpty() else v })
                    args to tools.run(step.action, step.id, args, input.copy(behaviour = framed, afford = request.afford), lock.isLocked())
                }
            }.awaitAll()
        }
        val steps = results.mapIndexed { index, (args, result) ->
            val step = file.open[index]
            val value = result.getOrNull()
            value?.let(request.privacy::include)
            val empty = value?.facts?.firstOrNull() == tools.find(step.action)?.returns?.empty
            LedgerStep(
                step.id,
                TurnToolCall(step.action, args),
                if (value == null) {
                    "failed"
                } else if (empty) {
                    "empty"
                } else {
                    "done"
                },
                value?.facts?.joinToString(" ") ?: "Could not check ${step.action}",
            )
        }
        val done = results.mapNotNull { it.second.getOrNull() }
        return Opening(steps, done.lastOrNull(), done.firstNotNullOfOrNull { it.behaviour }, done.firstNotNullOfOrNull { it.afford })
    }

    /** Argument values are text in the file; the tool's schema says which are numbers, flags or lists. Blank values are left out. */
    private fun args(tool: String, raw: Map<String, String>): JsonObject {
        val schema = tools.find(tool)?.args.orEmpty().associateBy { it.name }
        return buildJsonObject {
            for ((key, value) in raw) {
                if (value.isBlank()) continue
                when (schema[key]?.type) {
                    "integer" -> value.toIntOrNull()?.let { put(key, it) }
                    "boolean" -> value.toBooleanStrictOrNull()?.let { put(key, it) }
                    "ids" -> put(key, JsonArray(listOf(JsonPrimitive(value))))
                    else -> put(key, value)
                }
            }
        }
    }

    private fun card(file: PlaybookFile, slots: Map<String, String>) = buildJsonObject {
        put("id", file.id)
        put("goal", file.goal)
        put("returns", file.returns)
        put("mode", file.agent.mode)
        if (file.agent.guidance.isNotBlank()) put("guidance", file.agent.guidance)
        val shape = file.answer.shape?.let(Shape::of)
        if (shape != null) put("shape", shape.key)
        put("max_words", shape?.max ?: file.answer.maxWords)
        put("slots", JsonObject(slots.filterValues { it.isNotBlank() && !it.all(Char::isDigit) }.mapValues { JsonPrimitive(it.value) }))
    }

    private fun proposals(file: PlaybookFile): Map<String, ProposalFields> = file.agent.mayPropose.associateWith { action ->
        if (action == SET_BUDGET) ProposalFields(setOf("category", "amount"), setOf("amount")) else ProposalFields(emptySet(), emptySet())
    }

    private suspend fun propose(
        proposal: TurnAction.Propose,
        request: PlaybookRequest,
        target: String?,
        trace: RunTrace,
        playbookId: String,
    ): PlaybookOutcome {
        val question = request.context.question
        val rows: List<Proposal> = when (proposal.action) {
            SET_BUDGET -> proposal.rows.mapNotNull { row ->
                val local = request.privacy.localArgs(row)
                val category = (local["category"] as? JsonPrimitive)?.content
                val amount = (request.privacy.resolve((row["amount"] as? JsonPrimitive)?.content.orEmpty()) as? Held.Amount)?.money
                val real = category != null && question.categories.any { it.id == category && !it.income && !it.archived }
                if (real && amount != null && amount.minor > 0) Proposal.SetLimit(ids.newId(), category, amount, periodId = target) else null
            }
            COPY_LAST -> listOf(Proposal.CopyBudgets(ids.newId(), periodId = target))
            else -> emptyList()
        }
        val language = question.language
        if (rows.isEmpty()) {
            trace.emit(HarnessEvent.Replied(texts.template(language, app.pennypulse.core.ai.harness.TemplateKind.EXPLAIN_UNAVAILABLE)))
            return PlaybookOutcome.Done
        }
        val batches = desk.propose(question.text, rows, null)
        trace.emit(HarnessEvent.Proposed(batches, rows.size, joined = false, advisedBy = playbookId))
        trace.emit(HarnessEvent.Replied("${request.privacy.fill(proposal.why).text} $EDIT_ROWS"))
        return PlaybookOutcome.Proposed(batches, rows.size)
    }

    /** BG-10: with no answer from the cloud, "copy last month's budget" is one free row to check and save. */
    private suspend fun copyInstead(request: PlaybookRequest, target: String?, trace: RunTrace, playbookId: String): PlaybookOutcome {
        val batches = desk.propose(request.context.question.text, listOf(Proposal.CopyBudgets(ids.newId(), periodId = target)), null)
        trace.emit(HarnessEvent.Proposed(batches, 1, joined = false, advisedBy = playbookId))
        return PlaybookOutcome.Proposed(batches, 1)
    }

    private companion object {
        const val SET_BUDGET = "set_budget"
        const val COPY_LAST = "copy_budgets_from_last_month"
        const val NEXT = "next"
        const val EDIT_ROWS = "Edit any row before saving."

        /** English lines for playbooks whose content-library template is not in the signed config yet. */
        val BUILT_IN_TEMPLATES = mapOf("plan_budget" to "I can't plan this right now. Copy last month's budget? Check the row and save.")
    }
}
