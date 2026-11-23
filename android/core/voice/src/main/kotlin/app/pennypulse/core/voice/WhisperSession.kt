package app.pennypulse.core.voice

import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechErrorKind
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.TranscriptFilter
import app.pennypulse.domain.voice.TranscriptVerdict
import kotlin.math.sqrt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * One Whisper listening session (LLD 10 §3, S8-C8). Pure logic over small interfaces, so it is tested on the JVM with fakes.
 *
 * Time is counted in audio samples, not read from a clock: 1.5 s of silence is 24 000 quiet samples. Speech is cut into
 * segments by the VAD (each at most 30 s); they are transcribed once listening ends, so decoding never starves the microphone.
 * Every exit clears the buffers (S8-C2).
 */
internal class WhisperSession(private val audio: AudioSource, private val engine: WhisperEngine, private val stopRequested: () -> Boolean) {
    private enum class End { STOPPED, INTERRUPTED, NOTHING_HEARD }

    fun run(config: ListenConfig): Flow<SpeechEvent> = flow {
        val segments = ArrayList<FloatArray>()
        try {
            engine.detector.reset()
            if (!audio.start()) {
                emit(SpeechEvent.Error(SpeechErrorKind.ENGINE_FAILED))
                emit(SpeechEvent.Ended)
                return@flow
            }
            emit(SpeechEvent.Ready)
            val end = listen(config, segments) { emit(it) }
            audio.stop()
            if (end == End.NOTHING_HEARD) {
                emit(SpeechEvent.Error(SpeechErrorKind.NOTHING_HEARD))
            } else {
                engine.detector.flush()
                segments += engine.detector.takeSegments()
                emitResult(end, config, segments) { emit(it) }
            }
            emit(SpeechEvent.Ended)
        } finally {
            segments.forEach { it.fill(0f) }
            segments.clear()
            engine.detector.reset()
            audio.release()
        }
    }

    /** Reads the microphone until a stop condition (S8-C8) and collects the speech segments. Time is counted in samples. */
    private suspend fun listen(config: ListenConfig, segments: MutableList<FloatArray>, emit: suspend (SpeechEvent) -> Unit): End {
        val detector = engine.detector
        val buffer = FloatArray(CHUNK)
        val perMs = AudioSource.SAMPLE_RATE / MS
        val maxSamples = config.maxSeconds.toLong() * AudioSource.SAMPLE_RATE
        var elapsed = 0L
        var lastSpeechAt = 0L
        var heard = false
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                if (stopRequested()) return End.STOPPED
                val n = audio.read(buffer)
                if (n < 0) return End.INTERRUPTED
                if (n == 0) continue
                val chunk = if (n == buffer.size) buffer else buffer.copyOf(n)
                emit(SpeechEvent.Level(levelOf(chunk)))
                detector.accept(chunk)
                elapsed += n
                if (detector.isSpeech()) {
                    heard = true
                    lastSpeechAt = elapsed
                }
                val done = detector.takeSegments()
                if (done.isNotEmpty()) heard = true
                segments += done

                val silentFor = elapsed - lastSpeechAt
                when {
                    elapsed >= maxSamples -> return End.STOPPED
                    heard && silentFor >= config.silenceStopMillis.toLong() * perMs -> return End.STOPPED
                    !heard && elapsed >= config.noSpeechMillis.toLong() * perMs -> return End.NOTHING_HEARD
                }
            }
        } finally {
            buffer.fill(0f)
        }
    }

    private suspend fun emitResult(end: End, config: ListenConfig, segments: List<FloatArray>, emit: suspend (SpeechEvent) -> Unit) {
        val text = runCatching {
            segments.map { engine.transcriber.transcribe(it, config.language).trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        }.getOrElse {
            currentCoroutineContext().ensureActive()
            emit(SpeechEvent.Error(SpeechErrorKind.ENGINE_FAILED))
            return
        }
        val verdict = TranscriptFilter.check(text)
        when {
            // A cut session keeps the words so far (S8-C8). A cut with nothing real heard is just a cut.
            end == End.INTERRUPTED -> {
                if (verdict is TranscriptVerdict.Heard) emit(SpeechEvent.Partial(verdict.text))
                emit(SpeechEvent.Error(SpeechErrorKind.INTERRUPTED))
            }
            verdict is TranscriptVerdict.Heard -> emit(SpeechEvent.Final(verdict.text, SpeechEngine.WHISPER_LOCAL))
            else -> emit(SpeechEvent.Error(SpeechErrorKind.NOTHING_HEARD))
        }
    }

    internal companion object {
        const val CHUNK = 1_600 // 100 ms at 16 kHz
        private const val MS = 1_000
        private const val LEVEL_GAIN = 4f

        /** Loudness 0..1 for the meter: speech sits around 0.05 to 0.25 RMS, so it is scaled up. */
        fun levelOf(samples: FloatArray): Float {
            if (samples.isEmpty()) return 0f
            var sum = 0.0
            for (s in samples) sum += s * s
            return (sqrt(sum / samples.size).toFloat() * LEVEL_GAIN).coerceIn(0f, 1f)
        }
    }
}
