package app.pennypulse.domain.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechSessionTest {
    private class Input(var events: List<SpeechEvent>) : SpeechInput {
        var stops = 0
        var listens = 0

        override suspend fun availability(language: String?) = SpeechAvailability.READY

        override fun listen(config: ListenConfig): Flow<SpeechEvent> {
            listens++
            return flowOf(*events.toTypedArray())
        }

        override fun stop() {
            stops++
        }
    }

    private var choice: EngineChoice = EngineChoice.Use(SpeechEngine.WHISPER_LOCAL)
    private val route = SpeechRoute { choice }

    private fun session(input: Input) = SpeechSession(input, route, TestScope(UnconfinedTestDispatcher()))

    @Test
    fun `a final text is the result and is not cleaned`() {
        val s =
            session(
                Input(
                    listOf(SpeechEvent.Ready, SpeechEvent.Level(0.4f), SpeechEvent.Final(" auto 250, chai 20 ", SpeechEngine.WHISPER_LOCAL), SpeechEvent.Ended),
                ),
            )
        s.start()
        assertEquals(SpeechUi.Done(" auto 250, chai 20 ", SpeechEngine.WHISPER_LOCAL), s.state.value)
    }

    @Test
    fun `listening shows level and partials and the engine`() {
        val input = Input(listOf(SpeechEvent.Ready, SpeechEvent.Level(2f), SpeechEvent.Partial("auto")))
        val s = session(input)
        s.start()
        assertEquals(SpeechUi.Listening(SpeechEngine.WHISPER_LOCAL, 1f, "auto"), s.state.value)
    }

    @Test
    fun `nothing heard`() {
        val s = session(Input(listOf(SpeechEvent.Ready, SpeechEvent.Error(SpeechErrorKind.NOTHING_HEARD), SpeechEvent.Ended)))
        s.start()
        assertEquals(SpeechUi.NothingHeard, s.state.value)
    }

    @Test
    fun `an interruption keeps the words so far`() {
        val s = session(Input(listOf(SpeechEvent.Ready, SpeechEvent.Partial("auto 250"), SpeechEvent.Error(SpeechErrorKind.INTERRUPTED), SpeechEvent.Ended)))
        s.start()
        assertEquals(SpeechUi.Interrupted("auto 250"), s.state.value)
    }

    @Test
    fun `ending with no text is nothing heard`() {
        val s = session(Input(listOf(SpeechEvent.Ready, SpeechEvent.Ended)))
        s.start()
        assertEquals(SpeechUi.NothingHeard, s.state.value)
    }

    @Test
    fun `no engine opens the model screen and listens to nothing`() {
        choice = EngineChoice.NotAvailable
        val input = Input(emptyList())
        val s = session(input)
        s.start()
        assertEquals(SpeechUi.NotAvailable, s.state.value)
        assertEquals(0, input.listens)
    }

    @Test
    fun `permission is asked first, then listening starts on a yes`() {
        choice = EngineChoice.AskPermission(SpeechEngine.ANDROID_ON_DEVICE)
        val input = Input(listOf(SpeechEvent.Final("hi", SpeechEngine.ANDROID_ON_DEVICE), SpeechEvent.Ended))
        val s = session(input)
        s.start()
        assertEquals(SpeechUi.NeedsPermission(SpeechEngine.ANDROID_ON_DEVICE), s.state.value)
        assertEquals(0, input.listens)
        choice = EngineChoice.Use(SpeechEngine.ANDROID_ON_DEVICE)
        s.permissionResult(granted = true)
        assertEquals(SpeechUi.Done("hi", SpeechEngine.ANDROID_ON_DEVICE), s.state.value)
    }

    @Test
    fun `a refusal says whether it is for ever`() {
        val s = session(Input(emptyList()))
        s.permissionResult(granted = false, forever = true)
        assertEquals(SpeechUi.PermissionDenied(true), s.state.value)
    }

    @Test
    fun `cancel goes idle and stops the engine`() {
        val input = Input(listOf(SpeechEvent.Partial("x")))
        val s = session(input)
        s.start()
        s.cancel()
        assertEquals(SpeechUi.Idle, s.state.value)
        assertEquals(1, input.stops)
    }

    @Test
    fun `stop asks the engine to finish`() {
        val input = Input(emptyList())
        val s = session(input)
        s.stop()
        assertEquals(1, input.stops)
    }
}
