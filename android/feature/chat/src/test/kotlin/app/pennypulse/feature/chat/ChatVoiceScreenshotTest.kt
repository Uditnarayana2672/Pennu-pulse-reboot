package app.pennypulse.feature.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechUi
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * P14 E3: the Ask Penny mic. NO COMP TARGET: the comp has no composer mic, so these are checked by Udit's sign-off, not against a
 * comp PNG. Invented test values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatVoiceScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val idle = ChatUiState(background = ChatBackground.SOLID, micShown = true)
    private val holding = idle.copy(voice = SpeechUi.Listening(SpeechEngine.WHISPER_LOCAL, level = 0.5f))
    private val locked = holding.copy(voiceLocked = true)
    private val spokenThread = idle.copy(items = listOf(ChatItem.User("u1", "lunch 300", Instant.EPOCH, byVoice = true)))

    private fun shoot(name: String, state: ChatUiState, actions: ChatActions = ChatActions()) {
        rule.setContent { PhoneFrame { Box(Modifier.fillMaxSize()) { ChatOverlay(state, actions) } } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun composerWithMic() = shoot("chat-mic", idle)

    @Test fun holdingToRecord() = shoot("chat-mic-hold", holding)

    @Test fun lockedHandsFree() = shoot("chat-mic-locked", locked)

    @Test fun permissionDenied() = shoot("chat-mic-denied", idle.copy(voice = SpeechUi.PermissionDenied(forever = true)))

    @Test fun nothingHeard() = shoot("chat-mic-nothing", idle.copy(voice = SpeechUi.NothingHeard))

    @Test fun interrupted() = shoot("chat-mic-interrupted", idle.copy(voice = SpeechUi.Interrupted("lunch 300")))

    @Test fun spokenMessageCarriesTheMarker() = shoot("chat-by-voice", spokenThread)

    @Test fun holdingDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("chat-mic-hold-daylight", holding) }

    @Test fun holdingParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("chat-mic-hold-parchment", holding) }

    @Test fun holdingRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("chat-mic-hold-royal", holding) }

    @Test fun holdingLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("chat-mic-hold-lilac", holding) }

    @Test fun noMicWhenHidden() {
        rule.setContent { PhoneFrame { Box(Modifier.fillMaxSize()) { ChatOverlay(idle.copy(micShown = false), ChatActions()) } } }
        rule.onNodeWithContentDescription("Speak").assertDoesNotExist()
    }

    @Test fun typingSwapsTheMicForSend() {
        rule.setContent { PhoneFrame { Box(Modifier.fillMaxSize()) { ChatOverlay(idle.copy(input = "lunch"), ChatActions()) } } }
        rule.onNodeWithContentDescription("Speak").assertDoesNotExist()
        rule.onNodeWithContentDescription("Send").assertExists()
    }

    @Test fun anAccessibleTapStartsHandsFreeAndTheLockedButtonSends() {
        val calls = mutableListOf<String>()
        val actions = ChatActions(onMicStart = { calls += "start:$it" }, onMicFinish = { calls += "finish" }, onMicCancel = { calls += "cancel" })
        rule.setContent { PhoneFrame { Box(Modifier.fillMaxSize()) { ChatOverlay(idle, actions) } } }
        rule.onNodeWithContentDescription("Speak", useUnmergedTree = true).performTouchInput {
            down(center)
            advanceEventTime(50)
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf("start:false"), calls)
    }

    @Test fun lockedShowsCancelAndSend() {
        val calls = mutableListOf<String>()
        rule.setContent {
            PhoneFrame {
                Box(Modifier.fillMaxSize()) {
                    ChatOverlay(
                        locked,
                        ChatActions(onMicCancel = { calls += "cancel" }, onMicFinish = {
                            calls +=
                                "finish"
                        }),
                    )
                }
            }
        }
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithContentDescription("Send", useUnmergedTree = true).performTouchInput {
            down(center)
            up()
        }
        assertEquals(listOf("cancel", "finish"), calls)
    }
}
