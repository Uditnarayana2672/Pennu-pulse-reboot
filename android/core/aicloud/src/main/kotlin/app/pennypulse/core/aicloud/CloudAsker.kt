package app.pennypulse.core.aicloud

import java.time.LocalDate

sealed interface AskOutcome {
    /** The relay answered. [usesLeft] / [limit] are null for an unlimited plan. [counted] is false for a retry of an already counted question. */
    data class Answered(val text: String, val usesLeft: Int?, val limit: Int?, val resetsOn: LocalDate?, val counted: Boolean) : AskOutcome

    /** This month's allowance is used up; the server says when it comes back. */
    data class QuotaExhausted(val used: Int, val limit: Int, val resetsOn: LocalDate) : AskOutcome

    /** Cloud questions are the second moment the app asks for Google sign-in (PP-D30): sign in, then ask again. */
    data object NeedsSignIn : AskOutcome

    /** The plan does not include cloud questions. */
    data object Locked : AskOutcome

    data object RateLimited : AskOutcome

    /** The server paused cloud answers (spend circuit breaker or daily cap). */
    data object Busy : AskOutcome

    data object DeviceNotVerified : AskOutcome

    data object Offline : AskOutcome

    data class Failed(val code: String) : AskOutcome
}

/**
 * One cloud question through the relay (LLD 14 §4). Step 6 talks to the STUB relay: it checks sign-in, Play Integrity and the
 * allowance, counts, and returns a canned reply. Nothing the person typed is sent: the privacy layer that masks a question
 * before it leaves the phone arrives with step 7, so until then the relay is sent a fixed marker (S6-C17).
 */
interface CloudAsker {
    suspend fun ask(): AskOutcome

    companion object {
        /** What the stub relay receives in place of the person's words. */
        const val STUB_QUESTION = "stub relay test: the question text stays on this phone"
    }
}
