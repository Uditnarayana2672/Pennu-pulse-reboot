package app.pennypulse.core.voice

import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechEvent
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FakeSpeechInputTest {
    @Test fun replaysTheScriptInOrderAndCountsCalls() = runTest {
        val script = listOf(SpeechEvent.Ready, SpeechEvent.Final("auto 250", SpeechEngine.WHISPER_LOCAL), SpeechEvent.Ended)
        val fake = FakeSpeechInput(script, SpeechAvailability.MODEL_NOT_INSTALLED)
        assertEquals(SpeechAvailability.MODEL_NOT_INSTALLED, fake.availability("en"))
        assertEquals(script, fake.listen(ListenConfig()).toList())
        fake.stop()
        assertEquals(1, fake.listenCalls)
        assertEquals(1, fake.stopCalls)
    }
}
