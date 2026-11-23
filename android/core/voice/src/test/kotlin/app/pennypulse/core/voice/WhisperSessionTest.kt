package app.pennypulse.core.voice

import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechErrorKind
import app.pennypulse.domain.voice.SpeechEvent
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class WhisperSessionTest {
    private fun run(
        script: List<Float>,
        answers: List<String> = listOf("auto 250 dinner 300"),
        config: ListenConfig = ListenConfig(),
        startOk: Boolean = true,
        stopAfterReads: Int? = null,
        transcriberFails: Boolean = false,
    ): Triple<List<SpeechEvent>, FakeAudio, Pair<FakeEngine, FakeTranscriber>> {
        val audio = FakeAudio(script, startOk)
        val transcriber = FakeTranscriber(answers, transcriberFails)
        val engine = FakeEngine(transcriber)
        var events: List<SpeechEvent> = emptyList()
        runTest {
            var reads = 0
            val session = WhisperSession(audio, engine) { stopAfterReads != null && reads++ >= stopAfterReads }
            events = session.run(config).toList()
        }
        return Triple(events, audio, engine to transcriber)
    }

    @Test fun speechThenSilenceStopsAfterOnePointFiveSecondsAndSendsFinal() {
        val (events, audio, _) = run(FakeAudio.speech(2.0) + FakeAudio.silence(5.0))
        val final = events.filterIsInstance<SpeechEvent.Final>().single()
        assertEquals("auto 250 dinner 300", final.text)
        assertEquals(SpeechEngine.WHISPER_LOCAL, final.engine)
        assertEquals(SpeechEvent.Ended, events.last())
        assertTrue(audio.stopped)
        // 2.0 s speech + 1.5 s silence = 35 chunks; Level events show the loop ended there and not at the 60 s cap.
        assertEquals(35, events.count { it is SpeechEvent.Level })
    }

    @Test fun readyComesFirstAndLevelsFollow() {
        val (events, _, _) = run(FakeAudio.speech(0.5) + FakeAudio.silence(2.0))
        assertEquals(SpeechEvent.Ready, events.first())
        assertTrue(events.filterIsInstance<SpeechEvent.Level>().first().rms > 0f)
    }

    @Test fun sixSecondsOfNothingIsNothingHeardAndNothingIsDecoded() {
        val (events, _, engine) = run(FakeAudio.silence(10.0))
        assertEquals(SpeechEvent.Error(SpeechErrorKind.NOTHING_HEARD), events[events.size - 2])
        assertEquals(SpeechEvent.Ended, events.last())
        assertEquals(60, events.count { it is SpeechEvent.Level })
        assertEquals(0, engine.second.calls)
    }

    @Test fun theSixtySecondCapEndsLongSpeech() {
        val (events, _, _) = run(FakeAudio.speech(90.0))
        assertEquals(600, events.count { it is SpeechEvent.Level })
        assertTrue(events.any { it is SpeechEvent.Final })
    }

    @Test fun theCapAndSilenceLimitsAreData() {
        val (events, _, _) = run(FakeAudio.speech(30.0), config = ListenConfig(maxSeconds = 5))
        assertEquals(50, events.count { it is SpeechEvent.Level })
    }

    @Test fun twoSpokenPartsAreJoinedInOrder() {
        val script = FakeAudio.speech(1.0) + FakeAudio.silence(0.5) + FakeAudio.speech(1.0) + FakeAudio.silence(3.0)
        val (events, _, engine) = run(script, answers = listOf("chai 20", "samosa 30"))
        assertEquals("chai 20 samosa 30", events.filterIsInstance<SpeechEvent.Final>().single().text)
        assertEquals(2, engine.second.calls)
    }

    @Test fun whisperInventedTextOnSilenceIsNeverSent() {
        val (events, _, _) = run(FakeAudio.speech(1.0) + FakeAudio.silence(3.0), answers = listOf("Thank you."))
        assertTrue(events.none { it is SpeechEvent.Final })
        assertEquals(SpeechEvent.Error(SpeechErrorKind.NOTHING_HEARD), events[events.size - 2])
    }

    @Test fun anInterruptionKeepsTheWordsSoFarAndOffersRetry() {
        val script = FakeAudio.speech(2.0) + listOf(AudioSource.INTERRUPTED.toFloat())
        val (events, audio, _) = run(script)
        assertEquals(SpeechEvent.Partial("auto 250 dinner 300"), events.first { it is SpeechEvent.Partial })
        assertEquals(SpeechEvent.Error(SpeechErrorKind.INTERRUPTED), events[events.size - 2])
        assertTrue(events.none { it is SpeechEvent.Final })
        assertTrue(audio.released)
    }

    @Test fun anInterruptionBeforeAnyWordsSendsNoPartial() {
        val (events, _, _) = run(FakeAudio.silence(1.0) + listOf(AudioSource.FAILED.toFloat()))
        assertTrue(events.none { it is SpeechEvent.Partial })
        assertTrue(events.contains(SpeechEvent.Error(SpeechErrorKind.INTERRUPTED)))
    }

    @Test fun stopWhileSpeakingFinishesWithWhatWasHeard() {
        val (events, _, _) = run(FakeAudio.speech(30.0), stopAfterReads = 20)
        assertEquals(20, events.count { it is SpeechEvent.Level })
        assertTrue(events.any { it is SpeechEvent.Final })
    }

    @Test fun theLanguageHintReachesTheRecogniser() {
        val (_, _, engine) = run(FakeAudio.speech(1.0) + FakeAudio.silence(2.0), config = ListenConfig(language = "hi"))
        assertEquals(listOf<String?>("hi"), engine.second.languages)
    }

    @Test fun aMicrophoneThatWillNotOpenIsAnEngineFailure() {
        val (events, _, _) = run(emptyList(), startOk = false)
        assertEquals(listOf(SpeechEvent.Error(SpeechErrorKind.ENGINE_FAILED), SpeechEvent.Ended), events)
    }

    @Test fun aRecogniserFailureIsAnEngineFailureNotACrash() {
        val (events, audio, _) = run(FakeAudio.speech(1.0) + FakeAudio.silence(2.0), transcriberFails = true)
        assertTrue(events.contains(SpeechEvent.Error(SpeechErrorKind.ENGINE_FAILED)))
        assertTrue(audio.released)
    }

    @Test fun buffersAreClearedAndTheMicReleasedOnEveryExit() {
        val (_, audio, engine) = run(FakeAudio.speech(1.0) + FakeAudio.silence(2.0))
        assertTrue(audio.released)
        assertTrue(audio.lastBuffer!!.all { it == 0f }, "the read buffer must be wiped (S8-C2)")
        assertTrue((engine.first.detector as FakeDetector).resets >= 2, "VAD reset at start and at the end")
    }

    @Test fun levelIsSilenceAtZeroAndCapsAtOne() {
        assertEquals(0f, WhisperSession.levelOf(FloatArray(10)))
        assertEquals(1f, WhisperSession.levelOf(FloatArray(10) { 0.9f }))
        assertEquals(0f, WhisperSession.levelOf(FloatArray(0)))
    }
}
