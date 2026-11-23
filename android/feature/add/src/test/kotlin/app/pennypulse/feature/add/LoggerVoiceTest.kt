package app.pennypulse.feature.add

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechErrorKind
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.SpeechUi
import app.pennypulse.domain.voice.VoiceBlock
import app.pennypulse.domain.voice.VoiceEntryUi
import app.pennypulse.domain.voice.VoiceIntake
import app.pennypulse.domain.voice.VoiceIntakeResult
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** P14 E2: the logger's mic and listening strip. What it does with one entry, several, no engine, and every message. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class LoggerVoiceTest {
    @get:Rule val rule = createComposeRule()

    private class Input(var events: List<SpeechEvent>) : SpeechInput {
        override suspend fun availability(language: String?) = SpeechAvailability.READY

        override fun listen(config: ListenConfig): Flow<SpeechEvent> = flowOf(*events.toTypedArray())

        override fun stop() = Unit
    }

    private var choice: EngineChoice = EngineChoice.Use(SpeechEngine.WHISPER_LOCAL)
    private var gate: GateDecision = GateDecision.Allowed
    private var result: VoiceIntakeResult = VoiceIntakeResult.Proposed(1)
    private val said = mutableListOf<String>()
    private val heard = listOf(SpeechEvent.Ready, SpeechEvent.Final("auto 250, dinner 300", SpeechEngine.WHISPER_LOCAL), SpeechEvent.Ended)

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    private fun model(events: List<SpeechEvent> = heard) =
        LoggerVoiceViewModel(
            Input(events),
            SpeechRoute { choice },
            VoiceIntake {
                said += it
                result
            },
            FeatureGate { gate },
        )

    @Test fun oneSpokenEntryLeavesTheLoggerOpenForTheReviewHostToFill() = runBlocking {
        val vm = model()
        vm.onMic()
        assertEquals(listOf("auto 250, dinner 300"), said)
        assertEquals(VoiceEntryUi.Speech(SpeechUi.Idle), vm.entry.value)
    }

    @Test fun severalSpokenEntriesCloseTheLogger() = runBlocking {
        result = VoiceIntakeResult.Proposed(3)
        val vm = model()
        vm.onMic()
        assertEquals(LoggerVoiceEffect.CloseLogger, vm.effectFlow.first())
    }

    @Test fun noEngineOpensTheVoiceModelScreen() = runBlocking {
        choice = EngineChoice.NotAvailable
        val vm = model()
        vm.onMic()
        assertEquals(LoggerVoiceEffect.OpenVoiceModel, vm.effectFlow.first())
        assertTrue(said.isEmpty())
    }

    @Test fun theMicIsHiddenOnlyWhenNoEngineAndTheGateIsHidden() = runBlocking {
        choice = EngineChoice.NotAvailable
        gate = GateDecision.Hidden
        val vm = model()
        vm.refresh()
        assertFalse(vm.micShown.value)
        gate = GateDecision.Allowed
        vm.refresh()
        assertTrue(vm.micShown.value)
        choice = EngineChoice.Use(SpeechEngine.ANDROID_ON_DEVICE)
        gate = GateDecision.Hidden
        vm.refresh()
        assertTrue(vm.micShown.value)
    }

    @Test fun anAskedPermissionStaysUntilTheScreenAnswers() = runBlocking {
        choice = EngineChoice.AskPermission(SpeechEngine.WHISPER_LOCAL)
        val vm = model()
        vm.onMic()
        assertEquals(VoiceEntryUi.Speech(SpeechUi.NeedsPermission(SpeechEngine.WHISPER_LOCAL)), vm.entry.value)
        vm.permissionResult(granted = false, forever = true)
        assertEquals(VoiceEntryUi.Speech(SpeechUi.PermissionDenied(true)), vm.entry.value)
        assertTrue(said.isEmpty())
    }

    @Test fun anInterruptionOffersSendAndSendSendsTheWordsSoFar() = runBlocking {
        val vm = model(listOf(SpeechEvent.Partial("auto 250"), SpeechEvent.Error(SpeechErrorKind.INTERRUPTED), SpeechEvent.Ended))
        vm.onMic()
        assertEquals(VoiceEntryUi.Speech(SpeechUi.Interrupted("auto 250")), vm.entry.value)
        vm.send("auto 250")
        assertEquals(listOf("auto 250"), said)
    }

    // ---- screenshots (no comp target: the comp's strip is described in the comp's CSS only)
    private fun area(entry: VoiceEntryUi, mic: Boolean = true, actions: LoggerVoiceActions = LoggerVoiceActions()) {
        rule.setContent { PhoneFrame { Box(Modifier.fillMaxSize()) { LoggerVoiceArea(LoggerVoice(mic, entry), actions) } } }
    }

    private val listening = VoiceEntryUi.Speech(SpeechUi.Listening(SpeechEngine.WHISPER_LOCAL, level = 0.6f))

    @Test fun stripListening() {
        area(listening)
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-listen.png")
    }

    @Test fun stripListeningAndroidWords() {
        area(
            VoiceEntryUi.Speech(
                SpeechUi.Listening(SpeechEngine.ANDROID_ON_DEVICE, 0.4f, "auto 250 dinner 300 and then some longer words so the start is cut off"),
            ),
        )
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-listen-android.png")
    }

    @Test fun stripListeningDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) {
        area(listening)
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-listen-daylight.png")
    }

    @Test fun stripListeningParchment() = PreviewTheme.with(ThemeId.PARCHMENT) {
        area(listening)
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-listen-parchment.png")
    }

    @Test fun stripListeningRoyal() = PreviewTheme.with(ThemeId.ROYAL) {
        area(listening)
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-listen-royal.png")
    }

    @Test fun stripListeningLilac() = PreviewTheme.with(ThemeId.LILAC) {
        area(listening)
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-listen-lilac.png")
    }

    @Test fun nothingHeardShowsTryAgain() {
        var again = 0
        area(VoiceEntryUi.Speech(SpeechUi.NothingHeard), actions = LoggerVoiceActions(onTryAgain = { again++ }))
        rule.onNodeWithText("Didn't hear anything").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-voice-nothing.png")
        rule.onNodeWithText("Try again").performClick()
        assertEquals(1, again)
    }

    @Test fun deniedForEverShowsOpenSettings() {
        area(VoiceEntryUi.Speech(SpeechUi.PermissionDenied(forever = true)))
        rule.onNodeWithText("Penny Pulse needs the microphone to hear you.").assertExists()
        rule.onNodeWithText("Open settings").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-voice-denied.png")
    }

    @Test fun interruptedOffersSendAndTryAgain() {
        val sent = mutableListOf<String>()
        area(VoiceEntryUi.Speech(SpeechUi.Interrupted("auto 250")), actions = LoggerVoiceActions(onSend = { sent += it }))
        rule.onNodeWithText("Stopped. Send what I heard, or try again?").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-voice-interrupted.png")
        rule.onNodeWithText("Send").performClick()
        assertEquals(listOf("auto 250"), sent)
    }

    @Test fun understandingAndNotUnderstood() {
        area(VoiceEntryUi.Understanding("auto 250", SpeechEngine.WHISPER_LOCAL))
        rule.onNodeWithText("Reading it…").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-voice-reading.png")
    }

    @Test fun notUnderstoodShowsTryAgain() {
        area(VoiceEntryUi.Finished("hmm", VoiceIntakeResult.Replied("x")))
        rule.onNodeWithText("Didn't find an entry in that. Try again.").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-voice-unclear.png")
    }

    @Test fun blockedSaysTypeInstead() {
        area(VoiceEntryUi.Finished("x", VoiceIntakeResult.Blocked(VoiceBlock.SIGN_IN)))
        rule.onNodeWithText("Couldn't read that now. Type it instead.").assertExists()
    }

    @Test fun theLoggerShowsTheMicChipOnlyWhenAllowed() {
        val state = AddUiState(open = true)
        rule.setContent { PhoneFrame { AddContent(state, AddActions(), voice = LoggerVoice(micShown = true), voiceActions = LoggerVoiceActions()) } }
        rule.onNodeWithContentDescription("Speak instead").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/logger-mic.png")
    }

    @Test fun noMicChipWhenHidden() {
        rule.setContent { PhoneFrame { AddContent(AddUiState(open = true), AddActions(), voice = LoggerVoice(micShown = false)) } }
        rule.onNodeWithContentDescription("Speak instead").assertDoesNotExist()
    }
}
