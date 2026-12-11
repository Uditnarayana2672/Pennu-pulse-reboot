package app.pennypulse.core.ai.loop

import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.core.ai.context.ContextBuilder
import app.pennypulse.core.ai.context.ContextInput
import app.pennypulse.core.ai.context.ModelTurn
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnBudget
import app.pennypulse.core.ai.context.TurnCodec
import app.pennypulse.core.ai.context.TurnToolCall
import app.pennypulse.core.ai.harness.Chip
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.core.ai.response.ResponseVoice
import app.pennypulse.core.ai.response.VoiceDraft
import app.pennypulse.core.ai.tools.ToolCard
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolDescriptor
import app.pennypulse.core.ai.tools.ToolResult
import app.pennypulse.core.ai.tools.Toolset
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.domain.chat.AnswerSection
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.result.getOrNull
import app.pennypulse.formats.VisualCodec
import java.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

fun interface AgentModel {
    suspend fun turn(requestId: String, body: JsonObject): String?
}

data class AgentRequest(
    val id: String,
    val context: ContextInput,
    val goals: List<LoopGoal>,
    val privacy: AgentPrivacy,
    val opening: List<LedgerStep> = emptyList(),
    val mayRevisePlan: Boolean = false,
    val mayAsk: Set<String> = TurnValidator.ASK_KINDS,
    val mayPropose: Map<String, ProposalFields> = emptyMap(),
    val intentTags: Set<String> = emptySet(),
    val template: String? = null,
    val owner: String? = null,
    /** A playbook's `maxExtraSteps`: reads the agent may add on top of the opening steps. Null leaves the plan's tool budget as it is. */
    val maxCalls: Int? = null,
    val topicChanged: () -> Boolean = { false },
    /** The answer made on the phone: shown as it is unless the model's polished text passes the guards (SB3). */
    val local: LocalAnswer? = null,
    /** Charts by goal id for a reply in sections. Kept beside the goals because goals go to the model and charts hold real names. */
    val goalVisuals: Map<String, String> = emptyMap(),
    /** The playbook this answer belongs to and its declared `answer.shape`, so the voice can pick the shape (LLD 24 §21.7). */
    val playbookId: String? = null,
    val shape: String? = null,
)

/** An answer complete without the model: its text (amounts as references), charts and chips (LLD 23 §8.5). */
data class LocalAnswer(val text: String, val visuals: List<String> = emptyList(), val chips: List<Chip> = emptyList())

sealed interface LoopOutcome {
    /**
     * [degraded] says why no written answer came (cloud, privacy, invalid, budget, needs_user_data, cannot_answer):
     * the text is then the template and the facts.
     */
    data class Reply(val text: String, val chips: List<Chip>, val visual: JsonObject? = null, val degraded: String? = null) : LoopOutcome
    data class Ask(val ask: TurnAction.Ask) : LoopOutcome
    data class Proposal(val proposal: TurnAction.Propose) : LoopOutcome
    data object Locked : LoopOutcome
}

