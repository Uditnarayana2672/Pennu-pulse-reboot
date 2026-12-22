package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.afford.AffordFollow
import app.pennypulse.core.ai.afford.AffordFollowUps
import app.pennypulse.core.ai.harness.ConversationState.RowAsk
import app.pennypulse.core.ai.harness.ConversationState.WaitingQuestion
import app.pennypulse.core.ai.memory.MemoryBook
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.playbook.SpendReply
import app.pennypulse.core.ai.prepare.FollowUp
import app.pennypulse.core.ai.prepare.FrameParser
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.core.ai.privacy.OutboundParts
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.tools.BehaviourRequest
import app.pennypulse.domain.affordability.AffordForm
import app.pennypulse.domain.affordability.ManualAfford
import app.pennypulse.domain.ai.AmountCandidate
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PendingAsk
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SlotValue
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatRules
import app.pennypulse.domain.chat.ChatTitles
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.voice.SpokenQuestion
import java.time.Clock
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The harness loop for one chat (LLD 21 §2, §6; P13 part E): prepare (code) → understand (one model, behind [UnderstanderFactory]) →
 * check ([UnderstandingValidator]) → route ([Router]) → propose, ask back, answer or hand on. Every step is a [HarnessEvent] emitted
 * when it really happens. Messages run one at a time. Nothing is written here: rows wait in the review form until the user saves.
 */
