package app.pennypulse.core.entitlements

import java.time.Clock
import java.time.Instant

/** Port: time that only moves forward while the phone runs, and an id that changes at every reboot. */
interface Monotonic {
    fun elapsedMillis(): Long

    fun bootId(): String
}

/** What survives a restart so changing the phone's date cannot extend a plan (FC-32). */
data class TimeAnchor(val serverMillis: Long, val elapsedMillis: Long, val bootId: String, val highestWallMillis: Long) {
    companion object {
        val NONE = TimeAnchor(0, 0, "", 0)
    }
}

/**
 * "Now" for plan decisions. Never less than the last server time plus the time that has run since (monotonic, within one
 * boot), and never less than the highest date the phone has ever shown. So moving the clock back cannot revive an
 * expired plan; moving it forward only makes the plan lapse sooner. A server reply resets the anchor to the truth.
 */
class TrustedTime(private val clock: Clock, private val monotonic: Monotonic, initial: TimeAnchor, private val onAnchorChanged: (TimeAnchor) -> Unit) {
    private var anchor = initial

    @Synchronized
    fun now(): Instant {
        val wall = clock.millis()
        val sinceSync = if (anchor.serverMillis > 0 && anchor.bootId == monotonic.bootId()) {
            anchor.serverMillis + (monotonic.elapsedMillis() - anchor.elapsedMillis).coerceAtLeast(0)
        } else {
            anchor.serverMillis
        }
        val trusted = maxOf(wall, sinceSync, anchor.highestWallMillis)
        if (trusted - anchor.highestWallMillis >= PERSIST_STEP_MILLIS) {
            anchor = anchor.copy(highestWallMillis = trusted)
            onAnchorChanged(anchor)
        }
        return Instant.ofEpochMilli(trusted)
    }

    /** Call only with a server time from a token that passed every check. */
    @Synchronized
    fun sawServerTime(server: Instant) {
        anchor = TimeAnchor(server.toEpochMilli(), monotonic.elapsedMillis(), monotonic.bootId(), server.toEpochMilli())
        onAnchorChanged(anchor)
    }

    @Synchronized
    fun reset() {
        anchor = TimeAnchor.NONE
        onAnchorChanged(anchor)
    }

    private companion object {
        const val PERSIST_STEP_MILLIS = 60_000L
    }
}
