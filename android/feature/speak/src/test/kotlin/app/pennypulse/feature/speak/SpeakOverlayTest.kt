package app.pennypulse.feature.speak

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.SpeechUi
import app.pennypulse.domain.voice.VoiceBlock
import app.pennypulse.domain.voice.VoiceEntryUi
import app.pennypulse.domain.voice.VoiceIntake
import app.pennypulse.domain.voice.VoiceIntakeResult
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** P14 E4: the Speak overlay. The comp's `#ov-speak` is described in CSS only (no PNG target). Invented test values. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class SpeakOverlayTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    private val trace = Trace(
        listOf(
            TraceStep("Heard you", StepPlace.PHONE, "speech_to_text", "5 words", ms = 400),
            TraceStep("Understood 2 entries", StepPlace.PHONE, "understand_entries", null, ms = 900),
        ),
        1_300,
    )
    private val whisper = SpeechEngine.WHISPER_LOCAL
    private val listening = VoiceEntryUi.Speech(SpeechUi.Listening(whisper, level = 0.5f))

    private fun shoot(name: String, entry: VoiceEntryUi, actions: SpeakActions = SpeakActions()) {
        rule.setContent {
            PhoneFrame {
                Box(Modifier.fillMaxSize()) {
                    Page()
                    SpeakOverlay(entry, HoldPhase.NONE, actions)
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun listeningWhisper() = shoot("speak-listening", listening)

    @Test fun listeningAndroidWords() =
        shoot("speak-listening-android", VoiceEntryUi.Speech(SpeechUi.Listening(SpeechEngine.ANDROID_ON_DEVICE, 0.7f, "auto 250 and dinner 300")))

    @Test fun reading() = shoot("speak-reading", VoiceEntryUi.Understanding("auto 250, dinner 300", whisper))

    @Test fun answered() = shoot("speak-answer", VoiceEntryUi.Finished("what did I spend", VoiceIntakeResult.Replied("You spent a little today.", trace)))

    @Test fun notUnderstood() = shoot("speak-unclear", VoiceEntryUi.Finished("hmm", VoiceIntakeResult.NothingUnderstood(trace)))

    @Test fun blocked() = shoot("speak-blocked", VoiceEntryUi.Finished("x", VoiceIntakeResult.Blocked(VoiceBlock.OFFLINE)))

    @Test fun nothingHeard() = shoot("speak-nothing", VoiceEntryUi.Speech(SpeechUi.NothingHeard))

    @Test fun denied() = shoot("speak-denied", VoiceEntryUi.Speech(SpeechUi.PermissionDenied(forever = true)))

    @Test fun interrupted() = shoot("speak-interrupted", VoiceEntryUi.Speech(SpeechUi.Interrupted("auto 250")))

    @Test fun listeningDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("speak-listening-daylight", listening) }

    @Test fun listeningParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("speak-listening-parchment", listening) }

    @Test fun listeningRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("speak-listening-royal", listening) }

    @Test fun listeningLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("speak-listening-lilac", listening) }

    @Test fun answeredLilac() =
        PreviewTheme.with(ThemeId.LILAC) {
            shoot("speak-answer-lilac", VoiceEntryUi.Finished("what did I spend", VoiceIntakeResult.Replied("You spent a little today.", trace)))
        }

    @Test fun buttonsDoWhatTheySay() {
        val calls = mutableListOf<String>()
        val actions = SpeakActions(onClose = { calls += "close" }, onSend = { calls += "send" })
        rule.setContent { PhoneFrame { SpeakOverlay(listening, HoldPhase.NONE, actions) } }
        rule.onNodeWithText("Send").performClick()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf("send", "close", "close"), calls)
    }

    // ---- hold + to record (step 9)
    @Test fun whileTheFingerIsDownThereAreNoButtonsAndTheHintSaysHowToLock() {
        rule.setContent { PhoneFrame { SpeakOverlay(listening, HoldPhase.HELD, SpeakActions()) } }
        rule.onNodeWithText("Send").assertDoesNotExist()
        rule.onNodeWithText("Cancel").assertDoesNotExist()
        rule.onNodeWithText("Release to send · slide up to lock · slide left to cancel").assertExists()
    }

    @Test fun lockingBringsCancelAndSendBack() {
        val calls = mutableListOf<String>()
        rule.setContent { PhoneFrame { SpeakOverlay(listening, HoldPhase.LOCKED, SpeakActions(onSend = { calls += "send" })) } }
        rule.onNodeWithText("Cancel").assertExists()
        rule.onNodeWithText("Send").performClick()
        assertEquals(listOf("send"), calls)
    }

    @Test fun theHoldMovesThroughHeldLockedAndReleased() {
        val hold = SpeakHold()
        hold.release()
        assertEquals(HoldPhase.NONE, hold.phase) // nothing to release before the finger went down
        hold.held()
        hold.lock()
        hold.release()
        assertEquals(HoldPhase.LOCKED, hold.phase) // once locked, lifting the finger changes nothing
        hold.reset()
        hold.held()
        hold.release()
        assertEquals(HoldPhase.RELEASED, hold.phase)
        hold.reset()
        hold.held()
        hold.cancel()
        assertEquals(HoldPhase.CANCELLED, hold.phase)
    }

    @Test fun theEngineChipSaysWhichEngine() {
        rule.setContent { PhoneFrame { SpeakOverlay(listening, HoldPhase.NONE, SpeakActions()) } }
        rule.onNodeWithText("On this phone · Penny voice").assertExists()
    }

    // ---- the view model
    private class Input(val events: List<SpeechEvent>) : SpeechInput {
        override suspend fun availability(language: String?) = SpeechAvailability.READY

        override fun listen(config: ListenConfig): Flow<SpeechEvent> = flowOf(*events.toTypedArray())

        override fun stop() = Unit
    }

    private val heard = listOf(SpeechEvent.Ready, SpeechEvent.Final("auto 250, dinner 300", whisper), SpeechEvent.Ended)

    @Test fun enteringEntriesClosesTheOverlayForTheReviewForm() = runBlocking {
        val vm = SpeakViewModel(Input(heard), SpeechRoute { EngineChoice.Use(whisper) }, VoiceIntake { VoiceIntakeResult.Proposed(2) })
        vm.start()
        assertEquals(SpeakEffect.Done, vm.effectFlow.first())
    }

    private class CountingInput : SpeechInput {
        var stops = 0

        override suspend fun availability(language: String?) = SpeechAvailability.READY

        override fun listen(config: ListenConfig): Flow<SpeechEvent> = flowOf(SpeechEvent.Ready)

        override fun stop() {
            stops++
        }
    }

    @Test fun liftingTheFingerWhileListeningSends() = runBlocking {
        val input = CountingInput()
        val vm = SpeakViewModel(input, SpeechRoute { EngineChoice.Use(whisper) }, VoiceIntake { VoiceIntakeResult.Proposed(1) })
        vm.start()
        vm.released()
        assertEquals(1, input.stops)
    }

    @Test fun liftingTheFingerBeforeTheEngineIsReadySendsTheMomentItIs() = runBlocking {
        val input = CountingInput()
        val engine = CompletableDeferred<EngineChoice>()
        val vm = SpeakViewModel(input, SpeechRoute { engine.await() }, VoiceIntake { VoiceIntakeResult.Proposed(1) })
        vm.start()
        vm.released()
        assertEquals(0, input.stops)
        engine.complete(EngineChoice.Use(whisper))
        assertEquals(1, input.stops)
    }

    @Test fun liftingTheFingerOverThePermissionDialogRecordsHandsFreeAfterwards() = runBlocking {
        val input = CountingInput()
        val vm = SpeakViewModel(input, SpeechRoute { EngineChoice.AskPermission(whisper) }, VoiceIntake { VoiceIntakeResult.Proposed(1) })
        vm.start()
        vm.released()
        assertEquals(0, input.stops)
        assertEquals(VoiceEntryUi.Speech(SpeechUi.NeedsPermission(whisper)), vm.entry.value)
    }

    @Test fun noEngineOpensTheVoiceModelScreen() = runBlocking {
        val vm = SpeakViewModel(Input(heard), SpeechRoute { EngineChoice.NotAvailable }, VoiceIntake { VoiceIntakeResult.Proposed(2) })
        vm.start()
        assertEquals(SpeakEffect.OpenVoiceModel, vm.effectFlow.first())
    }

    @Test fun aReplyStaysOnScreenWithItsTrace() = runBlocking {
        val vm = SpeakViewModel(Input(heard), SpeechRoute { EngineChoice.Use(whisper) }, VoiceIntake { VoiceIntakeResult.Replied("ok", trace) })
        vm.start()
        assertEquals(VoiceEntryUi.Finished("auto 250, dinner 300", VoiceIntakeResult.Replied("ok", trace)), vm.entry.value)
    }
}

@androidx.compose.runtime.Composable
private fun Page() {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxSize().background(c.bg).padding(14.dp)) {
        BasicText("Records", style = PennyTheme.type.s17)
        repeat(4) { PennyCard(Modifier.fillMaxWidth().padding(top = 12.dp)) { Box(Modifier.fillMaxWidth().height(70.dp)) } }
    }
}
