package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.afford.AffordFollowUps
import app.pennypulse.core.ai.afford.AffordSession
import app.pennypulse.core.ai.afford.Resolved
import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.core.ai.context.AgentUserCard
import app.pennypulse.core.ai.context.ContextInput
import app.pennypulse.core.ai.context.ConversationWindow
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnBudget
import app.pennypulse.core.ai.loop.AgentLoop
import app.pennypulse.core.ai.loop.AgentRequest
import app.pennypulse.core.ai.loop.LoopGoal
import app.pennypulse.core.ai.loop.LoopOutcome
import app.pennypulse.core.ai.memory.MemoryBook
import app.pennypulse.core.ai.memory.Recalled
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.playbook.*
import app.pennypulse.core.ai.prepare.FrameParser
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.tools.BehaviourRequest
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.core.ai.workflow.WorkflowLibrary
import app.pennypulse.core.ai.workflow.WorkflowRunner
import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.AskPlan
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SlotValue
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.chat.ChatSummary
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.result.getOrNull
import app.pennypulse.formats.PlaybookFile
import app.pennypulse.formats.Playbooks
import java.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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
    private val books: PlaybookLibrary,
    private val play: PlaybookRunner,
    private val gate: FeatureGate,
    val alreadyCounted: (String) -> Boolean,
    private val owner: () -> String?,
    private val catalog: ToolCatalog,
    private val memory: MemoryBook? = null,
    /** Saves the answer to Penny's question about a habit, and puts a confirmed name in the review form. */
    private val choices: SpendChoiceDesk? = null,
    /** The stored summary of a chat: what a long or reopened chat's older messages are sent as (LLD 22 §9.5). */
    private val summaryOf: suspend (String) -> ChatSummary? = { null },
) {
    private data class Waiting(
        val id: String,
        val owner: String?,
        val ask: TurnAction.Ask,
        val resume: suspend (String, RunTrace) -> Unit,
        var repeats: Int = 0,
    )

    @Volatile private var activeTopic: java.util.concurrent.atomic.AtomicBoolean? = null

    fun incoming(text: String) {
        if (TOPIC_CHANGE.containsMatchIn(text.trimStart())) activeTopic?.set(true)
    }

    private suspend fun <T> investigating(run: suspend (() -> Boolean) -> T): T {
        val changed = java.util.concurrent.atomic.AtomicBoolean(false)
        activeTopic = changed
        try {
            return run(changed::get)
        } finally {
            activeTopic = null
        }
    }

    /** Where the model's history starts in a reopened chat that has no summary (LLD 22 §10.5); null for the whole chat. */
    var historyFrom: String? = null

    /** The question Penny is waiting on, open or paused. */
    val pendingQuestion: String? get() = (pending ?: parked)?.ask?.text

    private var pending: Waiting? = null
    private var previousId: String? = null
    private var parked: Waiting? = null
    private var escalation: Pair<String, suspend (RunTrace) -> Unit>? = null
    val activeId get() = pending?.takeIf { it.owner == owner() }?.id
    val optionsOnly get() = (pending?.repeats ?: 0) > 0
    val parkedId get() = parked?.takeIf { it.owner == owner() }?.id
    val activeAsk get() = pending?.takeIf { it.owner == owner() }?.ask
    fun clear() {
        pending = null
        parked = null
        escalation = null
        previousId = null
        historyFrom = null
    }

    /** The chat as the model reads it with question [currentId]: its summary, and the messages that go word for word. */
    private suspend fun history(messages: List<ChatMessage>, currentId: String?): Pair<ChatSummary?, List<ChatMessage>> {
        val summary = messages.firstOrNull()?.let { summaryOf(it.conversationId) }
        val recent = ConversationWindow.verbatim(messages, summary, currentId)
        if (summary != null) return summary to recent
        val from = historyFrom?.let { id -> recent.indexOfFirst { it.id == id } } ?: -1
        return null to if (from < 0) recent else recent.drop(from)
    }

    suspend fun leftOver(messages: List<ChatMessage>): LeftOver {
        val message = messages.lastOrNull { it.role == ChatRole.USER } ?: return LeftOver.Nothing
        val saved = loop.find(message.id, owner())?.takeIf { it.finished == null } ?: return LeftOver.Nothing
        val asked = saved.waiting?.let { app.pennypulse.core.ai.context.TurnCodec.decode(it).getOrNull()?.action as? TurnAction.Ask }
        return when {
            asked != null -> LeftOver.Asked(asked.text)
            saved.waiting == null && messages.last() == message && saved.deadline > clock.millis() -> LeftOver.Running
            else -> LeftOver.Nothing
        }
    }

    suspend fun escalate(id: String, trace: RunTrace) {
        val action = escalation?.takeIf { it.first == id } ?: return
        escalation = null
        if (!lock.isLocked()) action.second(trace)
    }

    suspend fun resumeParked(id: String, trace: RunTrace) {
        val item = parked?.takeIf { it.id == id && it.owner == owner() && !lock.isLocked() } ?: return
        parked = pending
        pending = item
        trace.emit(HarnessEvent.AgentAsked(item.ask))
    }

    suspend fun park(trace: RunTrace) {
        val item = pending ?: return
        parked = item
        pending = null
        trace.emit(HarnessEvent.Replied("Your earlier question is paused.", listOf(Chip("Resume", ChipAction.Resume(item.id)))))
    }

    /**
     * Penny's questions about a habit are optional: any message that doesn't answer one is simply the next message, so follow-ups and
     * commands work as before. Only the phone reads these answers.
     */
    fun lapseSpendQuestion() {
        if (pending?.ask?.kind in SPEND_QUESTIONS) pending = null
    }

    suspend fun unclear(trace: RunTrace) {
        val item = pending ?: return
        if (item.ask.options.isNotEmpty() && item.repeats++ == 0) trace.emit(HarnessEvent.AgentAsked(item.ask)) else park(trace)
    }

    suspend fun accept(text: String, trace: RunTrace) {
        val item = pending ?: return
        pending = null
        if (item.owner == owner() && !lock.isLocked()) item.resume(text, trace)
    }

    private fun waitFor(request: AgentRequest, ask: TurnAction.Ask) =
        Waiting(request.id, request.owner, ask, { reply, trace -> deliver(request, trace, reply) })

    suspend fun recovery(context: HarnessContext): (suspend (RunTrace) -> Unit)? {
        if (lock.isLocked()) return null
        val messages = chats.observeCurrent().first()
        // With no chat open there is nothing to resume, and looking would clear the other chats' checkpoints.
        if (messages.isEmpty()) return null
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
        val (summary, recent) = history(messages, message.id)
        val turn = ContextInput(
            AgentLane.L3, input, AgentUserCard("plain", plan = plan(), monthsUsing = ctx.profile.monthsUsing),
            selector.capabilityMap(), selector.select(false, saved.offered).offered, conversation = recent, summary = summary,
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
        val card = saved.playbook
        if (card != null) {
            val bookId = (card["id"] as? JsonPrimitive)?.content ?: return null
            val file = books.runnable(bookId) ?: workflows.runnable(bookId)?.let(Playbooks::fromV1) ?: return null
            // A template may have entered explain mode via its one-shot follow-up.
            val restored = if (file.agent.mode == Playbooks.MODE_NONE) file.copy(agent = file.agent.copy(mode = Playbooks.MODE_EXPLAIN)) else file
            val slots = (card["slots"] as? JsonObject).orEmpty().mapNotNull { (name, value) ->
                (value as? JsonPrimitive)?.content?.let { name to it }
            }.toMap()
            val playRequest = PlaybookRequest(id, turn, request.privacy, request.goals, slots, sid)
            return { trace -> play(restored, playRequest, trace, restored = true) }
        }
        if (messages.last() != message) {
            val ask = saved.waiting?.let { app.pennypulse.core.ai.context.TurnCodec.decode(it).getOrNull()?.action as? TurnAction.Ask }
            if (ask != null) pending = waitFor(request, ask)
            return null
        }
        return { trace -> deliver(request, trace) }
    }

    suspend fun resumeOption(text: String, trace: RunTrace): Boolean {
        val ask = activeAsk ?: return false
        val answer = AskResolver.option(ask, text) ?: return false
        AgentMetrics.record("model.ask_reply.code")
        trace.begin(StepName.CHECK, Where.PHONE, "AskResolver.option").finish("Matched an option")
        accept(answer, trace)
        return true
    }

    private fun lane(question: SegmentFields.Question, text: String, confidence: Int?): AgentLane {
        val legacy = question.workflowId?.let(workflows::runnable)
        val book = question.workflowId?.let(books::runnable)
        val simple = question.simpleRead && legacy?.steps?.size == 1 && legacy.explain.instruction == null && !LaneSelector.affordability(text)
        val agent = book?.let { it.agent.mode != Playbooks.MODE_NONE } ?: (legacy?.explain?.instruction != null)
        return LaneSelector.select(
            Intent.QUESTION,
            agent && !simple,
            legacy != null || book != null,
            confidence,
            question.workflowId == null && LaneSelector.policyOnly(text),
        )
    }

    /** Whether this build and its config can run `diagnose_spending`. */
    fun answersSpending(): Boolean = books.runnable(SpendReply.PLAYBOOK) != null

    /** Whether this build and its config can run `afford_purchase` (LLD 24 §3); without it affordability stays on `can_i_spend`. */
    fun answersAffordability(): Boolean = books.runnable(AffordRouting.PLAYBOOK) != null

    /** The segment's own words, prepared again so another part's dates and categories don't leak into its frame. */
    private fun spendFrame(task: QuestionTask, question: SegmentFields.Question, text: String): BehaviourRequest? {
        if (!answersSpending()) return null
        val input = task.input
        val parsed = FrameParser.parse(Preparer.prepare(PrepareRequest(text, input.language, input.today, input.categories, input.accounts)))
        if (!SpendRoute.diagnose(question.workflowId, parsed)) return null
        return BehaviourRequest(parsed?.frame ?: QuestionFrame())
    }

    /**
     * The new playbook (LLD 23 §8.2): a lookup is answered by the phone alone; why, habits and where the period is heading get
     * one model turn over an answer that is already complete. When the model can't be reached the phone's answer is the answer.
     */
    private suspend fun spending(
        task: QuestionTask,
        spend: BehaviourRequest,
        context: ContextInput,
        privacy: AgentPrivacy,
        goals: List<LoopGoal>,
        trace: RunTrace,
        keep: (SpendSession?) -> Unit,
        mayAsk: Boolean = true,
    ) {
        val file = checkNotNull(books.runnable(SpendReply.PLAYBOOK))
        if (!allowed(file.featureKey, task.requestId)) return trace.emit(HarnessEvent.Stopped(Stop.Locked(file.featureKey)))
        val local = task.localOnly || SpendReply.isLookup(spend.frame) && !spend.more
        AgentMetrics.record("lane.${if (local) AgentLane.L1.name else AgentLane.L2.name}")
        val mode = if (local) Playbooks.MODE_NONE else Playbooks.MODE_EXPLAIN
        var told: SpendSession? = null
        val request = PlaybookRequest(task.requestId, context, privacy, goals, emptyMap(), owner(), behaviour = spend, answered = {
            told = it
            keep(it)
        })
        play(file.copy(agent = file.agent.copy(mode = mode)), request, trace)
        val answered = told ?: return
        if (!mayAsk || pending != null || choices == null || task.segments.size > 1) return
        // §7.2: one question, after the diagnosis is on screen. The answer re-runs the same calculation: same request, no new use.
        val again: suspend (RunTrace) -> Unit = { next -> spending(task.copy(localOnly = true), spend, context, privacy, goals, next, keep, mayAsk = false) }
        val question = questionAfter(task.requestId, spend, task.input, answered, choices, again)
        // §7.2: "what can I do?" either needed its one question or didn't.
        if (question == null) {
            if (SpendAsk.CUT in spend.frame.asks) AgentMetrics.record("ask_avoided.spend_choice")
            return
        }
        AgentMetrics.record("ask.${question.ask.kind}")
        pending = question
        trace.emit(HarnessEvent.AgentAsked(question.ask))
    }

    /** After "what can I do?", whether the biggest candidate may be reduced; else, once per habit, its name when the user asked about it. */
    private suspend fun questionAfter(
        requestId: String,
        spend: BehaviourRequest,
        input: PreparedInput,
        told: SpendSession,
        desk: SpendChoiceDesk,
        again: suspend (RunTrace) -> Unit,
    ): Waiting? {
        val language = input.language
        told.question?.takeIf { it.ahead != null }?.let { pattern ->
            return Waiting(requestId, owner(), SpendChoiceTexts.choiceQuestion(pattern, language), { reply, trace ->
                val choice = SpendAskReply.choice(reply, told.periodId)
                if (choice != null && desk.save(pattern.signature, choice, requestId)) {
                    again(trace)
                } else {
                    trace.emit(HarnessEvent.Replied(SpendChoiceTexts.unchanged(language)))
                }
            })
        }
        if (SpendAsk.PATTERNS !in spend.frame.asks) return null
        val pattern = told.shown.filter { SpendAskReply.about(input.text, it) }.singleOrNull()?.takeIf { it.mayAskName } ?: return null
        desk.askedName(pattern.signature)
        return Waiting(requestId, owner(), SpendChoiceTexts.nameQuestion(pattern, language), { reply, trace ->
            val label = SpendAskReply.name(reply, pattern)
            if (label != null) {
                desk.proposeName(pattern, label, reply, language, trace)
            } else {
                trace.emit(HarnessEvent.Replied(SpendChoiceTexts.unchanged(language)))
            }
        })
    }

    suspend fun answer(
        task: QuestionTask,
        trace: RunTrace,
        keepSlots: (Map<String, String>) -> Unit,
        keepSpend: (SpendSession?) -> Unit = {},
        keepAfford: (AffordSession) -> Unit = {},
    ) {
        if (lock.isLocked()) return trace.emit(HarnessEvent.Stopped(Stop.AppLocked))
        val privacy = PrivacyFloor.agentRequest(task.identity, task.accounts)
        val input = task.input
        val messages = chats.observeCurrent().first()
        // Before anything is masked, the phone's own section answers included.
        findPeople(privacy, messages, input)
        val tools = mutableSetOf("query_ledger", "get_entry")
        val single = task.segments.size <= 1
        val question = task.question
        val spend = task.spend ?: if (single) spendFrame(task, question, input.text) else null
        val sectionVisuals = mutableMapOf<String, String>()
        // Another subject ends the follow-up frame (§8.1 "until the topic changes").
        if (spend == null) keepSpend(null)
        val id = question.workflowId
        val book = id?.let(books::runnable)
        val legacy = id?.let(workflows::runnable)
        val file = book ?: legacy?.let(Playbooks::fromV1)
        val lane = lane(question, input.text, task.confidence)
        if (single && lane == AgentLane.L0) {
            AgentMetrics.record("lane.L0")
            trace.emit(LaneSelector.policyReply(input.text))
            return
        }
        if (file != null && !open(task, file)) return trace.emit(HarnessEvent.Stopped(Stop.Locked(file.featureKey)))
        val goals = segmentGoals(task, trace, privacy, tools, sectionVisuals, keepSpend)
            ?: return trace.emit(HarnessEvent.Stopped(Stop.AppLocked))
        val tags = input.words.map { it.text.lowercase().trimEnd('?') }.toSet()
        val openTools = selector.select(false, intentTags = tags).offered
        val previous = previousId?.takeIf { REFERENCE.containsMatchIn(input.text) }?.let {
            loop.previousResult(it, owner(), messages.map { m -> m.id }.toSet(), privacy)
        }
        // A restored earlier result brings its own table back, so this chat's names are added to it again.
        if (previous != null) findPeople(privacy, messages, input)
        previousId = task.requestId
        val playbooks = (task.segments.mapNotNull { (it.fields as? SegmentFields.Question)?.workflowId } + listOfNotNull(question.workflowId)).toSet()
        val recalled = memory?.recall(input.text, playbooks) ?: Recalled()
        val currentId = messages.lastOrNull { it.role == ChatRole.USER && it.text == input.text }?.id
        val (summary, recent) = history(messages, currentId)
        val context = ContextInput(
            AgentLane.L3, input,
            AgentUserCard(
                if (task.profile.encouragingOnly) "encouraging" else "plain",
                plan = plan(),
                monthsUsing = task.profile.monthsUsing,
            ),
            selector.capabilityMap(), (openTools + selector.select(false, tools).offered).distinctBy { it.id },
            snapshot = snapshot.current().getOrNull(), conversation = recent, latest = previous,
            currentMessageId = currentId,
            ledger = JsonObject(emptyMap()), budget = TurnBudget(0, 0, 0, 0, false),
            memory = recalled.lines, advice = recalled.advice, summary = summary,
        )
        val allGoals = goals.ifEmpty { listOf(LoopGoal("g1", 0, input.text)) }
        val request = AgentRequest(
            task.requestId,
            context,
            allGoals,
            privacy,
            mayRevisePlan = true,
            owner = owner(),
            intentTags = tags,
            goalVisuals = sectionVisuals,
        )
        escalation = null
        if (spend != null) return spending(task, spend, context, privacy, allGoals, trace, keepSpend)
        if (!single || file == null || modelLane(lane, task)) return deliver(request, trace)
        val slots = slots(task, file)
        val playRequest = PlaybookRequest(
            task.requestId,
            context,
            privacy,
            allGoals,
            slots,
            request.owner,
            afford = task.afford,
            tellMore = task.tellMore,
            tellMoreOffered = gate.canUse(AffordFollowUps.TELL_MORE_FEATURE) == GateDecision.Allowed,
            sinceVersion = task.affordSince,
            affordDone = keepAfford,
            manual = task.manual,
        )
        val wrapped = object : RunTrace by trace {
            override suspend fun emit(e: HarnessEvent) {
                if (e !is HarnessEvent.Replied) return trace.emit(e)
                if (lane == AgentLane.L1) {
                    escalation = task.requestId to { next ->
                        if (request.owner == owner()) play(file.copy(agent = file.agent.copy(mode = Playbooks.MODE_EXPLAIN)), playRequest, next)
                    }
                    trace.emit(e.copy(chips = e.chips + Chip("Tell me more", ChipAction.Escalate(task.requestId))))
                } else if (task.confidence != null && task.confidence < LaneSelector.HIGH) {
                    escalation = task.requestId to { next ->
                        if (request.owner == owner()) {
                            AgentMetrics.record("correction")
                            AgentMetrics.record("lane.L3")
                            deliver(request, next, reopen = true)
                        }
                    }
                    trace.emit(e.copy(feedbackId = task.requestId))
                } else {
                    trace.emit(e)
                }
            }
        }
        if (legacy != null && (lane == AgentLane.L1 || book == null)) {
            keepSlots(runner.answer(task.copy(alreadyCounted = alreadyCounted(task.requestId)), wrapped))
        } else {
            keepSlots(slots)
            play(phoneOnly(task, file), playRequest, wrapped)
        }
    }

    /** One table per chat (P16b Phase 0 Q5-e): every name typed in it stays masked, in the same order each time. */
    private fun findPeople(privacy: AgentPrivacy, messages: List<ChatMessage>, input: PreparedInput) {
        val labels = input.categories.map { it.name }
        messages.filter { it.role == ChatRole.USER }.forEach { privacy.findPeople(it.text, labels) }
        privacy.findPeople(input.text, labels)
    }

    /** One section's local spending answer, with amounts as references, and its chart for the phone. */
    private suspend fun spendSection(
        index: Int,
        text: String,
        spend: BehaviourRequest,
        privacy: AgentPrivacy,
        input: PreparedInput,
        trace: RunTrace,
        keep: (SpendSession?) -> Unit,
        visuals: MutableMap<String, String>,
    ): String? {
        val step = trace.begin(StepName.RUN, Where.PHONE, SpendReply.PLAYBOOK)
        // A result id far above the loop's own (r1, r2, ...), so their references can never collide.
        val result = catalog.run(
            SpendReply.PLAYBOOK,
            "r${SECTION_RESULT + index}",
            SpendReply.wireArgs(spend.frame),
            privacy.toolInput(input).copy(behaviour = spend),
            lock.isLocked(),
        ).getOrNull()
        val answer = result?.behaviour?.takeIf { it.lines.isNotEmpty() }
        if (answer == null) {
            step.fail("Could not check $text")
            return null
        }
        privacy.include(result)
        keep(SpendReply.session(answer, input.language, input.today.year))
        step.finish("${answer.lines.size} findings")
        // A section holds one visual: the first, which is the forecast chart.
        SpendReply.visuals(answer, input.language, input.today.year).firstOrNull()?.let { visuals["g${index + 1}"] = it }
        return answer.lines.joinToString("\n")
    }

    /**
     * One goal per part of the message (HL29): the tools its playbook needs, and the answers the phone can give before the loop
     * starts. Null when the app locked on the way.
     */
    private suspend fun segmentGoals(
        task: QuestionTask,
        trace: RunTrace,
        privacy: AgentPrivacy,
        tools: MutableSet<String>,
        sectionVisuals: MutableMap<String, String>,
        keepSpend: (SpendSession?) -> Unit,
    ): List<LoopGoal>? {
        val input = task.input
        val single = task.segments.size <= 1
        return task.segments.mapIndexed { index, segment ->
            val q = segment.fields as SegmentFields.Question
            val text = segment.words.joinToString(" ") { input.words[it].text }
            val segmentLane = lane(q, text, task.segmentConfidence[index])
            AgentMetrics.record("lane.${segmentLane.name}")
            q.workflowId?.let(books::runnable)?.let { candidate ->
                tools += candidate.open.map { it.action }
                tools += candidate.agent.extraTools
            }
            val file = q.workflowId?.let(workflows::runnable)
            file?.steps?.forEach { tools += it.action }
            var result: String? = if (segmentLane == AgentLane.L0) "Check the app policy in Settings." else null
            // Each spending part of a longer message is answered on the phone first, and keeps that answer whatever else fails.
            val framed = if (single) null else spendFrame(task, q, text)
            if (framed != null) {
                if (lock.isLocked()) return null
                tools += SpendReply.PLAYBOOK
                result = spendSection(index, text, framed, privacy, input, trace, keepSpend, sectionVisuals)
            } else if (!single && file != null && segmentLane == AgentLane.L1) {
                if (lock.isLocked()) return null
                trace.emit(HarnessEvent.Goal(segment.words.joinToString(" ") { input.words[it].text }))
                runner.answer(
                    task.copy(question = q),
                    object : RunTrace by trace {
                        override suspend fun emit(e: HarnessEvent) {
                            if (e is HarnessEvent.Replied) result = privacy.maskAnswer(e.text) else trace.emit(e)
                        }
                    },
                )
            }
            trace.emit(HarnessEvent.Goal(null))
            LoopGoal("g${index + 1}", index, segment.words.joinToString(" ") { input.words[it].text }, localResult = result)
        }
    }

    private fun slots(task: QuestionTask, file: PlaybookFile): Map<String, String> {
        val input = task.input
        val priorSlots = task.last?.takeIf { it.id == file.id }?.slots.orEmpty().filterKeys { name ->
            file.slots.none { it.name == name && it.type.equals("amount", true) }
        }
        return priorSlots + task.question.slots.mapNotNull { (name, value) ->
            val resolved = when (value) {
                is SlotValue.Id -> value.id
                is SlotValue.Words -> value.words.joinToString(" ") { input.words[it].text }
                SlotValue.SameAsLast -> task.last?.slots?.get(name)
            }
            resolved?.let { name to it }
        }.toMap()
    }

    /** The sheet's question is free: no model runs, so no use is counted (AF17). */
    private fun open(task: QuestionTask, file: PlaybookFile) = task.manual || allowed(file.featureKey, task.requestId)

    private fun modelLane(lane: AgentLane, task: QuestionTask) = lane == AgentLane.L3 && !task.manual

    private fun phoneOnly(task: QuestionTask, file: PlaybookFile) =
        if (task.manual) file.copy(agent = file.agent.copy(mode = Playbooks.MODE_NONE)) else file

    private fun allowed(key: String, requestId: String): Boolean = when (gate.canUse(key)) {
        GateDecision.Allowed -> true
        is GateDecision.LimitReached -> alreadyCounted(requestId)
        else -> false
    }

    private suspend fun play(file: PlaybookFile, request: PlaybookRequest, trace: RunTrace, reply: String? = null, restored: Boolean = false) {
        if (!request.manual && !allowed(file.featureKey, request.id)) return trace.emit(HarnessEvent.Stopped(Stop.Locked(file.featureKey)))
        val result = investigating { play.run(file, request.copy(topicChanged = it), trace, reply, restored) }
        val waiting = when (result) {
            is PlaybookOutcome.Ask -> Waiting(request.id, request.owner, result.ask, { answer, next -> play(file, request, next, answer) })
            is PlaybookOutcome.NeedsSlot -> {
                val slot = result.slot
                val ask = TurnAction.Ask(slot.type.lowercase(), slot.ask ?: "Which ${slot.name.replace('_', ' ')} should I use?", emptyList(), "", emptyList())
                Waiting(request.id, request.owner, ask, { answer, next ->
                    val q = request.context.question
                    val parsed = Preparer.prepare(PrepareRequest(answer, q.language, q.today, q.categories, q.accounts))
                    val value = when (ask.kind) {
                        "amount" -> parsed.amounts.singleOrNull()?.let { request.privacy.ref("ask.${slot.name}", it.value, core = true) }
                        "category" -> q.categories.find { !it.archived && it.name.equals(answer, true) }?.id
                        "account" -> q.accounts.find { it.name.equals(answer, true) }?.id
                        else -> answer
                    }
                    play(file, request.copy(slots = if (value == null) request.slots else request.slots + (slot.name to value)), next)
                })
            }
            is PlaybookOutcome.AffordAsk -> affordWaiting(result.plan, result.ask, result.case, file, request)
            else -> return
        }
        pending = waiting
        trace.emit(HarnessEvent.AgentAsked(waiting.ask))
    }

    /**
     * An affordability ask (LLD 24 N22): the reply is read against the engine's plan, applied to the case, and the playbook runs again with
     * it. Same request id, so no new use is counted. An answer that does not fit asks the same thing again with what did not fit named (§7.5).
     */
    private fun affordWaiting(
        plan: AskPlan,
        ask: TurnAction.Ask,
        case: AffordCase,
        file: PlaybookFile,
        request: PlaybookRequest,
    ): Waiting {
        val dialogue = checkNotNull(play.dialogue)
        val q = request.context.question
        return Waiting(request.id, request.owner, ask, { reply, trace ->
            when (val resolved = dialogue.resolve(case, plan, reply, q.today, q.language)) {
                is Resolved.Next -> play(file, request.copy(afford = resolved.case), trace)
                is Resolved.Reask -> again(dialogue.reask(plan, resolved.problems, q.language), plan, case, file, request, trace)
                Resolved.NotAnAnswer -> again(ask, plan, case, file, request, trace)
            }
        })
    }

    private suspend fun again(
        ask: TurnAction.Ask,
        plan: AskPlan,
        case: AffordCase,
        file: PlaybookFile,
        request: PlaybookRequest,
        trace: RunTrace,
    ) {
        pending = affordWaiting(plan, ask, case, file, request)
        trace.emit(HarnessEvent.AgentAsked(ask))
    }

    internal suspend fun deliver(request: AgentRequest, trace: RunTrace, reply: String? = null, reopen: Boolean = false) {
        val result = investigating { loop.run(request.copy(topicChanged = it), trace, reply, reopen) }
        when (result) {
            is LoopOutcome.Ask -> {
                pending = waitFor(request, result.ask)
                trace.emit(HarnessEvent.AgentAsked(result.ask))
            }
            LoopOutcome.Locked -> trace.emit(HarnessEvent.Stopped(Stop.AppLocked))
            is LoopOutcome.Reply -> Unit
            is LoopOutcome.Proposal -> error("Open questions do not offer write actions")
        }
    }
    private companion object {
        const val SECTION_RESULT = 901
        val SPEND_QUESTIONS = setOf(SpendChoiceTexts.CHOICE_KIND, SpendChoiceTexts.NAME_KIND)
        val TOPIC_CHANGE =
            Regex("""^(?:change (?:the )?topic|new topic|never mind|nevermind|forget that|chhodo|छोड़ो|विषय बदलो)(?:[\s,.!?।]|$)""", RegexOption.IGNORE_CASE)
        val REFERENCE = Regex("""\b(that|those|that order|same entry|last month)\b""", RegexOption.IGNORE_CASE)
    }
}
