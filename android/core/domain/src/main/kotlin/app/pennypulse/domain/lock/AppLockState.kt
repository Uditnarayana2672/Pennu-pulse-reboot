package app.pennypulse.domain.lock

/**
 * Whether the app is behind its lock right now (PP-D21). Read by the quick-add paths that run without the unlock screen: an entry can
 * be added, but nothing that reads balances, history or the cloud answer for the person. Unknown counts as locked.
 */
fun interface AppLockState {
    fun isLocked(): Boolean
}
