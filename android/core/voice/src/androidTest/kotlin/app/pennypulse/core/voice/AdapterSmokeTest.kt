package app.pennypulse.core.voice

import android.Manifest
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pennypulse.domain.voice.SpeechAvailability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * One smoke test per adapter, run by Udit on a real phone in P14 part G:
 *   ./gradlew :core:voice:connectedDebugAndroidTest
 * They never record audio: they check the adapters answer "is it available" sensibly on this phone.
 */
@RunWith(AndroidJUnit4::class)
class AdapterSmokeTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun grantMic() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
    }

    @Test fun androidOnDeviceReportsAnAnswerForEnglish() = runBlocking {
        val answer = AndroidOnDeviceSpeechInput(context).availability("en")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            assertEquals(SpeechAvailability.NO_ON_DEVICE_RECOGNIZER, answer)
        } else {
            assertTrue("unexpected $answer", answer != SpeechAvailability.NO_PERMISSION && answer != SpeechAvailability.MODEL_NOT_INSTALLED)
        }
    }

    @Test fun whisperWithoutAModelSaysSoAndNeverLoadsAnything() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val host = VoiceHost(scope) { null }
        val input = SherpaWhisperSpeechInput(context, host) { false }
        assertEquals(SpeechAvailability.MODEL_NOT_INSTALLED, input.availability("en"))
        assertTrue(!host.isLoaded)
    }
}
