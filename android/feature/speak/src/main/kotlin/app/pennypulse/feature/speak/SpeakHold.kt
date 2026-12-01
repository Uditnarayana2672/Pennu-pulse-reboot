package app.pennypulse.feature.speak

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Whether the finger is still on + after the hold that opened the voice screen. Plain state, so gesture and screen stay apart. */
@Stable
class SpeakHold {
    var fingerDown by mutableStateOf(false)
        private set

    fun held() {
        fingerDown = true
    }

    fun release() {
        fingerDown = false
    }
}
