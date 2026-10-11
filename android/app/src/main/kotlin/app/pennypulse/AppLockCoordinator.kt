package app.pennypulse

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.pennypulse.domain.lock.LockPolicy
import app.pennypulse.domain.repo.AppLockRepository
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Decides when the app is locked (S-ON-8): on cold start, and on return to the foreground after the configured delay.
 * `locked` is null until the settings have been read, so the UI shows nothing rather than a flash of content.
 * It observes the process lifecycle, not an activity, so rotation never re-locks.
 */
@Singleton
class AppLockCoordinator @Inject constructor(private val repo: AppLockRepository, private val clock: Clock) : DefaultLifecycleObserver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked: StateFlow<Boolean?> = _locked.asStateFlow()
    private var backgroundedAt: Instant? = null

    init {
        scope.launch { _locked.value = LockPolicy.shouldLock(repo.current(), backgroundedAt = null, now = Instant.now(clock)) }
    }

    override fun onStop(owner: LifecycleOwner) {
        backgroundedAt = Instant.now(clock)
    }

    override fun onStart(owner: LifecycleOwner) {
        val since = backgroundedAt ?: return
        scope.launch {
            if (LockPolicy.shouldLock(repo.current(), since, Instant.now(clock))) _locked.value = true
        }
    }

    fun unlocked() {
        backgroundedAt = null
        _locked.value = false
    }
}
