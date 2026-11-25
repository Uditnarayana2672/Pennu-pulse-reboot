package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.core.ai.context.AgentUserCard
import app.pennypulse.core.ai.context.ContextInput
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnBudget
import app.pennypulse.core.ai.loop.AgentLoop
import app.pennypulse.core.ai.loop.AgentRequest
import app.pennypulse.core.ai.loop.LoopGoal
import app.pennypulse.core.ai.loop.LoopOutcome
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.core.ai.workflow.WorkflowLibrary
import app.pennypulse.core.ai.workflow.WorkflowRunner
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.result.getOrNull
import java.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject

/** HL29 uses the validated segment spans, including two segments that selected the same workflow. */
class GroupedQuestions(
    private val loop: AgentLoop,
    private val workflows: WorkflowLibrary,
    private val runner: WorkflowRunner,
    private val selector: ToolsetSelector,
    private val snapshot: MoneySnapshot,
    private val chats: ChatStore,
    private val plan: () -> String,
    private val clock: Clock,
    private val lock: AppLockState,
    private val owner: () -> String?,
) {
    private var pending: Pair<AgentRequest, TurnAction.Ask>? = null

    suspend fun recovery(context: HarnessContext): AgentRequest? {
        if (lock.isLocked()) return null
        val messages = chats.observeCurrent().first()
        val message = messages.lastOrNull { it.role == ChatRole.USER }
        val sid = owner()
        val (id, saved) = loop.recover(message?.id.orEmpty(), sid, messages.map { it.id }.toSet()) ?: return null
        if (message == null || messages.last() != message && saved.waiting == null) return null
        val ctx = context.snapshot()
        val input = Preparer.prepare(
            PrepareRequest(
                message.text,
                ctx.language,
                ctx.today,
                ctx.categories,
                ctx.accounts,
                ctx.learned,
                ctx.recentEntries,
                ctx.workflows,
            ),
        )
        val turn = ContextInput(
            AgentLane.L3, input, AgentUserCard("plain", plan = plan(), monthsUsing = ctx.profile.monthsUsing),
            clock.zone, selector.capabilityMap(), selector.select(false, saved.offered).offered, conversation = messages,
            currentMessageId = message.id, ledger = JsonObject(emptyMap()), budget = TurnBudget(0, 0, 0, 0, false),
        )
        val request = AgentRequest(
            id,
            turn,
            saved.ledger.goals + saved.deferred,
            PrivacyFloor.agentRequest(ctx.identity, ctx.accountNames),
            mayRevisePlan = true,
            owner = sid,
        )
        if (messages.last() != message) {
            val ask = saved.waiting?.let { app.pennypulse.core.ai.context.TurnCodec.decode(it).getOrNull()?.action as? TurnAction.Ask }
            if (ask != null) pending = request to ask
            return null
        }
        return request
    }

    suspend fun resumeOption(text: String, trace: RunTrace): Boolean {
        val (request, ask) = pending ?: return false
        pending = null
        if (request.owner != owner()) return false
        val option = ask.options.find { it.label.equals(text.trim(), true) || it.value == text.trim() } ?: return false
        deliver(request, trace, option.label)
        return true
    }

    suspend fun answer(task: QuestionTask, trace: RunTrace) {
        if (lock.isLocked()) return trace.emit(HarnessEvent.Stopped(Stop.AppLocked))
        val privacy = PrivacyFloor.agentRequest(task.identity, task.accounts)
        val input = task.input
        privacy.findPeople(input.text, input.categories.map { it.name })
        val tools = mutableSetOf("query_ledger", "get_entry")
        val goals = task.segments.mapIndexed { index, segment ->
            val q = segment.fields as SegmentFields.Question
            val file = q.workflowId?.let(workflows::runnable)
            file?.steps?.forEach { tools += it.action }
            var result: String? = null
            if (file != null && file.steps.size == 1 && file.explain.instruction == null) {
                if (lock.isLocked()) return trace.emit(HarnessEvent.Stopped(Stop.AppLocked))
                runner.answer(
                    task.copy(question = q),
                    object : RunTrace by trace {
                        override suspend fun emit(e: HarnessEvent) {
                            if (e is HarnessEvent.Replied) result = privacy.maskAnswer(e.text) else trace.emit(e)
                        }
                    },
                )
            }
            LoopGoal("g${index + 1}", index, segment.words.joinToString(" ") { input.words[it].text }, localResult = result)
        }
        val messages = chats.observeCurrent().first()
        val context = ContextInput(
            AgentLane.L3, input,
            AgentUserCard(
                if (task.profile.encouragingOnly) "encouraging" else "plain",
                plan = plan(),
                monthsUsing = task.profile.monthsUsing,
            ),
            clock.zone, selector.capabilityMap(), selector.select(false, tools).offered,
            snapshot = snapshot.current().getOrNull(), conversation = messages,
            currentMessageId = messages.lastOrNull { it.role == ChatRole.USER && it.text == input.text }?.id,
            ledger = JsonObject(emptyMap()), budget = TurnBudget(0, 0, 0, 0, false),
        )
        deliver(AgentRequest(task.requestId, context, goals, privacy, mayRevisePlan = true, owner = owner()), trace)
    }

    internal suspend fun deliver(request: AgentRequest, trace: RunTrace, reply: String? = null) {
        when (val result = loop.run(request, trace, reply)) {
            is LoopOutcome.Ask -> {
                pending = request to result.ask
                trace.emit(HarnessEvent.Replied(result.ask.text, result.ask.options.map { Chip(it.label, ChipAction.Say(it.label)) }))
            }
            LoopOutcome.Locked -> trace.emit(HarnessEvent.Stopped(Stop.AppLocked))
            is LoopOutcome.Reply -> Unit
            is LoopOutcome.Proposal -> error("Open questions do not offer write actions")
        }
    }
}
