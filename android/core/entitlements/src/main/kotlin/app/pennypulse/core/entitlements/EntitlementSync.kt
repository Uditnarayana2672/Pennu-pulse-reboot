package app.pennypulse.core.entitlements

import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Keeps the entitlement in step with sign-in: signing in asks the server (this also restores a purchase on a new phone), signing out clears it. */
class EntitlementSync(private val auth: AuthSession, private val repository: EntitlementRepository, private val scope: CoroutineScope) {
    fun start() {
        scope.launch {
            auth.state.collect { state ->
                when (state) {
                    AuthState.SignedOut -> repository.clear()
                    is AuthState.SignedIn -> repository.refresh()
                }
            }
        }
    }

    fun refreshIfStale() {
        scope.launch { repository.refreshIfStale() }
    }
}
