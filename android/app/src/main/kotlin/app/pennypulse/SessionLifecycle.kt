package app.pennypulse

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.rules.SessionTracker
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Tells the session trackers when the app comes to the foreground and goes away (LLD 06 §5, LLD 22 §10.1). Observes the process, so
 * rotation never ends a session. The chat's manager is made on first use, so app start doesn't build the AI harness for it.
 */
class SessionLifecycle @Inject constructor(private val sessions: SessionTracker, private val chats: Provider<ChatSessionManager>) :
    DefaultLifecycleObserver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var backgrounded = false

    override fun onStart(owner: LifecycleOwner) {
        sessions.onForeground()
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
