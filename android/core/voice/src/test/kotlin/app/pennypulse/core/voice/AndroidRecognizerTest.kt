package app.pennypulse.core.voice

import android.speech.SpeechRecognizer
import app.pennypulse.domain.voice.SpeechErrorKind
import kotlin.test.assertEquals
import org.junit.Test

class AndroidRecognizerTest {
    @Test fun noMatchAndTimeoutMeanNothingHeard() {
        assertEquals(SpeechErrorKind.NOTHING_HEARD, recognizerErrorKind(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(SpeechErrorKind.NOTHING_HEARD, recognizerErrorKind(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
    }

    @Test fun missingPermissionIsReportedAsSuch() {
        assertEquals(SpeechErrorKind.PERMISSION_DENIED, recognizerErrorKind(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
    }

    @Test fun aBrokenMicrophoneIsAnInterruption() {
        assertEquals(SpeechErrorKind.INTERRUPTED, recognizerErrorKind(SpeechRecognizer.ERROR_AUDIO))
    }

    @Test fun everythingElseIsAnEngineFailure() {
        listOf(SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_NETWORK, 12, 13, 99)
            .forEach { assertEquals(SpeechErrorKind.ENGINE_FAILED, recognizerErrorKind(it), "code $it") }
    }

    @Test fun theMeterMapsMinusTwoToTenDecibelsOntoZeroToOne() {
        assertEquals(0f, levelFromDb(-2f))
        assertEquals(1f, levelFromDb(10f))
        assertEquals(0f, levelFromDb(-20f))
        assertEquals(1f, levelFromDb(40f))
    }
}
