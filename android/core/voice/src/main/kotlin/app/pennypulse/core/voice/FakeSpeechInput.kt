package app.pennypulse.core.voice

import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Replays a scripted session: for UI tests, screenshots and the golden transcript set (Part F2). No microphone, no model. */
class FakeSpeechInput(private val events: List<SpeechEvent>, private val available: SpeechAvailability = SpeechAvailability.READY) : SpeechInput {
    var stopCalls = 0
        private set
    var listenCalls = 0
        private set

    override suspend fun availability(language: String?): SpeechAvailability = available

    override fun listen(config: ListenConfig): Flow<SpeechEvent> {
        listenCalls++
        return flowOf(*events.toTypedArray())
    }

    override fun stop() {
        stopCalls++
    }
}
