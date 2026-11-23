package app.pennypulse.domain.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceEntrySessionTest {
    private class Input(var events: List<SpeechEvent>) : SpeechInput {
        override suspend fun availability(language: String?) = SpeechAvailability.READY

        override fun listen(config: ListenConfig): Flow<SpeechEvent> = flowOf(*events.toTypedArray())

        override fun stop() = Unit
    }

    private val route = SpeechRoute { EngineChoice.Use(SpeechEngine.WHISPER_LOCAL) }
    private val said = mutableListOf<String>()

    private fun session(
        events: List<SpeechEvent>,
        result: VoiceIntakeResult = VoiceIntakeResult.Proposed(
            1,
        ),
        gate: CompletableDeferred<Unit>? = null,
    ): VoiceEntrySession {
        val scope = TestScope(UnconfinedTestDispatcher())
        val speech = SpeechSession(Input(events), route, scope)
        return VoiceEntrySession(speech, { text ->
            said += text
            gate?.await()
            result
        }, scope)
    }

    private val finalText = listOf(SpeechEvent.Ready, SpeechEvent.Final("auto 250, dinner 300", SpeechEngine.WHISPER_LOCAL), SpeechEvent.Ended)

    @Test
    fun `spoken words go to the harness exactly as heard and the result comes back`() {
        val s = session(finalText, VoiceIntakeResult.Proposed(2))
        s.start()
        assertEquals(listOf("auto 250, dinner 300"), said)
        assertEquals(VoiceEntryUi.Finished("auto 250, dinner 300", VoiceIntakeResult.Proposed(2)), s.state.value)
    }

    @Test
    fun `while the harness works the words are shown as understanding`() {
        val gate = CompletableDeferred<Unit>()
        val s = session(finalText, gate = gate)
        s.start()
        assertEquals(VoiceEntryUi.Understanding("auto 250, dinner 300", SpeechEngine.WHISPER_LOCAL), s.state.value)
        gate.complete(Unit)
        assertEquals(VoiceEntryUi.Finished("auto 250, dinner 300", VoiceIntakeResult.Proposed(1)), s.state.value)
    }

    @Test
    fun `nothing heard never reaches the harness`() {
        val s = session(listOf(SpeechEvent.Ready, SpeechEvent.Error(SpeechErrorKind.NOTHING_HEARD), SpeechEvent.Ended))
        s.start()
        assertEquals(emptyList(), said)
        assertEquals(VoiceEntryUi.Speech(SpeechUi.NothingHeard), s.state.value)
    }

    @Test
    fun `an interruption keeps the words and Send sends them`() {
        val s = session(listOf(SpeechEvent.Partial("auto 250"), SpeechEvent.Error(SpeechErrorKind.INTERRUPTED), SpeechEvent.Ended))
        s.start()
        assertEquals(VoiceEntryUi.Speech(SpeechUi.Interrupted("auto 250")), s.state.value)
        assertEquals(emptyList(), said)
        s.sendWords("auto 250")
        assertEquals(listOf("auto 250"), said)
    }

    @Test
    fun `a blocked message is a result, not a crash`() {
        val s = session(finalText, VoiceIntakeResult.Blocked(VoiceBlock.SIGN_IN))
        s.start()
        assertEquals(VoiceEntryUi.Finished("auto 250, dinner 300", VoiceIntakeResult.Blocked(VoiceBlock.SIGN_IN)), s.state.value)
    }

    @Test
    fun `cancel goes idle and a late result is dropped`() {
        val gate = CompletableDeferred<Unit>()
        val s = session(finalText, gate = gate)
        s.start()
        s.cancel()
        gate.complete(Unit)
        assertEquals(VoiceEntryUi.Speech(SpeechUi.Idle), s.state.value)
    }
}
