package app.pennypulse

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.core.ai.memory.MemoryWork
import app.pennypulse.rules.SessionTracker
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Tells the session trackers when the app comes to the foreground and goes away (LLD 06 §5, LLD 22 §10.1). Observes the process, so
 * rotation never ends a session. The chat's manager and Penny's background work are made on first use, so app start doesn't build
 * the AI harness for them. Background work starts after each unlock: it never runs while locked (LLD 22 §11.3).
 */
class SessionLifecycle @Inject constructor(
    private val sessions: SessionTracker,
    private val chats: Provider<ChatSessionManager>,
    private val work: Provider<MemoryWork>,
    private val lock: AppLockCoordinator,
) : DefaultLifecycleObserver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var backgrounded = false
    private var watchingLock = false

    override fun onStart(owner: LifecycleOwner) {
        sessions.onForeground()
        if (!watchingLock) {
            watchingLock = true
            // Built off the main thread, so the first unlock doesn't wait for the AI pieces it is made of.
            scope.launch(Dispatchers.Default) { lock.locked.filter { it == false }.collect { work.get().kick() } }
        }
        // The first start is the cold start: a new process has no chat open, so there is nothing to end.
        if (!backgrounded) return
        val manager = chats.get()
        if (manager.onForeground()) scope.launch { manager.newChat() }
    }

    override fun onStop(owner: LifecycleOwner) {
        sessions.onBackground()
        backgrounded = true
        chats.get().onBackground()
    }
}
