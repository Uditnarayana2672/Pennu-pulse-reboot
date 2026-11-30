package app.pennypulse.domain.chat

import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.memory.MemoryValue
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

// P16b part G (LLD 22 §10): chats are sessions with a history, titles and resume.

enum class TitleSource(val stored: String) {
    AUTO("auto"),
    USER("user"),
}

/** One saved chat as the history lists it. [title] is null only for chats saved before titles existed. */
data class ChatSession(
    val id: String,
    val startedAt: Instant,
    val lastMessageAt: Instant,
    val title: String?,
    val titleSource: TitleSource,
    val preview: String?,
)

/**
 * A chat's stored summary: masked text, and what its placeholders stand for (kept in chat.db only). It covers the messages up to
 * [uptoMessageId].
 */
data class ChatSummary(val textMasked: String, val values: Map<String, MemoryValue>, val uptoMessageId: String? = null)

/** An ended chat with messages Penny hasn't learned from: those after [since], up to [lastMessageAt]. */
data class ReflectionDue(val sessionId: String, val endedAt: Instant, val since: Instant?, val lastMessageAt: Instant)

/**
 * Port: the saved chats (P16b Phase 0 Q5-g), beside [ChatStore] so the store's own signatures stay as they were. "Current" is the chat
 * [ChatStore] writes to; it is held in memory, so a new process starts with none (a cold start opens a new chat).
 */
interface ChatSessions {
    /** The open chat, or null before its first message. */
    val currentId: StateFlow<String?>

    /** Chats with at least one message, newest first. */
    fun observeSessions(): Flow<List<ChatSession>>

    suspend fun latest(): ChatSession?

    suspend fun messages(id: String): List<ChatMessage>

    /** Makes a saved chat the current one again, ending any other. False when it no longer exists. */
    suspend fun open(id: String): Boolean

    /**
     * Sets a title, cut to [ChatRules.TITLE_MAX]. A [TitleSource.AUTO] title never replaces one the user set (AL-64). False when
     * nothing changed.
     */
    suspend fun rename(id: String, title: String, source: TitleSource): Boolean

    suspend fun delete(id: String)

    /** Adds a note to a chat without counting as activity: it doesn't move the chat or restart its 2 months. */
    suspend fun appendNote(id: String, text: String)

    suspend fun awaitingReflection(): List<ReflectionDue>

    /** Records that a chat was reflected on up to [upTo]. A null [summary] keeps any summary it has. */
    suspend fun saveReflection(id: String, summary: ChatSummary?, upTo: Instant)

    suspend fun summary(id: String): ChatSummary?

    /**
     * Saves the summary a long chat's oldest messages were folded into (P16b part H), covering up to its [ChatSummary.uptoMessageId].
     * Only over the summary it was made from, the one that covered up to [replacing]: false when the chat is gone or has another
     * by now. It changes nothing about reflection.
     */
    suspend fun saveFold(id: String, summary: ChatSummary, replacing: String?): Boolean

    /** Marks every chat but the current one as ended, for those whose end was never seen because the process died. */
    suspend fun endStale()
}

object ChatTitles {
    private val SPACES = Regex("""\s+""")
    private const val CUT = "…"
    private const val SEPARATOR = " · "

    /** One line of at most [max] characters; a longer one is cut and ends with "…". */
    fun clip(text: String, max: Int = ChatRules.TITLE_MAX): String {
        val line = text.replace(SPACES, " ").trim()
        if (line.length <= max) return line
        var end = max - CUT.length
        if (line[end - 1].isHighSurrogate()) end--
        return line.substring(0, end).trimEnd() + CUT
    }

    /** The title code gives a chat before any model has seen it (LLD 22 §10.3): "<topic> · 24 Nov". The date is never cut. */
    fun code(topic: String, date: LocalDate): String? {
        val suffix = SEPARATOR + DateLabels.dayMonth(date)
        val head = clip(topic, ChatRules.TITLE_MAX - suffix.length)
        return if (head.isEmpty()) null else head + suffix
    }
}
