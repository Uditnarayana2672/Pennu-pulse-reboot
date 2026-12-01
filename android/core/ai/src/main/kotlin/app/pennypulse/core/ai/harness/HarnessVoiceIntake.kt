package app.pennypulse.core.ai.harness

import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.voice.VoiceBlock
import app.pennypulse.domain.voice.VoiceIntake
import app.pennypulse.domain.voice.VoiceIntakeResult

/**
 * [VoiceIntake] over a harness: the words go in exactly like typed text, marked [Channel.VOICE] (S8-C9), so every gate applies
 * (sign-in, allowance, cloud notice) and nothing is written: entries wait in the review form. The harness given here writes `voice`
 * batches (see ReviewDesk), which is what the review form shows over the page.
 */
class HarnessVoiceIntake(private val harness: Harness, private val lock: AppLockState = AppLockState { false }) : VoiceIntake {
    override suspend fun submit(text: String): VoiceIntakeResult {
        // A locked quick add (the app shortcut) may add by hand but never sends words to the cloud model (PP-D21).
        if (lock.isLocked()) return VoiceIntakeResult.Blocked(VoiceBlock.APP_LOCKED)
        val events = mutableListOf<HarnessEvent>()
        harness.handle(UserMessage(text, channel = Channel.VOICE)).collect { events += it }
        val trace = TraceRecorder.fold(events)
        val stop = events.filterIsInstance<HarnessEvent.Stopped>().firstOrNull()?.stop
        val rows = events.filterIsInstance<HarnessEvent.Proposed>().sumOf { it.rows }
        val reply = events.filterIsInstance<HarnessEvent.Replied>().firstOrNull()?.text
        val question = events.filterIsInstance<HarnessEvent.AskInChat>().firstOrNull()?.question
        return when {
            stop != null -> VoiceIntakeResult.Blocked(block(stop), trace)
            rows > 0 -> VoiceIntakeResult.Proposed(rows, trace, question)
            question != null -> VoiceIntakeResult.Question(question, trace)
            reply != null -> VoiceIntakeResult.Replied(reply, trace)
            else -> VoiceIntakeResult.NothingUnderstood(trace)
        }
    }

    private fun block(stop: Stop): VoiceBlock =
        when (stop) {
            Stop.NeedsSignIn -> VoiceBlock.SIGN_IN
            Stop.NeedsCloudNotice -> VoiceBlock.CLOUD_NOTICE
            is Stop.Locked -> VoiceBlock.LOCKED
            is Stop.LimitReached -> VoiceBlock.LIMIT
            Stop.Offline -> VoiceBlock.OFFLINE
            Stop.RateLimited, Stop.Busy -> VoiceBlock.BUSY
            Stop.LocalUnavailable -> VoiceBlock.UNAVAILABLE
            Stop.AppLocked -> VoiceBlock.APP_LOCKED
            Stop.DeviceNotVerified, Stop.PrivacyBlocked, is Stop.Failed -> VoiceBlock.OTHER
        }
}