class Harness(
    private val context: HarnessContext,
    private val understanders: UnderstanderFactory,
    private val validator: UnderstandingValidator,
    private val router: Router,
    private val desk: ProposalDesk,
    private val gate: FeatureGate,
    private val clock: Clock,
    private val newRequestId: () -> String,
    private val questions: QuestionAnswerer = QuestionAnswerer.NOT_YET,
    private val tasks: ChatTasks = ChatTasks.NOT_YET,
    private val texts: Texts = Texts(),
    private val local: LocalModelReady = LocalModelReady.NONE,
    private val grouped: GroupedQuestions? = null,
    /** Whether this harness is a saved chat's, so "rename this chat" means something. The voice harness has no chat. */
    private val renamesChats: Boolean = grouped != null,
    /** The voice harness's: it answers no question itself, and leaves each one to a new chat (LLD 22 §13). */
    private val handsQuestionsOver: Boolean = false,
    /** What Penny remembers, for "forget X" and "what do you know about me". The voice harness has none. */
    private val memory: MemoryBook? = null,
    /** "Don't show this again", "keep it this month" and habit names. The voice harness has none. */
    private val choices: SpendChoiceDesk? = null,
) {
    val usesLegacyQuestions get() = grouped == null
    val parkedAgentId get() = grouped?.parkedId
    val agentId get() = grouped?.activeId
    val optionsOnly get() = grouped?.optionsOnly == true
    val agentAsk get() = grouped?.activeAsk
    fun leaveWithAsk(): Flow<HarnessEvent> = run { grouped?.park(this) }

    /** The question Penny is waiting on, open or paused. It expires with the session (LLD 22 §10.5). */
    val pendingQuestion: String? get() = grouped?.pendingQuestion

    suspend fun newSession() = mutex.withLock {
        state.clear()
        grouped?.clear()
    }

    /**
     * A saved chat is open again (LLD 22 §10.5): its last user messages become the understanding turns, masked afresh. With no
     * summary, the model's history starts at the last [ChatRules.RESUME_HISTORY] messages. Old asks, forms and refs are not brought back.
     */
    suspend fun restoreSession(messages: List<ChatMessage>) {
        val ctx = context.snapshot()
        val turns = messages.filter { it.role == ChatRole.USER }.takeLast(ConversationState.TURNS).map {
            PrivacyFloor.shapeOutbound(OutboundParts(text = it.text, identity = ctx.identity, accounts = ctx.accountNames)).text
        }
        mutex.withLock {
            state.restoreTurns(turns)
            grouped?.historyFrom =
                messages.filter { it.role == ChatRole.USER || it.role == ChatRole.ASSISTANT }.takeLast(ChatRules.RESUME_HISTORY).firstOrNull()?.id
        }
    }

    /** What a chat left behind when the process died: a question still running, one Penny had asked, or nothing. */
    suspend fun leftOver(messages: List<ChatMessage>): LeftOver = grouped?.leftOver(messages) ?: LeftOver.Nothing

    val state = ConversationState(clock)
    private val mutex = Mutex()

    /** An interrupted agent request belongs to the last user message, even after process recreation. */
    suspend fun recovery(): Flow<HarnessEvent>? {
        val group = grouped ?: return null
        val request = mutex.withLock { group.recovery(context) } ?: return null
        return run { request(this) }
    }

    fun handle(message: UserMessage): Flow<HarnessEvent> {
        grouped?.incoming(message.text)
        return run { message(message) }
    }

    /** The form [batchId] was saved ([savedRowIds]) or discarded (empty): a question waiting for it is answered now (R8). */
    fun formClosed(
        batchId: String,
        savedRowIds: List<String>,
    ): Flow<HarnessEvent> =
        run {
            if (state.openBatchId == batchId) state.openBatchId = null
            if (savedRowIds.isNotEmpty()) {
                state.lastSaved = savedRowIds
                state.lastSavedBatchId = batchId
                state.lastSavedAt = state.now()
            }
            if (state.openAsk?.batchId == batchId) state.openAsk = null
            state.queuedAsks = state.queuedAsks.filter { it.batchId != batchId }
            if (state.waiting?.batchId == batchId) answerWaiting()
        }

    /** Two minutes passed with the form still open (R8): the waiting question is answered anyway, with a note. */
    fun waitingDue(): Flow<HarnessEvent> = run { answerWaiting() }

    /**
     * A chip the person tapped that the harness answers itself, with no model (P13 part H): an ask-back's "Paid ₹250" or "Didn't
     * pay" (§9.2, same question, so nothing is counted), or a composer suggestion that runs its workflow on the phone (free, works
     * offline and with the allowance used up, LLD 21 §8.15-§8.16). Other chips are the chat's own (send, undo, open a screen).
     */
    fun chip(
        action: ChipAction,
        label: String,
    ): Flow<HarnessEvent> = run { tapped(action, label) }

    private fun run(block: suspend Run.() -> Unit): Flow<HarnessEvent> =
        channelFlow {
            mutex.withLock {
                val r = Run(this)
                r.block()
                r.done()
            }
        }

    private inner class Run(private val out: ProducerScope<HarnessEvent>) : RunTrace {
        private val start = clock.millis()
        private var lastStep = 0

        override suspend fun emit(e: HarnessEvent) = out.send(e)

        override suspend fun begin(
            name: StepName,
            where: Where,
            tool: String,
        ): Step {
            val step = Step(++lastStep, clock.millis())
            emit(HarnessEvent.StepStarted(step.id, name, where, tool))
            return step
        }

        private inner class Step(val id: Int, val at: Long) : RunStep {
            override suspend fun finish(result: String) = emit(HarnessEvent.StepFinished(id, result, clock.millis() - at))

            override suspend fun fail(reason: String) = emit(HarnessEvent.StepFailed(id, reason, clock.millis() - at))
        }

        suspend fun done() = emit(HarnessEvent.Done(clock.millis() - start, lastStep))

        suspend fun message(m: UserMessage) {
            settleLapsed()
            // A rename is the chat's own command, read before anything else; it counts as handled.
            if (m.locked || ownCommand(m.text)) return refusedWhenLocked(m)
            if (grouped?.resumeOption(m.text, this) == true) return
            // On the phone (part I): the cloud's gates don't apply to a message the local model understands.
            val ctx = context.snapshot()
            if (affordPreflight(m.text, ctx)) return
            if (answeredByCode(m.text, ctx)) return
            grouped?.lapseSpendQuestion()
            val agentId = grouped?.activeId
            state.ageSpend()
            state.ageAfford()
            if (followUpCommand(m.text, ctx)) return
            if (!local.ready() && heldAtGate(m.text, ctx, agentId)) return
            val open = state.openAsk
            val prepare = begin(StepName.PREPARE, Where.PHONE, "Preparer.prepare")
            val input = Preparer.prepare(
                PrepareRequest(
                    text = m.text,
                    language = ctx.language,
                    today = ctx.today,
                    categories = ctx.categories,
                    accounts = ctx.accounts,
                    learned = ctx.learned,
                    recentEntries = ctx.recentEntries,
                    workflows = ctx.workflows,
                    pendingAsk =
                    grouped?.activeAsk?.let { PendingAsk(AskTemplate.ASK_WHICH_ENTRY, "", it.options.map { option -> option.label }, 1, it.kind, it.text) }
                        ?: open?.let { PendingAsk(it.template, it.rowId, emptyList(), it.asked) },
                ),
            )
            prepare.finish("${input.words.size} words · ${input.amounts.size} amounts · ${input.dates.size} dates")

            // An ask-back reply belongs to the same question: same request id, so it is never counted again (PP-D48, R4).
            // A spoken question handed over keeps the id it was understood under.
            val requestId = requestIdFor(m, agentId, open)
            val u = understoodAlready(m) ?: understand(input, requestId, ctx) ?: return

            val check = begin(StepName.CHECK, Where.PHONE, "UnderstandingValidator.check")
            val resolved = if (grouped ==
                null
            ) {
                u
            } else {
                u.copy(segments = u.segments.map { LaneSelector.resolve(it, input, state.lastWorkflow?.id, affordRoute(ctx)) })
            }
            val currentValidator = if (grouped?.alreadyCounted?.invoke(requestId) == true) validator.forCountedRequest() else validator
            val validated = currentValidator.check(resolved, input)
            val checked = if (agentId == null) validated else remainingAfterAsk(validated, input, grouped, check) ?: return
            val executionId = if (agentId == null) requestId else newRequestId()
            check.finish("${checked.segments.size} parts · ${checked.flags.size} fixed · ${checked.dropped} dropped")
            checked.segments.mapNotNull { (it.fields as? SegmentFields.Question)?.reasoning }.forEach { emit(HarnessEvent.Reasoning(it)) }

            val route = begin(StepName.ROUTE, Where.PHONE, "Router.route")
            checked.segments.filter { it.intent != Intent.QUESTION }.forEach {
                AgentMetrics.record("lane.${LaneSelector.select(it.intent, false, false, null).name}")
            }
            val plan = router.route(checked, input)
            route.finish(plan.joinToString(" · ") { it.label() })
            topic(plan, checked, input)

            // §9.2: a new log joins the batch and the ask stays open; anything else parks it.
            if (open != null && plan.any { it !is Task.AnswerAsk && it !is Task.Propose }) parkAsks()
            performOrHandOver(questionsFor(m.text, u, checked, executionId), checked, input, executionId, ctx, plan)
        }

        /**
         * N0 (LLD 24): distress gets a calm line and no verdict; a "which fund" is refused, and a contribution check is offered
         * when an amount came with it.
         */
        private suspend fun affordPreflight(text: String, ctx: ContextSnapshot): Boolean {
            if (grouped == null) return false
            val amount = prepared(text, ctx).amounts.firstOrNull { !it.computed }
            return when (val verdict = AffordPreflight.check(text, amount != null)) {
                AffordPreflight.Verdict.Proceed -> false
                AffordPreflight.Verdict.Distress -> {
                    emit(HarnessEvent.Replied(texts.line("tmpl.afford.distress", ctx.language) ?: AffordTexts.DISTRESS))
                    true
                }
                is AffordPreflight.Verdict.Security -> {
                    val chip = amount?.takeIf { verdict.hasAmount }?.let {
                        val shown = app.pennypulse.core.ai.workflow.Format.money(it.value)
                        Chip(
                            texts.line("tmpl.afford.chip.contribution", ctx.language, mapOf("amount" to shown)) ?: AffordTexts.contribution(shown),
                            ChipAction.Say(AffordTexts.contributionQuestion(shown)),
                        )
                    }
                    emit(HarnessEvent.Replied(texts.line("tmpl.afford.security", ctx.language) ?: AffordTexts.SECURITY, listOfNotNull(chip)))
                    true
                }
            }
        }

        private fun affordRoute(ctx: ContextSnapshot) = grouped?.let { AffordRoute(ctx.safeToday, it.answersAffordability()) }

        private fun requestIdFor(m: UserMessage, agentId: String?, open: RowAsk?): String =
            m.spoken?.requestId ?: agentId ?: open?.requestId ?: newRequestId()

        private fun understoodAlready(m: UserMessage): Understanding? = m.spoken?.understood

        private suspend fun performOrHandOver(
            spoken: SpokenQuestion?,
            checked: Checked,
            input: PreparedInput,
            requestId: String,
            ctx: ContextSnapshot,
            plan: List<Task>,
        ) {
            if (spoken == null) performPlan(checked, input, requestId, ctx, plan) else handOver(spoken, checked, input, requestId, ctx, plan)
        }

        private suspend fun handOver(
            spoken: SpokenQuestion,
            checked: Checked,
            input: PreparedInput,
            requestId: String,
            ctx: ContextSnapshot,
            plan: List<Task>,
        ) {
            // What isn't a question (an entry said with it) is handled here; the question waits for the chat.
            val rest = checked.segments.filter { it.intent != Intent.QUESTION }
            val others = plan.filter { it !is Task.Question }
            if (others.isNotEmpty()) performPlan(checked.copy(understanding = checked.understanding.copy(segments = rest)), input, requestId, ctx, others)
            emit(HarnessEvent.AskInChat(spoken))
        }

        /** The questions in what was said, as the chat will receive them; null when there are none. */
        private fun questionsFor(text: String, understood: Understanding, checked: Checked, requestId: String): SpokenQuestion? {
            if (!handsQuestionsOver || checked.segments.none { it.intent == Intent.QUESTION }) return null
            val questions = understood.copy(segments = understood.segments.filter { it.intent == Intent.QUESTION })
            return SpokenQuestion(text, questions, requestId).takeIf { questions.segments.isNotEmpty() }
        }

        /** Before a new message: an old ask is parked, and a question that was waiting for a form is answered. */
        private suspend fun settleLapsed() {
            if (state.askExpired()) parkAsks()
            if (state.waiting != null) answerWaiting()
        }

        private suspend fun refusedWhenLocked(m: UserMessage) {
            if (m.locked) emit(HarnessEvent.Stopped(Stop.AppLocked))
        }

        /** What the chat's title could say about this message (LLD 22 §10.3); the chat uses it only for its first one. */
        private suspend fun topic(plan: List<Task>, checked: Checked, input: PreparedInput) {
            val questions = checked.segments.mapNotNull { it.fields as? SegmentFields.Question }
            ChatTopics.of(plan, questions, input.categories, input.language)?.let { emit(HarnessEvent.Topic(it)) }
        }

        /** Commands about the chat and Penny's memory, read on the phone before any gate or model (lane L1). */
        private suspend fun ownCommand(text: String): Boolean = renamed(text) || aboutMemory(text)

        private suspend fun aboutMemory(text: String): Boolean {
            val book = memory ?: return false
            val command = MemoryCommand.parse(text) ?: return false
            val language = context.snapshot().language
            val events = when (command) {
                MemoryCommand.About -> {
                    val lines = book.active().map { it.text }
                    val see = listOf(Chip(MemoryTexts.see(language), ChipAction.Open(MEMORY_SCREEN))).takeIf { lines.isNotEmpty() }
                    listOf(HarnessEvent.Replied(MemoryTexts.about(lines, language), see.orEmpty()))
                }
                MemoryCommand.ForgetAll -> listOf(HarnessEvent.ConfirmForgetAll(MemoryTexts.forgotAll(language)))
                is MemoryCommand.Forget -> {
                    // Nothing remembered by that name: it is some other request, and goes the usual way.
                    val gone = book.forget(command.subject).ifEmpty { return false }
                    listOf(HarnessEvent.Replied(MemoryTexts.forgot(gone, language)))
                }
            }
            AgentMetrics.record("lane.L1")
            begin(StepName.ROUTE, Where.PHONE, "MemoryCommand.parse").finish("About what Penny remembers")
            events.forEach { emit(it) }
            return true
        }

        /** "Rename this chat to …": done on the phone, with no model and no gate. Only the chat's own harness has chats to rename. */
        private suspend fun renamed(text: String): Boolean {
            if (!renamesChats) return false
            val title = RenameCommand.parse(text)?.let(ChatTitles::clip) ?: return false
            AgentMetrics.record("lane.L1")
            begin(StepName.ROUTE, Where.PHONE, "RenameCommand.parse").finish("Rename this chat")
            emit(HarnessEvent.RenameChat(title))
            emit(HarnessEvent.Replied(RenameCommand.reply(title, context.snapshot().language)))
            return true
        }

        /** A reply to the agent's open ask that code can read, without a model. */
        private suspend fun answeredByCode(text: String, ctx: ContextSnapshot): Boolean {
            val waiting = grouped ?: return false
            val ask = waiting.activeAsk ?: return false
            val parsed = Preparer.prepare(PrepareRequest(text, ctx.language, ctx.today, ctx.categories, ctx.accounts))
            val reply = AskResolver.parse(ask, parsed) ?: return false
            AgentMetrics.record("model.ask_reply.code")
            begin(StepName.CHECK, Where.PHONE, "AskResolver.parse").finish("Matched ${ask.kind}")
            waiting.accept(reply, this)
            return true
        }

        /** Whether a cloud gate ends the message here. Out of uses, a spending question is still answered by the phone (DS-21). */
        private suspend fun heldAtGate(text: String, ctx: ContextSnapshot, agentId: String?): Boolean {
            val stop = cloudStop(ctx, agentId) ?: return false
            val answered = stop is Stop.LimitReached && localSpending(prepared(text, ctx), newRequestId(), ctx)
            if (!answered) emit(HarnessEvent.Stopped(stop))
            return true
        }

        private fun prepared(text: String, ctx: ContextSnapshot): PreparedInput = Preparer.prepare(
            PrepareRequest(text, ctx.language, ctx.today, ctx.categories, ctx.accounts, ctx.learned, ctx.recentEntries, ctx.workflows),
        )

        /**
         * "And weekends?", "without that dinner?", "tell me more" (LLD 23 §8.6): read on the phone against the last frame, so no
         * understanding call is made. A message that isn't clearly a follow-up goes the usual way.
         */
        private suspend fun followUp(text: String, ctx: ContextSnapshot): Boolean {
            val spending = grouped?.takeIf { it.activeAsk == null && state.openAsk == null && it.answersSpending() } ?: return false
            val session = state.spend ?: return false
            val input = prepared(text, ctx)
            // Asking about one of the habits just told ("what are those ₹35 payments?") looks at that habit alone.
            val about = session.shown.singleOrNull { SpendAskReply.asksAbout(text, it) }
            val next = about?.let { FollowUp(session.frame.copy(asks = setOf(SpendAsk.PATTERNS), categoryIds = setOfNotNull(it.categoryId))) }
                ?: FrameParser.followUp(input, session.frame, session.seen) ?: return false
            begin(StepName.CHECK, Where.PHONE, "FrameParser.followUp").finish("A follow-up to your last question")
            val spend = BehaviourRequest(next.frame, if (next.more) session.said else emptySet(), next.more)
            // A lookup needs no cloud at all; the rest is polished only when the cloud may be used now.
            val unreachable = cloudStop(ctx, null) != null
            spending.answer(
                spendTask(input, newRequestId(), ctx, spend, unreachable),
                this,
                keepSlots = {},
                keepSpend = { state.spend = it },
            )
            return true
        }

        /** What the last answer can be followed up with: a command about what it showed, an affordability follow-up, or a spending one. */
        private suspend fun followUpCommand(text: String, ctx: ContextSnapshot): Boolean =
            choiceCommand(text, ctx) || affordFollowUp(text, ctx) || followUp(text, ctx)

        /**
         * "What if ₹40k?", "I took the EMI", "tell me more" (LLD 24 N31b, N33, N34): read on the phone against the open case, so there is no
         * understanding call, and the case keeps the request id it was counted under, so the answer is not counted again (AF-E68).
         */
        private suspend fun affordFollowUp(text: String, ctx: ContextSnapshot): Boolean {
            val grouped = grouped?.takeIf { it.activeAsk == null && state.openAsk == null && it.answersAffordability() } ?: return false
            val session = state.afford ?: return false
            val input = prepared(text, ctx)
            val follow = AffordFollowUps.parse(text, input, session) ?: return false
            begin(StepName.CHECK, Where.PHONE, "AffordFollowUps.parse").finish("A follow-up to your affordability answer")
            AgentMetrics.record("afford.followup")
            if (follow is AffordFollow.TookEmi) {
                val desk = choices ?: return false
                AgentMetrics.record("afford.plan_accepted")
                AgentMetrics.record("lane.L1")
                state.openBatchId = desk.proposeEmi(session, ctx.language, text, state.openBatchId, this) ?: state.openBatchId
                return true
            }
            val case = (follow as? AffordFollow.Change)?.case ?: session.case
            val task = QuestionTask(
                SegmentFields.Question(AffordRouting.PLAYBOOK, amountSlot),
                input.withAmount(case.request.amount),
                session.requestId,
                0,
                state.lastWorkflow,
                ctx.identity,
                ctx.accountNames,
                ctx.profile,
                afford = case,
                tellMore = follow is AffordFollow.TellMore,
                affordSince = session.dataVersion,
            )
            grouped.answer(task, this, keepSlots = {}, keepSpend = {}, keepAfford = { state.afford = it })
            return true
        }

        /** A command about what the last answer showed (LLD 23 §11.3). It ends as a row in the review form; nothing saves by itself. */
        private suspend fun choiceCommand(text: String, ctx: ContextSnapshot): Boolean {
            val desk = choices?.takeIf { grouped?.activeAsk == null && state.openAsk == null } ?: return false
            val session = state.spend ?: return false
            val command = SpendChoiceCommand.parse(text) ?: return false
            val row = desk.row(command, session, ctx.categories, ctx.language, text) ?: return false
            AgentMetrics.record("lane.L1")
            begin(StepName.ROUTE, Where.PHONE, "SpendChoiceCommand.parse").finish("About what the last answer showed")
            state.openBatchId = desk.propose(row, text, state.openBatchId, this) ?: state.openBatchId
            return true
        }

        /** The answer when understanding can't be reached (offline, no uses, server trouble): only what code reads with confidence. */
        private suspend fun localSpending(input: PreparedInput, requestId: String, ctx: ContextSnapshot): Boolean {
            val spending = grouped?.takeIf { it.answersSpending() } ?: return false
            val parsed = FrameParser.parse(input)?.takeIf { it.confident } ?: return false
            begin(StepName.ROUTE, Where.PHONE, "FrameParser.parse").finish("Answered on this phone")
            spending.answer(
                spendTask(input, requestId, ctx, BehaviourRequest(parsed.frame), localOnly = true),
                this,
                keepSlots = {},
                keepSpend = { state.spend = it },
            )
            return true
        }

        private fun spendTask(input: PreparedInput, requestId: String, ctx: ContextSnapshot, spend: BehaviourRequest, localOnly: Boolean) =
            QuestionTask(
                SegmentFields.Question(SpendReply.PLAYBOOK), input, requestId, 0, state.lastWorkflow, ctx.identity, ctx.accountNames,
                ctx.profile, spend = spend, localOnly = localOnly,
            )

        private fun cloudStop(ctx: ContextSnapshot, agentId: String?): Stop? {
            when (val g = gate.canUse(FeatureKeys.CLOUD_ALLOWANCE)) {
                GateDecision.Allowed -> Unit
                is GateDecision.LimitReached -> if (agentId == null) return Stop.LimitReached(g.used, g.limit, g.resetsOn)
                else -> return Stop.Locked()
            }
            return when (ctx.cloud) {
                CloudReadiness.NEEDS_SIGN_IN -> Stop.NeedsSignIn
                CloudReadiness.NEEDS_NOTICE -> Stop.NeedsCloudNotice
                CloudReadiness.READY -> null
            }
        }

        private suspend fun remainingAfterAsk(checked: Checked, input: PreparedInput, group: GroupedQuestions, check: RunStep): Checked? {
            val outcome = AskResolver.classify(checked.segments.map { it.intent })
            when (outcome) {
                AskResolver.Outcome.ANSWER, AskResolver.Outcome.BOTH -> {
                    val reply = checked.segments.filter { it.intent == Intent.ANSWER_TO_ASK }.joinToString(" ") {
                        input.text.substring(input.words[it.words.first].start, input.words[it.words.last].end)
                    }
                    if (outcome == AskResolver.Outcome.ANSWER) check.finish("ask answered")
                    group.accept(reply, this)
                    if (outcome == AskResolver.Outcome.ANSWER) return null
                    if (group.activeAsk != null) group.park(this)
                }
                AskResolver.Outcome.UNCLEAR -> {
                    check.finish("unclear reply")
                    group.unclear(this)
                    return null
                }
                AskResolver.Outcome.NEW_REQUEST -> group.park(this)
            }
            val rest = checked.segments.filter { it.intent != Intent.ANSWER_TO_ASK && it.intent != Intent.UNCLEAR }
            return checked.copy(understanding = checked.understanding.copy(segments = rest))
        }

        private fun confidence(checked: Checked, segment: Segment): Int? {
            (segment.fields as? SegmentFields.Question)?.matchConfidence?.let { return it.permille }
            val i = checked.segments.indexOf(segment)
            return (checked.understanding.confidence["workflow[$i]"] ?: checked.understanding.confidence["intent[$i]"])?.permille
        }

        private suspend fun performPlan(checked: Checked, input: PreparedInput, requestId: String, ctx: ContextSnapshot, plan: List<Task>) {
            val segments = checked.segments.filter { it.fields is SegmentFields.Question }
            if (grouped == null || segments.isEmpty() || checked.flags.any { it.reason == FlagReason.NOT_ALLOWED }) {
                for (task in plan) perform(task, input, requestId, ctx)
                return
            }
            var answered = false
            for (task in plan) {
                if (task !is Task.Question && task != Task.CantAnswerYet) {
                    perform(task, input, requestId, ctx)
                } else if (!answered) {
                    answered = true
                    val q = QuestionTask(
                        segments.first().fields as SegmentFields.Question, input, requestId, 0, state.lastWorkflow,
                        ctx.identity, ctx.accountNames, ctx.profile, segments,
                        confidence = confidence(checked, segments.first()),
                        segmentConfidence = segments.mapIndexedNotNull { i, s -> confidence(checked, s)?.let { i to it } }.toMap(),
                    )
                    val batch = state.openBatchId
                    if (batch != null && plan.any { it is Task.Propose }) {
                        state.waiting = WaitingQuestion(q, batch, state.now())
                        emit(HarnessEvent.Waiting(batch))
                    } else {
                        answer(q)
                    }
                }
            }
        }

        private suspend fun understand(
            input: PreparedInput,
            requestId: String,
            ctx: ContextSnapshot,
        ): Understanding? {
            var cloudStep: Step? = null
            var stop: Stop? = null

            // The masked text joins the history only once the model has answered it: a call that failed and is asked again must not
            // leave the same turn in the history twice.
            var shapedText: String? = null
            val sink = object : CloudSink {
                override suspend fun shaped(
                    payload: String,
                    maskedText: String,
                    kept: Set<KeptItem>,
                    startMs: Long,
                    endMs: Long,
                ) {
                    val id = ++lastStep
                    emit(HarnessEvent.StepStarted(id, StepName.PRIVACY, Where.PHONE, "PrivacyFloor.shapeOutbound"))
                    emit(HarnessEvent.StepFinished(id, "${kept.size} kinds kept on this phone", endMs - startMs))
                    emit(HarnessEvent.Sent(payload))
                    emit(HarnessEvent.Kept(kept))
                    shapedText = maskedText
                    cloudStep = begin(StepName.UNDERSTAND, Where.CLOUD, "ai-converse route")
                }

                override suspend fun blocked(
                    leaks: List<String>,
                    startMs: Long,
                    endMs: Long,
                ) {
                    val id = ++lastStep
                    emit(HarnessEvent.StepStarted(id, StepName.PRIVACY, Where.PHONE, "OutboundLint.leaks"))
                    emit(HarnessEvent.StepFailed(id, "not sent: ${leaks.joinToString()}", endMs - startMs))
                    stop = Stop.PrivacyBlocked
                }

                override suspend fun stopped(s: Stop) {
                    stop = s
                }

                override suspend fun replied(text: String) = emit(HarnessEvent.CloudReply(text))

                override suspend fun retried(reason: String) {
                    cloudStep?.fail(reason)
                    emit(HarnessEvent.Retrying)
                    cloudStep = begin(StepName.UNDERSTAND, Where.CLOUD, "ai-converse route")
                }
            }
            val before = clock.millis()
            var routedLocal = false
            val call = CloudCall(requestId, state.turns, ctx.identity, ctx.accountNames, sink, meanings = ctx.meanings, localStep = {
                routedLocal = true
                cloudStep?.fail("Trying the phone model")
                cloudStep = null
                begin(StepName.UNDERSTAND, Where.PHONE, if (input.pendingAsk == null) "local.understand" else "local.understand · ask reply")
            })
            val result = understanders.forQuestion(call).understand(input)
            val step = cloudStep
            return when (result) {
                is PennyResult.Ok -> {
                    val u = result.value
                    shapedText?.let(state::addTurn)
                    val summary = u.segments.joinToString(" · ") { it.intent.stored }.ifEmpty { "nothing" }
                    if (step != null) {
                        step.finish(summary)
                    } else if (!routedLocal) {
                        // An adapter that never left the phone (the local model, part I; a fake in tests).
                        val id = ++lastStep
                        emit(HarnessEvent.StepStarted(id, StepName.UNDERSTAND, Where.PHONE, u.modelId))
                        emit(HarnessEvent.StepFinished(id, summary, clock.millis() - before))
                    }
                    u
                }
                is PennyResult.Err -> {
                    val s = stop ?: Stop.Failed(errorCode(result.error))
                    step?.fail(s.toString())
                    if (!(s.answerable() && localSpending(input, requestId, ctx))) emit(HarnessEvent.Stopped(s))
                    null
                }
            }
        }

        private suspend fun perform(
            task: Task,
            input: PreparedInput,
            requestId: String,
            ctx: ContextSnapshot,
        ) {
            when (task) {
                is Task.AnswerAsk -> answerAsk(task.fields, input)
                is Task.Propose -> propose(task.rows, input, requestId)
                is Task.Setup -> setup(task.rows, input)
                is Task.Question -> {
                    val q = QuestionTask(task.fields, input, requestId, 0, state.lastWorkflow, ctx.identity, ctx.accountNames, ctx.profile)
                    val batchId = state.openBatchId
                    if (task.waitsForForm && batchId != null) {
                        state.waiting = WaitingQuestion(q, batchId, state.now())
                        emit(HarnessEvent.Waiting(batchId))
                    } else {
                        answer(q)
                    }
                }
                Task.CantAnswerYet -> {
                    val chips = texts.suggestions(input.language).map { Chip(it, ChipAction.Say(it)) }
                    emit(HarnessEvent.Replied(texts.template(input.language, TemplateKind.CANT_ANSWER_YET), chips))
                }
                is Task.Later -> {
                    val key = keyFor(task.task.intent)
                    if (key != null && gate.canUse(key) != GateDecision.Allowed) return emit(HarnessEvent.Stopped(Stop.Locked(key)))
                    tasks.run(task.task, this, state)
                }
                is Task.Template -> emit(HarnessEvent.Replied(texts.template(input.language, task.kind)))
                is Task.Refuse -> {
                    val chips = texts.refuseChips(input.language, task.kind).map { Chip(it, ChipAction.Say(it)) }
                    emit(HarnessEvent.Replied(texts.refuse(input.language, task.kind), chips))
                }
            }
        }

        private suspend fun propose(
            rows: List<LogRow>,
            input: PreparedInput,
            requestId: String,
        ) {
            if (gate.canUse(FeatureKeys.CHAT_LOGGING) != GateDecision.Allowed) return emit(HarnessEvent.Stopped(Stop.Locked(FeatureKeys.CHAT_LOGGING)))
            val step = begin(StepName.PROPOSE, Where.PHONE, "ProposalIntake.propose")
            val into = state.openBatchId
            val ids = desk.propose(input.text, rows.map { it.proposal }, into)
            if (ids.isEmpty()) return step.fail("no rows")
            state.openBatchId = ids.last()
            emit(HarnessEvent.Proposed(ids, rows.size, joined = into != null && into in ids))
            step.finish("${rows.size} rows in the form · nothing saved yet")

            val batches = ids.mapNotNull { desk.batch(it) }
            state.queuedAsks = state.queuedAsks + rows.mapNotNull { row ->
                val ask = row.ask ?: return@mapNotNull null
                val batchId = batches.firstOrNull { b -> b.proposals.any { it.id == row.proposal.id } }?.id ?: return@mapNotNull null
                RowAsk(batchId, row.proposal.id, ask.template, row.item, row.candidates, requestId, input.language)
            }
            if (state.openAsk == null) askNext()
        }

        /** Setup rows go to the same form as logged ones (AI-U06); nothing is made until the person saves it. */
        private suspend fun setup(
            rows: List<Proposal>,
            input: PreparedInput,
        ) {
            if (gate.canUse(FeatureKeys.CHAT_SETUP) != GateDecision.Allowed) return emit(HarnessEvent.Stopped(Stop.Locked(FeatureKeys.CHAT_SETUP)))
            val step = begin(StepName.PROPOSE, Where.PHONE, "ProposalIntake.propose(setup)")
            val into = state.openBatchId
            val ids = desk.propose(input.text, rows, into)
            if (ids.isEmpty()) return step.fail("no rows")
            state.openBatchId = ids.last()
            emit(HarnessEvent.Proposed(ids, rows.size, joined = into != null && into in ids))
            step.finish("${rows.size} setup rows in the form · nothing made yet")
        }

        /** One open ask at a time (§9.2); the next row's ask starts when this one ends. */
        private suspend fun askNext() {
            val next = state.queuedAsks.firstOrNull() ?: return
            state.queuedAsks = state.queuedAsks.drop(1)
            val step = begin(StepName.ASK, Where.PHONE, "AskBack.card")
            emit(HarnessEvent.Asked(AskBack.card(next, texts)))
            state.openAsk = next.copy(asked = 1, at = state.now())
            step.finish(next.template.name)
        }

        private suspend fun answerAsk(
            f: SegmentFields.AnswerToAsk,
            input: PreparedInput,
        ) {
            val open = state.openAsk ?: return
            val amount = f.amountId?.let { id -> input.amounts.firstOrNull { it.id == id }?.value }
            settle(AskBack.resolve(f.reply, amount, open), open)
        }

        private suspend fun settle(
            outcome: AskBack.Outcome,
            open: RowAsk,
        ) {
            when (outcome) {
                is AskBack.Outcome.Filled -> {
                    val row = desk.batch(open.batchId)?.proposals?.firstOrNull { it.id == open.rowId } as? Proposal.Log
                    // Not a hand edit: an ask-back answer is a one-off fact, never learned (§13).
                    if (row != null) desk.update(open.batchId, row.copy(amount = outcome.amount))
                    state.openAsk = null
                    askNext()
                }
                AskBack.Outcome.NotPaid -> {
                    desk.remove(open.batchId, open.rowId)
                    state.openAsk = null
                    emit(HarnessEvent.Replied(texts.notPaid(open.language, open.item)))
                    askNext()
                }
                AskBack.Outcome.AskAgain -> {
                    val step = begin(StepName.ASK, Where.PHONE, "AskBack.card")
                    emit(HarnessEvent.Asked(AskBack.card(open, texts)))
                    state.openAsk = open.copy(asked = open.asked + 1, at = state.now())
                    step.finish("${open.template.name} · chips")
                }
                AskBack.Outcome.Parked -> {
                    state.openAsk = null
                    askNext()
                }
            }
        }

        suspend fun tapped(
            action: ChipAction,
            label: String,
        ) {
            when (action) {
                is ChipAction.AnswerOption -> if (grouped?.activeId == action.id && grouped.activeAsk?.text == action.question) {
                    grouped.resumeOption(action.value, this)
                }
                is ChipAction.Escalate -> grouped?.escalate(action.requestId, this)
                is ChipAction.Resume -> grouped?.resumeParked(action.requestId, this)
                is ChipAction.Paid -> state.openAsk?.let { settle(AskBack.Outcome.Filled(action.amount), it) }
                ChipAction.NotPaid -> state.openAsk?.let { settle(AskBack.Outcome.NotPaid, it) }
                is ChipAction.RunWorkflow -> runWorkflow(action.workflowId, label)
                is ChipAction.CheckAfford -> affordManual(action.form, label)
                is ChipAction.ConfirmLink -> choices?.let { desk ->
                    state.openBatchId = desk.proposeLink(action, label, state.openBatchId, this) ?: state.openBatchId
                }
                is ChipAction.RejectLink -> if (choices?.reject(action) == true) emit(HarnessEvent.Replied(action.reply))
                else -> Unit
            }
        }

        /** A suggestion chip: its workflow runs on the phone with no understanding step, so nothing leaves the phone unless it explains. */
        private suspend fun runWorkflow(
            workflowId: String,
            label: String,
        ) {
            val ctx = context.snapshot()
            ChatTopics.question(SegmentFields.Question(workflowId), ctx.categories, ctx.language)?.let { emit(HarnessEvent.Topic(it)) }
            val route = begin(StepName.ROUTE, Where.PHONE, "chip → $workflowId")
            val input = Preparer.prepare(
                PrepareRequest(text = label, language = ctx.language, today = ctx.today, categories = ctx.categories, accounts = ctx.accounts),
            )
            route.finish(workflowId)
            answer(
                QuestionTask(
                    SegmentFields.Question(workflowId),
                    input,
                    newRequestId(),
                    0,
                    state.lastWorkflow,
                    ctx.identity,
                    ctx.accountNames,
                    ctx.profile,
                ),
            )
        }

        /** The playbook needs an amount slot; a case already holds the amount, so it is passed on as the one candidate. */
        private val amountSlot = mapOf<String, SlotValue>("amount" to SlotValue.Id(CASE_AMOUNT))

        private fun PreparedInput.withAmount(minor: Long) = copy(amounts = listOf(AmountCandidate(CASE_AMOUNT, Money(minor), 0..0)))

        /** The sheet (AF17): the form becomes the same request the chat builds, answered by the same engine, with no model anywhere. */
        private suspend fun affordManual(
            form: AffordForm,
            label: String,
        ) {
            val ctx = context.snapshot()
            val case = ManualAfford.case(form, ctx.today) ?: return // the sheet only enables Check on a form that makes a case
            val route = begin(StepName.ROUTE, Where.PHONE, "sheet → ${AffordRouting.PLAYBOOK}")
            val input = prepared(label, ctx).withAmount(form.amountMinor)
            route.finish(AffordRouting.PLAYBOOK)
            AgentMetrics.record("afford.manual")
            answer(
                QuestionTask(
                    SegmentFields.Question(AffordRouting.PLAYBOOK, amountSlot),
                    input,
                    newRequestId(),
                    0,
                    state.lastWorkflow,
                    ctx.identity,
                    ctx.accountNames,
                    ctx.profile,
                    afford = case,
                    manual = true,
                ),
            )
        }

        /** The open ask ends without an answer: its row and any queued rows stay grey in the form, with no more questions (§9.2). */
        private fun parkAsks() {
            state.openAsk = null
            state.queuedAsks = emptyList()
        }

        suspend fun answerWaiting() {
            val w = state.waiting ?: return
            state.waiting = null
            val rows = desk.batch(w.batchId)?.takeIf { it.status == BatchStatus.OPEN }?.proposals?.size ?: 0
            if (rows > 0) emit(HarnessEvent.Replied(texts.waiting(w.task.input.language, rows)))
            answer(w.task.copy(waitingRows = rows))
        }

        /** The answerer runs the workflow and writes its own steps; the slots it used are kept for a follow-up (§8.11). */
        private suspend fun answer(q: QuestionTask) {
            if (grouped != null) {
                return grouped.answer(
                    q,
                    this,
                    keepSlots = { slots -> q.question.workflowId?.let { state.lastWorkflow = ConversationState.LastWorkflow(it, slots) } },
                    keepSpend = { state.spend = it },
                    keepAfford = { state.afford = it },
                )
            }
            val slots = questions.answer(q, this)
            q.question.workflowId?.let { state.lastWorkflow = ConversationState.LastWorkflow(it, slots) }
        }
    }

    /** Stops that only mean "the model can't be reached now". Privacy, sign-in, the notice and the lock are never worked around. */
    private fun Stop.answerable() = this == Stop.Offline ||
        this == Stop.Busy ||
        this == Stop.RateLimited ||
        this is Stop.LimitReached ||
        this == Stop.LocalUnavailable ||
        this is Stop.Failed

    private fun keyFor(intent: Intent): String? =
        when (intent) {
            Intent.SETUP -> FeatureKeys.CHAT_SETUP
            Intent.SETTING -> FeatureKeys.CHAT_SETTINGS
            Intent.LOG, Intent.EDIT, Intent.DELETE, Intent.UNDO -> FeatureKeys.CHAT_LOGGING
            else -> null
        }

    companion object {
        /** The "Things Penny knows about you" screen, as chat opens it. */
        const val MEMORY_SCREEN = "memory"

        private const val CASE_AMOUNT = "a1"
    }

    private fun Task.label(): String =
        when (this) {
            is Task.AnswerAsk -> "answer to ask"
            is Task.Propose -> "${rows.size} to the form"
            is Task.Setup -> "${rows.size} setup rows to the form"
            is Task.Question -> if (waitsForForm) "question after the form" else "question"
            Task.CantAnswerYet -> "no workflow"
            is Task.Later -> task.intent.stored
            is Task.Template -> kind.name.lowercase()
            is Task.Refuse -> "out of scope"
        }

    private fun errorCode(e: PennyError): String =
        when (e) {
            is PennyError.Unexpected -> e.code
            is PennyError.NotAllowed -> e.reason
            else -> e.messageKey
        }
}
