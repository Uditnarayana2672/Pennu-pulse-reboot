package app.pennypulse

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.pennypulse.rules.SessionTracker
import javax.inject.Inject

/** Tells the session tracker when the app comes to the foreground and goes away (LLD 06 §5). Observes the process, so rotation never ends a session. */
class SessionLifecycle @Inject constructor(private val sessions: SessionTracker) : DefaultLifecycleObserver {
    override fun onStart(owner: LifecycleOwner) = sessions.onForeground()

    override fun onStop(owner: LifecycleOwner) = sessions.onBackground()
}