/** Executes one message. Playbook and lane selection supply the request; all actions here are reads. */
class AgentLoop(
    private val catalog: ToolCatalog,
    private val selector: ToolsetSelector,
    private val builder: ContextBuilder,
    private val model: AgentModel,
    private val store: LedgerStore,
    private val lock: AppLockState,
    private val clock: Clock,
    private val limits: (String) -> LoopLimits,
    private val isWrite: (String) -> Boolean,
    private val profileIncome: suspend () -> Money?,
    private val voice: ResponseVoice = ResponseVoice.OFF,
) {
    private val locks = Array(32) { Mutex() }

    /** The unfinished or finished checkpoint of one message, read without clearing any other. */
    internal suspend fun find(messageId: String, owner: String?): Checkpoint? = store.find(messageId, owner)

    internal suspend fun recover(messageId: String, owner: String?, liveMessages: Set<String>) = store.forMessage(messageId, owner, liveMessages)

    internal suspend fun previousResult(id: String, owner: String?, live: Set<String>, privacy: AgentPrivacy): ToolResult? {
        val saved = store.load(id)?.takeIf { it.owner == owner && it.messageId in live && it.finished != null } ?: return null
        val latest = saved.latest ?: return null
        privacy.restore(saved.bindings)
        return ToolResult(
            (latest.getValue("id") as JsonPrimitive).content,
            (latest.getValue("facts") as JsonArray).map { (it as JsonPrimitive).content },
            latest.getValue("data").jsonObject,
            emptyMap(),
        )
    }

    suspend fun run(request: AgentRequest, trace: RunTrace, askReply: String? = null, reopen: Boolean = false): LoopOutcome =
        locks[request.id.hashCode().ushr(1) % locks.size].withLock {
            if (lock.isLocked() || request.context.question.locked) return@withLock LoopOutcome.Locked
            val saved = store.load(request.id)
            if (reopen && saved?.finished != null && saved.owner == request.owner) {
                request.privacy.restore(saved.bindings)
                val prior = saved.ledger.plan.filter { it.status == "done" }
                Session(request.copy(opening = prior), trace, null).run(null)
            } else {
                Session(request, trace, saved).run(askReply)
            }
        }

    private inner class Session(private val req: AgentRequest, private val trace: RunTrace, private val saved: Checkpoint?) {
        private val context = req.context
        private val privacy = req.privacy
        private val validator = TurnValidator(context, privacy)
        private val cloudSegments = req.goals.filter { it.simple == null && it.localResult == null }.map { it.segment }.distinct()
        private val deferred = req.goals.filter { it.simple == null && it.localResult == null && it.segment in cloudSegments.drop(3) }
        private val base = limits(context.user.plan).let { l -> req.maxCalls?.let { l.copy(tools = minOf(l.tools, it)) } ?: l }
        private val extra = (cloudSegments.size.coerceAtMost(3) - 1).coerceAtLeast(0)
        private val ledger = saved?.ledger ?: TaskLedger(
            (req.goals - deferred.toSet()).toMutableList(),
            req.opening.toMutableList(),
            base.copy(turns = base.turns + extra, tools = base.tools + extra),
        )
        private var deadline = saved?.deadline ?: (clock.millis() + base.seconds * 1000L)
        private var latest = saved?.latest?.let {
            ToolResult(
                it.getValue("id").let { id -> (id as JsonPrimitive).content },
                (it.getValue("facts") as JsonArray).map { fact -> (fact as JsonPrimitive).content },
                it.getValue("data").jsonObject,
                emptyMap(),
            )
        } ?: context.latest
        private var failures = saved?.failures ?: 0
        private var offered = emptyList<ToolDescriptor>()

        suspend fun run(reply: String?): LoopOutcome {
            saved?.let { privacy.restore(it.bindings) }
            saved?.finished?.let { return terminal(it) }
            saved?.waiting?.let { pending ->
                if (reply == null) return terminal(pending)
                ledger.open.removeLastOrNull()
                val ask = TurnCodec.decode(pending).getOrNull()?.action as? TurnAction.Ask
                val parsed = Preparer.prepare(
                    PrepareRequest(reply, context.question.language, context.question.today),
                )
                privacy.findPeople(reply, context.question.categories.map { it.name })
                val value = if (ask?.kind in setOf("income_amount", "unlogged_spend") && parsed.amounts.size == 1) {
                    privacy.ref("ask.${ledger.asks}.amount", parsed.amounts.single().value, core = true)
                } else {
                    privacy.maskAnswer(privacy.maskQuestion(parsed))
                }
                ledger.feedback = "User answered: $value"
                deadline = clock.millis() + base.seconds * 1000L
                checkpoint()
            }
            if (saved == null) {
                privacy.findPeople(context.question.text, context.question.categories.map { it.name })
                ledger.covered += ledger.goals.filter { it.localResult != null }.map { it.id }
                for (goal in ledger.goals) {
                    val call = goal.simple ?: continue
                    val allowed = selector.select(false, extraTools = setOf(call.id)).offered
                    if (validator.allowed(call, allowed)) {
                        reads(listOf(call), charge = false)
                        if (ledger.plan.any { it.call == call && it.status == "done" }) ledger.covered += goal.id
                    }
                }
                checkpoint()
            }
            if (ledger.goals.all { it.id in ledger.covered }) return finish("local")
            while (ledger.turn < ledger.budget.turns && clock.millis() < deadline) {
                val outcome = withTimeoutOrNull((deadline - clock.millis()).coerceAtLeast(1)) { next() to true } ?: break
                outcome.first?.let { return it }
            }
            return finish(if (req.topicChanged()) "topic_change" else "budget")
        }

        private suspend fun next(): LoopOutcome? {
            if (lock.isLocked()) return LoopOutcome.Locked
            if (ledger.turn + 1 == ledger.budget.turns) AgentMetrics.record("turn_limit_reached")
            if (req.topicChanged()) return finish("topic_change")
            val final = ledger.coverageRewrite || ledger.turn + 1 == ledger.budget.turns
            val selection = selector.select(false, if (ledger.switched) null else context.offered.map { it.id }.toSet(), req.intentTags)
            val expanded = ledger.expanded?.let { selector.expand(selection, Toolset.valueOf(it), false) } ?: selection
            val available = expanded.offered.takeIf { !final && ledger.calls < ledger.budget.tools }.orEmpty()
            val turnInput = context.copy(
                lane = if (ledger.switched) AgentLane.L3 else context.lane,
                playbook = context.playbook.takeUnless { ledger.switched },
                offered = available,
                ledger = ledgerContext(final),
                latest = latest,
                includeToolIds = true,
                budget = TurnBudget(ledger.turn + 1, ledger.budget.turns, ledger.budget.tools - ledger.calls, ledger.budget.asks - ledger.asks, final),
            )
            val encoded = builder.build(turnInput, privacy).getOrNull()?.let(TurnCodec::encode)?.getOrNull() ?: return finish("privacy")
            val cards = encoded.getValue("layers").jsonObject.getValue("C2").jsonObject.getValue("cards") as JsonArray
            offered = available.filter { JsonPrimitive(ToolCard.render(it)) in cards }
            val step = trace.begin(StepName.RUN, Where.CLOUD, "agent_turn ${ledger.turn + 1}")
            if (lock.isLocked()) {
                step.fail("locked")
                return LoopOutcome.Locked
            }
            trace.emit(HarnessEvent.Sent(encoded.toString()))
            AgentMetrics.record("turn")
            val raw = model.turn(req.id, encoded)
            if (lock.isLocked()) {
                step.fail("locked")
                return LoopOutcome.Locked
            }
            if (req.topicChanged()) {
                step.finish("Topic changed")
                return finish("topic_change")
            }
            if (raw == null) {
                step.fail("cloud unavailable")
                return finish("cloud")
            }
            val turn = TurnCodec.decode(raw).getOrNull()
            val error = if (turn == null) "Invalid turn JSON" else invalid(turn.action, final, encoded)
            if (error != null) {
                step.fail(error)
                ledger.feedback = error
                if (++failures >= 2) return finish("invalid")
                trace.emit(HarnessEvent.Retrying)
                checkpoint()
                return null
            }
            requireNotNull(turn)
            failures = 0
            ledger.turn++
            ledger.feedback = ""
            step.finish(turn.action.javaClass.simpleName)
            validator.note(turn.note)?.let { trace.emit(HarnessEvent.Reasoning(it)) }
            revise(turn)
            val outcome = act(turn.action, raw, final)
            if (outcome == null) checkpoint()
            return outcome
        }

        private fun ledgerContext(final: Boolean) = buildJsonObject {
            ledger.wire().forEach { (key, value) -> put(key, value) }
            put("may_revise_plan", !final && (req.mayRevisePlan || ledger.switched) && ledger.revisions < ledger.budget.revisions)
            val askKinds = req.mayAsk.takeIf { !final && ledger.asks < ledger.budget.asks }.orEmpty()
            put("may_ask", JsonArray(askKinds.sorted().map(::JsonPrimitive)))
            val proposals = req.mayPropose.filterKeys(isWrite).takeUnless { final || ledger.switched }.orEmpty()
            put(
                "may_propose",
                JsonObject(
                    proposals.mapValues { (_, fields) ->
                        buildJsonObject {
                            put("args", JsonArray(fields.keys.sorted().map(::JsonPrimitive)))
                            put("money_refs", JsonArray(fields.money.sorted().map(::JsonPrimitive)))
                        }
                    },
                ),
            )
        }

        private fun allowedCall(call: TurnToolCall) =
            validator.allowed(call, offered) && (call.goal == null || ledger.goals.any { it.id == call.goal })

        /** The number and ref checks, then the claim guard (LLD 23 §5.10): one rewrite with the reason, then the engine's facts. */
        private fun invalidAnswer(action: TurnAction.Answer, body: JsonObject): String? {
            if (!validator.answer(action, ledger, body)) return "Rewrite using known goal ids and supplied money refs"
            if (req.local?.let { validator.keepsFacts(it.text, action) } == false) {
                AgentMetrics.record("facts_rewrite")
                return "Keep every money ref, placeholder and number of the findings, each once and in the same order. Add and drop none."
            }
            val words = validator.claimViolations(action)
            if (words.isEmpty()) return null
            AgentMetrics.record("claim_rewrite")
            return "Rewrite without wording the findings don't allow: ${words.joinToString()}. Use only what the facts say."
        }

        private fun invalid(action: TurnAction, final: Boolean, body: JsonObject): String? = when {
            final && action !is TurnAction.Answer -> "Final turn: answer from the completed steps"
            action is TurnAction.Tools &&
                (
                    !action.calls.all(::allowedCall) ||
                        action.calls.distinct().count { call -> ledger.plan.none { it.call == call && it.status == "done" } } >
                        ledger.budget.tools - ledger.calls
                    ) ->
                "Choose valid arguments and ids from the offered cards within budget"
            action is TurnAction.Answer -> invalidAnswer(action, body)
            action is TurnAction.Ask &&
                (
                    action.kind !in TurnValidator.ASK_KINDS ||
                        action.kind !in req.mayAsk ||
                        action.options.size !in 2..4 ||
                        action.options.distinctBy { it.value }.size != action.options.size
                    ) -> "Choose an allowed ask kind and two to four distinct options"
            action is TurnAction.Propose &&
                (
                    ledger.switched ||
                        !isWrite(
                            action.action,
                        ) ||
                        !validator.proposal(action, req.mayPropose[action.action])
                    ) -> "Proposal dropped: invalid action or arguments"
            action is TurnAction.Stop && action.reason !in setOf("wrong_playbook", "needs_user_data", "cannot_answer") -> "Unknown stop reason"
            action is TurnAction.Expand &&
                (
                    ledger.expanded != null ||
                        Toolset.entries.none {
                            it.name.equals(action.toolset, true) && it != Toolset.SETTINGS
                        }
                    ) -> "Expansion unavailable"
            else -> null
        }

        private suspend fun revise(turn: ModelTurn) {
            if (ledger.turn == 1 && turn.goals.size == ledger.goals.size) {
                turn.goals.forEachIndexed { index, text ->
                    if (ledger.goals[index].id !in ledger.covered) {
                        ledger.goals[index] = ledger.goals[index].copy(text = text)
                    }
                }
            }
            val update = turn.planUpdate ?: return
            if ((req.mayRevisePlan || ledger.switched) && ledger.revise(update) { validator.allowed(TurnToolCall(it.tool, it.args), offered) }) {
                AgentMetrics.record("plan_revision")
                val changes =
                    update.skip.map { "skipped ${it.id}: ${it.why}" } + update.replace.map { "replaced ${it.id} with ${it.step.tool}" } +
                        update.add.map { "added ${it.tool}" }
                trace.emit(HarnessEvent.Reasoning("Changed plan: ${changes.joinToString()}", onPhone = true))
            } else if (ledger.revisions >= ledger.budget.revisions) {
                trace.emit(HarnessEvent.Reasoning("Plan change limit reached", onPhone = true))
            }
        }

        private suspend fun act(action: TurnAction, raw: String, final: Boolean): LoopOutcome? {
            when (action) {
                is TurnAction.Tools -> reads(action.calls)
                is TurnAction.Answer -> {
                    // The final draft must itself cover the goals. Earlier drafts were never shown.
                    ledger.covered.retainAll(ledger.goals.filter { it.simple != null || it.localResult != null }.map { it.id }.toSet())
                    ledger.covered += action.covers
                    val missing = missing()
                    if (final || missing.isEmpty()) return finish(raw)
                    ledger.coverageRewrite = true
                    ledger.feedback = "${missing.joinToString { it.id }} not covered: cover it or explain why"
                }
                is TurnAction.Stop -> {
                    if (action.reason != "wrong_playbook" || ledger.switched || context.lane == AgentLane.L3) return finish(action.reason)
                    AgentMetrics.record("fallback.wrong_playbook")
                    ledger.switched = true
                    ledger.expanded = null
                    ledger.feedback = "Switched to open loop: ${action.goal.orEmpty()}"
                    trace.emit(HarnessEvent.Reasoning("Changed plan: investigating without the playbook", onPhone = true))
                }
                is TurnAction.Expand -> {
                    val set = Toolset.valueOf(action.toolset.uppercase())
                    val selection = selector.select(false, offered.map { it.id }.toSet())
                    if (selector.expand(selection, set, false).expanded) {
                        ledger.expanded = set.name
                    } else {
                        ledger.feedback = "No additional allowed reads in this toolset"
                    }
                }
                is TurnAction.Propose -> return finish(raw)
                is TurnAction.Ask -> {
                    val fact = validator.lookup(action.kind, if (action.kind == "income_amount") profileIncome() else null)
                    if (fact != null) {
                        AgentMetrics.record("ask_avoided")
                        ledger.append(TurnToolCall(action.kind, JsonObject(emptyMap()))).let { step ->
                            ledger.change(step.id) { it.copy(status = "done", result = privacy.mask(fact)) }
                        }
                        ledger.feedback = "answered from your data"
                        trace.emit(HarnessEvent.Reasoning("Found it in your data", onPhone = true))
                    } else if (ledger.asks < ledger.budget.asks) {
                        AgentMetrics.record("ask")
                        ledger.asks++
                        ledger.open += action.text
                        checkpoint(waiting = raw)
                        return LoopOutcome.Ask(action)
                    } else {
                        ledger.feedback = "Ask budget exhausted; answer with available facts"
                    }
                }
            }
            return null
        }

        private suspend fun reads(calls: List<TurnToolCall>, charge: Boolean = true) {
            val work = calls.distinct().mapNotNull { call ->
                val existing = ledger.plan.firstOrNull { it.call == call && it.status == "done" }
                if (existing != null) {
                    ledger.feedback += " Reuse ${existing.id}."
                    null
                } else {
                    ledger.plan.firstOrNull { it.call == call && it.status == "pending" } ?: ledger.append(call)
                }
            }
            if (work.isNotEmpty()) AgentMetrics.record("tool_calls", work.size)
            if (charge) ledger.calls += work.size
            val input = privacy.toolInput(context.question)
            val steps = work.map { step ->
                if (ledger.goals.size > 1) trace.emit(HarnessEvent.Goal(req.goals.find { it.id == step.call.goal }?.text))
                trace.begin(StepName.RUN, Where.PHONE, step.call.id)
            }
            trace.emit(HarnessEvent.Goal(null))
            val results = coroutineScope {
                work.map { step ->
                    async {
                        catalog.run(step.call.id, step.id, privacy.localArgs(step.call.args), input, lock.isLocked())
                    }
                }.awaitAll()
            }
            results.forEachIndexed { index, result ->
                val step = work[index]
                val value = result.getOrNull()
                val fact = value?.facts?.joinToString(" ") ?: "Could not check ${step.call.id}"
                val empty = value?.facts?.firstOrNull() == catalog.find(step.call.id)?.returns?.empty
                if (value != null) {
                    privacy.include(value)
                    latest = value
                    steps[index].finish(fact)
                } else {
                    steps[index].fail(fact)
                }
                ledger.change(step.id) {
                    it.copy(
                        status = if (value == null) {
                            "failed"
                        } else if (empty) {
                            "empty"
                        } else {
                            "done"
                        },
                        result = fact,
                    )
                }
                if (result is PennyResult.Err) ledger.feedback = "Check the offered arguments before retrying ${step.call.id}"
            }
            val batch = results.mapNotNull { it.getOrNull() }
            if (batch.size > 1) {
                val combined = buildJsonObject { put("results", JsonArray(batch.map(ToolResult::modelPayload))) }
                latest = ToolResult(batch.last().id, batch.flatMap { it.facts }, combined, emptyMap())
            }
        }

        private fun missing() = ledger.goals.filter { it.id !in ledger.covered }

        private suspend fun checkpoint(waiting: String? = null, finished: String? = null) {
            val state = Checkpoint(
                ledger, privacy.save(), latest?.modelPayload(), deadline, waiting, finished, failures,
                context.currentMessageId, req.owner, deferred, context.offered.map { it.id }.toSet(), context.playbook,
            )
            store.save(req.id, state)
        }

        private suspend fun finish(value: String): LoopOutcome {
            if (lock.isLocked()) return LoopOutcome.Locked
            if (value in setOf("budget", "privacy", "cloud", "invalid", "cannot_answer", "needs_user_data")) {
                AgentMetrics.record("fallback.$value")
                if (value == "budget") AgentMetrics.record("budget_hit")
            }
            checkpoint(finished = value)
            return terminal(value)
        }

        private fun sections(answer: TurnAction.Answer?): List<AnswerSection> {
            if (ledger.goals.size <= 1) return emptyList()
            if (answer != null && answer.sections.isEmpty() && answer.covers.size > 1) return emptyList()
            return ledger.goals.map { goal ->
                val part = answer?.sections?.find { it.goal == goal.id }
                val sole = answer?.takeIf { it.covers.singleOrNull() == goal.id }
                val title = req.goals.find { it.id == goal.id }?.text ?: goal.text
                // SB3: a goal whose read succeeded keeps that read's facts; the bare line is only for a goal nothing answered.
                val line = goal.localResult ?: part?.text ?: sole?.text ?: factsFor(goal) ?: COULD_NOT_FINISH
                val visual = req.goalVisuals[goal.id] ?: (part?.visual ?: sole?.visual)?.toString()?.takeIf { VisualCodec.decode(it) != null }
                AnswerSection(
                    title,
                    styled(privacy.fill(line).text, modelWritten = true),
                    visual,
                    (part?.followups ?: sole?.followups).orEmpty().map {
                        privacy.fill(it).text
                    },
                )
            }
        }

        private fun factsFor(goal: LoopGoal): String? = ledger.plan
            .filter { it.status == "done" && (it.call.goal == goal.id || it.call == goal.simple) }
            .joinToString("\n") { it.result }.takeIf(String::isNotBlank)

        private suspend fun terminal(value: String): LoopOutcome {
            val action = TurnCodec.decode(value).getOrNull()?.action
            if (action is TurnAction.Ask) return LoopOutcome.Ask(action)
            if (action is TurnAction.Propose) return LoopOutcome.Proposal(action)
            if (value == "topic_change") {
                val line = "Stopped checking the previous question."
                trace.emit(HarnessEvent.Replied(line))
                return LoopOutcome.Reply(line, emptyList(), degraded = value)
            }
            val answer = action as? TurnAction.Answer
            req.local?.let { return localReply(it, answer, value) }
            if (value == "cloud") trace.emit(HarnessEvent.RetryDraft(context.question.text))
            if (value == "budget") trace.emit(HarnessEvent.Reasoning("Stopped after ${ledger.plan.size} steps", onPhone = true))
            val facts = ledger.plan.filter { it.status == "done" }.joinToString("\n") { it.result }
            // Anything found on the phone (a local result, the template, a successful read) is the answer; never replace it with "couldn't".
            val found = facts.isNotBlank() || !req.template.isNullOrBlank() || ledger.goals.any { it.localResult != null }
            val text = buildList {
                ledger.goals.mapNotNull { it.localResult }.forEach(::add)
                if (answer != null) {
                    add(answer.text)
                } else {
                    req.template?.takeIf(String::isNotBlank)?.let(::add)
                    facts.takeIf { it.isNotBlank() && it != req.template }?.let(::add)
                    when (value) {
                        "cloud" -> add("Penny’s explanation is unavailable right now.")
                        "needs_user_data" -> add("Set a budget first.")
                        "local" -> Unit
                        "budget" -> if (!found) add(COULD_NOT_FINISH)
                        else -> if (!found) add("I can’t answer that yet.")
                    }
                }
                missing().takeIf { it.isNotEmpty() }?.let { add("Couldn’t cover: ${it.joinToString { goal -> goal.text }}") }
                ledger.plan.filter { it.status in setOf("failed", "empty") }.forEach { add(it.result) }
            }.joinToString("\n")
            val chips = nextSteps(value) + deferred.distinctBy { it.segment }.map { Chip("Ask now · ${it.text}", ChipAction.Say(it.text)) } +
                missing().map { Chip("Ask this next · ${it.text}", ChipAction.Say(it.text)) } +
                answer?.followups.orEmpty().map { Chip(privacy.fill(it).text, ChipAction.Say(privacy.fill(it).text)) }
            val filled = styled(privacy.fill(text).text, modelWritten = answer != null)
            val visuals = answer?.visual?.toString()?.takeIf { VisualCodec.decode(it) != null }
            val sections = sections(answer)
            val display = if (sections.isEmpty()) filled else sections.joinToString("\n\n") { "${it.title}\n${it.text}" }
            trace.emit(HarnessEvent.Replied(display, chips, listOfNotNull(visuals), sections = sections))
            return LoopOutcome.Reply(filled, chips, answer?.visual, degraded = value.takeIf { answer == null && it != "local" })
        }

        /** LLD 24 §21 (AF-C13): the one place every loop answer passes before it is shown. */
        private fun styled(
            text: String,
            modelWritten: Boolean,
        ): String = voice.finish(
            VoiceDraft(
                text,
                modelWritten,
                req.playbookId,
                req.shape,
                simpleRead =
                req.playbookId == null && req.local == null && ledger.goals.all { it.simple != null },
                language = context.question.language.stored,
            ),
        )

        private fun nextSteps(value: String): List<Chip> = when (value) {
            "needs_user_data" -> listOf(Chip("Open budgets", ChipAction.Open("budget")))
            "cannot_answer", "invalid" -> context.question.workflows.take(2).map { Chip(it.examples.firstOrNull() ?: it.id, ChipAction.RunWorkflow(it.id)) }
            else -> emptyList()
        }

        /**
         * SB3 and §8.2: the engine's answer stands unless the model's text passed the number and claim guards. Its chart and chips
         * are the phone's either way, and "couldn't finish" is never said.
         */
        private suspend fun localReply(local: LocalAnswer, answer: TurnAction.Answer?, value: String): LoopOutcome {
            if (answer == null) AgentMetrics.record("answer.local_only")
            val text = styled(privacy.fill(answer?.text ?: local.text).text, modelWritten = answer != null)
            val chips = local.chips + deferred.distinctBy { it.segment }.map { Chip("Ask now · ${it.text}", ChipAction.Say(it.text)) }
            trace.emit(HarnessEvent.Replied(text, chips, local.visuals))
            return LoopOutcome.Reply(text, chips, degraded = value.takeIf { answer == null && it != "local" })
        }
    }
}

private const val COULD_NOT_FINISH = "I couldn’t finish checking this."
