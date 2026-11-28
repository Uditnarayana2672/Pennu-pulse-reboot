package app.pennypulse.feature.chat

import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.core.ai.memory.AdviceBook
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryStatus
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.ProposalBatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the chat needs of Penny's memory. Null in builds and tests without it. */
class ChatMemory(val store: MemoryStore, val learned: LearnedPreferences, val advice: AdviceBook, val choices: SpendChoiceStore? = null)

/** A goal waiting for "Keep this goal?". */
data class GoalAsk(val id: String, val text: String)

/** What the thread shows about memory: the one-time line, the goal card, and the "forget everything" confirm. */
data class MemoryNotices(
    val remembered: Int = 0,
    val goal: GoalAsk? = null,
    /** Set while "forget everything about me" waits for its yes; the line Penny says after it. */
    val forgetAll: String? = null,
)

/**
 * Memory as the chat shows it (LLD 22 §11.3, layouts design/p16b H and I). Both notices appear at the start of a chat, once: what was
 * learned since last time, and at most one goal, which is asked this one time only.
 */
class ChatMemoryModel internal constructor(
    private val memory: ChatMemory?,
    private val chat: ChatStore,
    private val sessions: ChatSessions,
    manager: ChatSessionManager,
    private val forms: ProposalService,
    private val scope: CoroutineScope,
) {
    private val shown = MutableStateFlow(MemoryNotices())
    val notices: StateFlow<MemoryNotices> = shown.asStateFlow()

    /** The proposals that are a playbook's advice, by their form. A form can only be saved in the chat session that made it. */
    private val advised = mutableMapOf<String, String>()

    init {
        val store = memory?.store
        if (store != null) {
            scope.launch {
                var seen = manager.switches.value
                combine(store.observeLines(), sessions.currentId, manager.switches, ::Triple).collect { (lines, current, switch) ->
                    if (switch != seen) {
                        seen = switch
                        advised.clear()
                        shown.value = MemoryNotices()
                    }
                    // Only a chat nothing has been said in yet is "the next session start".
                    if (current == null) atTheStart(store, lines)
                    shown.update { n -> n.copy(goal = n.goal?.takeIf { g -> lines.any { it.id == g.id && it.status == MemoryStatus.PROPOSED } }) }
                }
            }
        }
    }

    private suspend fun atTheStart(store: MemoryStore, lines: List<MemoryLine>) {
        val fresh = lines.filter { it.status == MemoryStatus.ACTIVE && it.announcedAt == null }.map { it.id }
        val proposed = lines.filter { it.status == MemoryStatus.PROPOSED }
        val asking = shown.value.goal
        val next = if (asking == null) proposed.lastOrNull { it.announcedAt == null } else null
        if (next != null) shown.update { it.copy(goal = GoalAsk(next.id, next.text)) }
        if (fresh.isNotEmpty()) shown.update { it.copy(remembered = it.remembered + fresh.size) }
        // Asked once: a goal shown before and left unanswered is not kept.
        val open = shown.value.goal?.id
        proposed.filter { it.announcedAt != null && it.id != open }.forEach { store.remove(it.id) }
        store.markAnnounced(fresh + listOfNotNull(next?.id))
    }

    fun keepGoal() {
        val goal = shown.value.goal ?: return
        shown.update { it.copy(goal = null) }
        scope.launch { memory?.store?.keep(goal.id) }
    }

    fun dropGoal() {
        val goal = shown.value.goal ?: return
        shown.update { it.copy(goal = null) }
        scope.launch { memory?.store?.remove(goal.id) }
    }

    /** "See" was tapped: the line has done its job. */
    fun seen() = shown.update { it.copy(remembered = 0) }

    fun askForgetAll(done: String) = shown.update { it.copy(forgetAll = done) }

    fun keepEverything() = shown.update { it.copy(forgetAll = null) }

    /** The yes of "forget everything about me" (AL-33): memory, the advice log, the learned words and the spending choices. */
    fun forgetEverything() {
        val done = shown.value.forgetAll ?: return
        keepEverything()
        scope.launch {
            memory?.store?.clear()
            memory?.learned?.clear()
            memory?.choices?.clear()
            chat.append(ChatRole.ASSISTANT, done)
        }
    }

    fun advisedBy(batchIds: List<String>, playbookId: String) = batchIds.forEach { advised[it] = playbookId }

    /** A form was saved: if it was Penny's advice, the advice log gets it. [batch] is as it was just before saving. */
    suspend fun saved(batch: ProposalBatch, categories: Map<String, String>) {
        val playbook = advised.remove(batch.id) ?: return
        // The form as it was saved: what the person typed over the proposal counts.
        val now = forms.observe(batch.id).first() ?: batch
        memory?.advice?.accepted(now, playbook, categories)
    }
}
