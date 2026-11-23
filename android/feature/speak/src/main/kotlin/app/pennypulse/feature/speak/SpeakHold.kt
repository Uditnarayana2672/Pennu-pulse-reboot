package app.pennypulse.feature.speak

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where a long-press on + is (step 9): the finger is down, the recording is locked hands-free, or it ended. */
enum class HoldPhase {
    /** Not driven by a finger: opened from a shortcut, Settings or TalkBack. The overlay's own Cancel and Send are the controls. */
    NONE,

    /** The finger is still on +. Releasing sends, sliding up locks, sliding left cancels. */
    HELD,

    /** Slid up: recording continues without the finger and Send appears beside Cancel. */
    LOCKED,

    /** The finger came up while held: send what was said. */
    RELEASED,

    /** The finger slid left: throw the recording away. */
    CANCELLED,
}

/** The gesture on + writes the phase; [SpeakHost] reads it. Plain state, so the gesture and the overlay stay decoupled. */
@Stable
class SpeakHold {
    var phase by mutableStateOf(HoldPhase.NONE)
        private set

    fun held() {
        phase = HoldPhase.HELD
    }

    fun lock() {
        if (phase == HoldPhase.HELD) phase = HoldPhase.LOCKED
    }

    fun release() {
        if (phase == HoldPhase.HELD) phase = HoldPhase.RELEASED
    }

    fun cancel() {
        if (phase == HoldPhase.HELD) phase = HoldPhase.CANCELLED
    }

    fun reset() {
        phase = HoldPhase.NONE
    }
}
