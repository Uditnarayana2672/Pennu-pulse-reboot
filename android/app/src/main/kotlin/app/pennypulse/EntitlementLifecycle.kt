package app.pennypulse

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.pennypulse.core.entitlements.EntitlementSync
import javax.inject.Inject

/** When the app comes to the front, ask the server again if the last word about the plan is old (it also renews the offline grace). */
class EntitlementLifecycle @Inject constructor(private val sync: EntitlementSync) : DefaultLifecycleObserver {
    override fun onStart(owner: LifecycleOwner) = sync.refreshIfStale()
}
