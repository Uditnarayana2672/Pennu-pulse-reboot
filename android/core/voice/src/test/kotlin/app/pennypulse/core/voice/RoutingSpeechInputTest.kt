package app.pennypulse.core.voice

import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechErrorKind
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.VoiceInstallState
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RoutingSpeechInputTest {
    private val whisperSays = listOf(SpeechEvent.Final("whisper", SpeechEngine.WHISPER_LOCAL), SpeechEvent.Ended)
    private val androidSays = listOf(SpeechEvent.Final("android", SpeechEngine.ANDROID_ON_DEVICE), SpeechEvent.Ended)
    private val whisper = FakeSpeechInput(whisperSays)
    private var gate: GateDecision = GateDecision.Allowed
    private var install = VoiceInstallState.READY
    private var mic = true
    private var androidAvailability = SpeechAvailability.READY

    private fun router() = RoutingSpeechInput(whisper, FakeSpeechInput(androidSays, androidAvailability).also { android2 = it }, { gate }, { install }, { mic })
    private lateinit var android2: FakeSpeechInput

    @Test
    fun `whisper runs when installed and allowed`() = runTest {
        assertEquals(whisperSays, router().listen(ListenConfig()).toList())
        assertEquals(EngineChoice.Use(SpeechEngine.WHISPER_LOCAL), router().choose(null))
    }

    @Test
    fun `a gate switch takes effect on the next session with no restart`() = runTest {
        val r = router()
        gate = GateDecision.Locked
        assertEquals(androidSays, r.listen(ListenConfig()).toList())
        gate = GateDecision.Allowed
        assertEquals(whisperSays, r.listen(ListenConfig()).toList())
    }

    @Test
    fun `no mic permission asks first and listens to nothing`() = runTest {
        mic = false
        val r = router()
        assertEquals(EngineChoice.AskPermission(SpeechEngine.WHISPER_LOCAL), r.choose(null))
        assertEquals(SpeechAvailability.NO_PERMISSION, r.availability(null))
        assertEquals(listOf(SpeechEvent.Error(SpeechErrorKind.PERMISSION_DENIED), SpeechEvent.Ended), r.listen(ListenConfig()).toList())
        assertEquals(0, whisper.listenCalls)
    }

    @Test
    fun `neither engine says not available`() = runTest {
        install = VoiceInstallState.NOT_INSTALLED
        androidAvailability = SpeechAvailability.NO_ON_DEVICE_RECOGNIZER
        val r = router()
        assertEquals(EngineChoice.NotAvailable, r.choose(null))
        assertEquals(SpeechAvailability.NO_ON_DEVICE_RECOGNIZER, r.availability(null))
        assertEquals(listOf(SpeechEvent.Error(SpeechErrorKind.NOT_AVAILABLE), SpeechEvent.Ended), r.listen(ListenConfig()).toList())
    }

    @Test
    fun `stop reaches both engines`() {
        val r = router()
        r.stop()
        assertEquals(1, whisper.stopCalls)
        assertEquals(1, android2.stopCalls)
    }
}
