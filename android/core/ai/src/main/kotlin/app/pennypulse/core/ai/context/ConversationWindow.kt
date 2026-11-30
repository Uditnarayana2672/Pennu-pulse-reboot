package app.pennypulse.core.ai.context

import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatSummary

/**
 * What of a chat the model reads (LLD 22 §9.5, S10b-C3 and C4): the user's messages and Penny's answers, word for word until there
 * are [TRIGGER_MESSAGES] of them or about [TRIGGER_TOKENS] tokens. Then the oldest [FOLD] go into the chat's summary. A summary
 * stands for every message up to [ChatSummary.uptoMessageId].
 */
object ConversationWindow {
    const val TRIGGER_MESSAGES = 30
    const val TRIGGER_TOKENS = 6_000
    const val FOLD = 20
    const val KEEP = 10

    fun isHistory(message: ChatMessage): Boolean =
        (message.role == ChatRole.USER || message.role == ChatRole.ASSISTANT) && message.text.isNotBlank()

    /**
     * The part of [messages] sent word for word with the question [currentId]: everything before it that [summary] doesn't cover,
     * and never fewer than the last [KEEP] messages, so a summary of the whole chat still goes with its latest turns.
     */
    fun verbatim(messages: List<ChatMessage>, summary: ChatSummary?, currentId: String?): List<ChatMessage> {
        val before = messages.takeWhile { it.id != currentId }.filter(::isHistory)
        val open = unfolded(messages, summary).count { it.id != currentId }
        return before.takeLast(maxOf(open, KEEP))
    }

    /** The history [summary] doesn't cover. The covered message may be a note, so it is looked up among all of them. */
    fun unfolded(messages: List<ChatMessage>, summary: ChatSummary?): List<ChatMessage> {
        val covered = summary?.uptoMessageId?.let { id -> messages.indexOfFirst { it.id == id } } ?: -1
        return messages.drop(covered + 1).filter(::isHistory)
    }

    /** The oldest messages to fold into the summary now; empty below both triggers. The last [KEEP] are never folded. */
    fun due(messages: List<ChatMessage>, summary: ChatSummary?): List<ChatMessage> {
        val open = unfolded(messages, summary)
        val full = open.size >= TRIGGER_MESSAGES || open.sumOf { estimatedTokens(it.text) } >= TRIGGER_TOKENS
        return if (full) open.take(minOf(FOLD, open.size - KEEP).coerceAtLeast(0)) else emptyList()
    }
}
