package app.pennypulse.core.ai.harness

import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.domain.chat.ChatRules
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.ChatStore
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A chat left unfinished when the process died. */
sealed interface LeftOver {
    data object Nothing : LeftOver

    /** A question was still being answered and has time left: that chat is reopened and finishes it (P16b Phase 0 Q5-b). */
    data object Running : LeftOver

    /** Penny had asked [question]; it expires (LLD 22 §10.5). */
    data class Asked(val question: String) : LeftOver
}

/** A reopened chat: [afterMessageId] is its last old message, under which the thread says the numbers are today's. */
data class ResumedChat(val sessionId: String, val afterMessageId: String)

/**
 * When a chat session starts and ends (LLD 22 §10.1). A cold start needs no code: a new process has no current chat. A voice
 * question (part J) calls [newChat]; a voice log stays in the Speak overlay and never comes here. Whoever writes a message and runs
 * it does so inside [inSession], so a session never changes between a question and its answer.
 */
class ChatSessionManager(
    private val harness: Harness,
    private val chats: ChatStore,
    private val sessions: ChatSessions,
    private val forms: ProposalService,
    private val clock: Clock,
    /** Told when a chat has ended, so Penny can learn from it in the background. Never waited for. */
    private val onChatEnded: () -> Unit = {},
    /** Told after each exchange in a chat, so a long one can be summarised in the background. Never waited for. */
    private val onExchange: (String) -> Unit = {},
) {
    private val lock = Mutex()
    private var started = false
    private var backgroundedAt: Instant? = null

    /** The chat the harness's memory belongs to. */
    private var remembered: String? = null

    private val switchCount = MutableStateFlow(0)

    /** Grows every time the chat on screen is replaced; whatever the screen keeps in memory for a chat is dropped then. */
    val switches: StateFlow<Int> = switchCount.asStateFlow()

    private val resumedChat = MutableStateFlow<ResumedChat?>(null)
    val resumed: StateFlow<ResumedChat?> = resumedChat.asStateFlow()

    suspend fun <T> inSession(block: suspend () -> T): T = lock.withLock {
        forgetRemovedChat()
        try {
            block()
        } finally {
            remembered = sessions.currentId.value
            remembered?.let(onExchange)
        }
    }

    /**
     * "Delete all chats" and the 2-month rule remove a chat from outside this class. What the harness still holds of it, its last
     * turns included, must never go with a later message.
     */
    private suspend fun forgetRemovedChat() {
        val gone = remembered ?: return
        if (sessions.currentId.value == gone) return
        remembered = null
        harness.newSession()
        changed()
    }

    /**
     * Once per process, before anything resumes: reopens the newest chat when a question in it can still finish, notes a question
     * Penny had asked as expired, and marks every other chat as ended.
     */
    suspend fun start() = lock.withLock {
        if (started) return@withLock
        started = true
        val last = if (sessions.currentId.value == null) sessions.latest() else null
        if (last != null) {
            when (val left = harness.leftOver(sessions.messages(last.id))) {
                LeftOver.Running -> sessions.open(last.id)
                is LeftOver.Asked -> noteExpiredAsk(last.id, left.question)
                LeftOver.Nothing -> Unit
            }
        }
        sessions.endStale()
        // Also what ended when the process died, or could not be reflected on last time (AL-37).
        onChatEnded()
    }

    fun onBackground() {
        backgroundedAt = clock.instant()
    }

    /** Whether coming back to the front now needs a new chat. Asked once per return. */
    fun onForeground(): Boolean {
        val since = backgroundedAt ?: return false
        backgroundedAt = null
        return Duration.between(since, clock.instant()) >= ChatRules.NEW_SESSION_AFTER_BACKGROUND
    }

    /** "New chat", or back after 30 minutes. */
    suspend fun newChat() = lock.withLock { end() }

    /** A chat opened from history. The current one stays as it is when it is the one tapped. */
    suspend fun resume(id: String) = lock.withLock {
        if (sessions.currentId.value == id) return@withLock
        end()
        if (!sessions.open(id)) return@withLock
        remembered = id
        val messages = sessions.messages(id)
        messages.mapNotNull { it.proposalBatchId }.distinct().forEach { forms.expire(it) }
        harness.restoreSession(messages)
        resumedChat.value = messages.lastOrNull()?.let { ResumedChat(id, it.id) }
    }

    /** Deletes a chat and whatever it had waiting to be saved. */
    suspend fun delete(id: String) = lock.withLock {
        val unsaved = sessions.messages(id).mapNotNull { it.proposalBatchId }.distinct()
        if (sessions.currentId.value == id) {
            harness.newSession()
            remembered = null
            changed()
        }
        sessions.delete(id)
        unsaved.forEach { forms.expire(it) }
    }

    private suspend fun end() {
        val id = sessions.currentId.value
        val asked = harness.pendingQuestion
        if (id != null && asked != null) noteExpiredAsk(id, asked)
        harness.newSession()
        chats.startNew()
        remembered = null
        changed()
        if (id != null) onChatEnded()
    }

    private suspend fun noteExpiredAsk(id: String, question: String) {
        val note = "${ChatRules.ASK_EXPIRED}|$question"
        if (sessions.messages(id).none { it.text == note }) sessions.appendNote(id, note)
    }

    private fun changed() {
        resumedChat.value = null
        switchCount.value++
    }
}
