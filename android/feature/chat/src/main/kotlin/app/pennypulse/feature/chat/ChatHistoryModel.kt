package app.pennypulse.feature.chat

import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.domain.chat.ChatSession
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.TitleSource
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Chat history and the title (LLD 22 §10.3-§10.5): what is open over the thread and what a tap there does. Held by [ChatViewModel];
 * sessions themselves start and end in [ChatSessionManager].
 */
class ChatHistoryModel internal constructor(
    private val sessions: ChatSessions,
    private val manager: ChatSessionManager,
    private val snapshot: MoneySnapshot?,
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private data class Open(val history: Boolean = false, val options: String? = null, val renaming: String? = null, val removing: String? = null)

    private val shown = MutableStateFlow(Open())

    /** The current chat's title, and the history as it should be drawn. */
    internal val view: Flow<Pair<String?, HistoryUi>> = combine(sessions.observeSessions(), sessions.currentId, shown) { chats, current, x ->
        fun find(id: String?): ChatSession? = chats.firstOrNull { it.id == id }
        find(current)?.title to HistoryUi(
            x.history,
            chats,
            LocalDate.now(clock),
            clock.zone,
            options = find(x.options),
            renaming = find(x.renaming),
            removing = find(x.removing),
        )
    }

    fun open() = shown.update { it.copy(history = true) }

    /** Back from history, or the chat closing: nothing about a chat stays open over the thread. */
    fun close() {
        shown.value = Open()
    }

    /** A tap in history: that chat is open again, with today's numbers. */
    fun openChat(id: String) {
        close()
        scope.launch {
            manager.resume(id)
            snapshot?.current()
        }
    }

    fun options(id: String) = shown.update { it.copy(options = id) }

    /** Rename, from a chat's options or (null) from the header title of the chat that is open. */
    fun askRename(id: String? = null) = shown.update { it.copy(options = null, renaming = id ?: sessions.currentId.value) }

    fun askRemove(id: String) = shown.update { it.copy(options = null, removing = id) }

    fun closeDialog() = shown.update { it.copy(options = null, renaming = null, removing = null) }

    fun rename(title: String) {
        val id = shown.value.renaming ?: return
        closeDialog()
        scope.launch { sessions.rename(id, title, TitleSource.USER) }
    }

    /** The person said yes in the delete dialog. */
    fun remove() {
        val id = shown.value.removing ?: return
        closeDialog()
        scope.launch { manager.delete(id) }
    }
}
