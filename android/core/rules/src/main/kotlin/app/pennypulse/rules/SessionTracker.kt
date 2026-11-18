package app.pennypulse.rules

import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * A session is the app in the foreground, and it ends after [timeout] in the background (LLD 06 §5, PP-D29). The app tells the
 * tracker when the process comes to the foreground and goes to the background; the tracker never reads a wall clock itself.
 * Coming back sooner than [timeout] continues the same session, so a quote shown before a quick app switch still counts.
 */
class SessionTracker(private val clock: Clock, private val timeout: Duration = Duration.ofMinutes(SESSION_MINUTES)) {
    private var number = 0
    private var quoteShown = false
    private var backgroundedAt: Instant? = null

    @Synchronized
    fun onForeground() {
        val since = backgroundedAt
        if (number == 0 || (since != null && Duration.between(since, Instant.now(clock)) >= timeout)) startNew()
        backgroundedAt = null
    }

    @Synchronized
    fun onBackground() {
        backgroundedAt = Instant.now(clock)
    }

    /** The session a save belongs to. A save while the tracker has heard nothing yet (a quick-add before the first event) starts session 1. */
    @Synchronized
    fun current(): SessionState {
        if (number == 0) startNew()
        return SessionState(number, quoteShown)
    }

    /** Called by the quote rule when it fires, so no second quote comes in this session (S4-C2). */
    @Synchronized
    fun markQuoteShown() {
        if (number == 0) startNew()
        quoteShown = true
    }

    private fun startNew() {
        number++
        quoteShown = false
    }

    private companion object {
        const val SESSION_MINUTES = 30L
    }
}
