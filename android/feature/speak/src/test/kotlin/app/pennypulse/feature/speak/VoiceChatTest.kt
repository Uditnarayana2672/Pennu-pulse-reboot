package app.pennypulse.feature.speak

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.SpeechUi
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The voice screen holding + opens (Udit, 30 Nov 2026): nothing leaves it until the tick. Invented words. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class VoiceChatTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    private val engine = SpeechEngine.ANDROID_ON_DEVICE

    /** A microphone the test speaks through; [stop] answers with the final words, as the engines do. */
    private class Mic(private val final: String) : SpeechInput {
        val events = MutableSharedFlow<SpeechEvent>(extraBufferCapacity = 16)
        var stops = 0

        override suspend fun availability(language: String?) = SpeechAvailability.READY

        override fun listen(config: ListenConfig): Flow<SpeechEvent> = events

        override fun stop() {
            stops++
            events.tryEmit(SpeechEvent.Final(final, SpeechEngine.ANDROID_ON_DEVICE))
        }
    }

    private fun model(mic: SpeechInput) = VoiceChatViewModel(mic, SpeechRoute { EngineChoice.Use(engine) }).also { it.start() }

    @Test fun theTickWhileListeningStopsAndSendsTheFinalWords() = runBlocking {
        val mic = Mic("why is food high")
        val vm = model(mic)
        mic.events.emit(SpeechEvent.Partial("why is"))
        vm.confirm()
        assertEquals(1, mic.stops)
        assertEquals(VoiceChatEffect.Send("why is food high"), vm.effectFlow.first())
    }

    @Test fun whenTheEngineStopsByItselfTheWordsWaitForTheTick() = runBlocking {
        val mic = Mic("unused")
        val vm = model(mic)
        mic.events.emit(SpeechEvent.Final("auto 250", engine))
        assertEquals(SpeechUi.Done("auto 250", engine), vm.speech.value)
        assertNull("nothing is sent by itself", withTimeoutOrNull(200) { vm.effectFlow.first() })
        vm.confirm()
        assertEquals(VoiceChatEffect.Send("auto 250"), vm.effectFlow.first())
    }

    @Test fun theCrossSendsNothing() = runBlocking {
        val mic = Mic("secret words")
        val vm = model(mic)
        vm.cancel()
        assertNull(withTimeoutOrNull(200) { vm.effectFlow.first() })
        assertEquals(SpeechUi.Idle, vm.speech.value)
    }

    @Test fun thereAreNoButtonsWhileTheFingerHoldsPlus() {
        rule.setContent { PhoneFrame { VoiceChatScreen(SpeechUi.Listening(engine, 0.5f, "auto 250"), true, VoiceChatActions()) } }
        rule.onNodeWithContentDescription("Send").assertDoesNotExist()
        rule.onNodeWithContentDescription("Discard").assertDoesNotExist()
        rule.onNodeWithText("auto 250").assertExists()
    }

    @Test fun afterTheLiftTheCrossAndTheTickDoWhatTheySay() {
        val calls = mutableListOf<String>()
        val actions = VoiceChatActions(onDiscard = { calls += "discard" }, onSend = { calls += "send" })
        rule.setContent { PhoneFrame { VoiceChatScreen(SpeechUi.Done("auto 250", engine), false, actions) } }
        rule.onNodeWithContentDescription("Send").assertIsEnabled().performClick()
        rule.onNodeWithContentDescription("Discard").performClick()
        assertEquals(listOf("send", "discard"), calls)
    }

    @Test fun withNothingHeardThereIsNothingToSend() {
        rule.setContent { PhoneFrame { VoiceChatScreen(SpeechUi.NothingHeard, false, VoiceChatActions()) } }
        rule.onNodeWithContentDescription("Send").assertIsNotEnabled()
    }

    private fun shoot(name: String, speech: SpeechUi, holding: Boolean = false) {
        rule.mainClock.autoAdvance = false
        rule.setContent { PhoneFrame { VoiceChatScreen(speech, holding, VoiceChatActions()) } }
        // Long enough for the listening look to blend in.
        rule.mainClock.advanceTimeBy(1_200)
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun listeningLilac() = PreviewTheme.with(ThemeId.LILAC) {
        shoot("voice-chat-listening-lilac", SpeechUi.Listening(engine, 0.7f, "why is food so high"))
    }

    @Test fun heardMidnight() = shoot("voice-chat-heard-midnight", SpeechUi.Done("why is food so high this month?", engine))
}
