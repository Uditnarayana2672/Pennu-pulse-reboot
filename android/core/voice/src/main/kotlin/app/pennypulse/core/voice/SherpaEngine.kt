package app.pennypulse.core.voice

import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/**
 * Whisper by sherpa-onnx plus Silero VAD, loaded from files in noBackupFilesDir (never the APK). The only place that touches
 * the sherpa classes. Constructors throw on a bad file: the caller treats that as "engine failed", never as a crash.
 */
internal class SherpaEngine private constructor(private val recognizer: OfflineRecognizer, private val vad: Vad) : WhisperEngine {
    // Whisper's language hint lives in the recogniser config (S8-C11). Empty = auto-detect. Only touched when it changes.
    private var languageSet: String? = ""

    override val transcriber: Transcriber = Transcriber { samples, language ->
        val wanted = language.orEmpty()
        if (wanted != languageSet) {
            val cfg = recognizer.config
            cfg.modelConfig.whisper.language = wanted
            recognizer.setConfig(cfg)
            languageSet = wanted
        }
        val stream = recognizer.createStream()
        try {
            stream.acceptWaveform(samples, AudioSource.SAMPLE_RATE)
            recognizer.decode(stream)
            recognizer.getResult(stream).text
        } finally {
            stream.release()
        }
    }

    override val detector: SpeechDetector = object : SpeechDetector {
        override fun accept(samples: FloatArray) = vad.acceptWaveform(samples)
        override fun isSpeech(): Boolean = vad.isSpeechDetected()
        override fun takeSegments(): List<FloatArray> {
            val out = ArrayList<FloatArray>()
            while (!vad.empty()) {
                out += vad.front().samples
                vad.pop()
            }
            return out
        }
        override fun flush() = vad.flush()
        override fun reset() {
            vad.reset()
            vad.clear()
        }
    }

    override fun close() {
        recognizer.release()
        vad.release()
    }

    companion object {
        private const val THREADS = 2
        private const val VAD_THRESHOLD = 0.5f
        private const val VAD_MIN_SILENCE_S = 0.25f
        private const val VAD_MIN_SPEECH_S = 0.25f
        private const val VAD_WINDOW = 512
        private const val VAD_MAX_SPEECH_S = 30f

        fun load(files: VoiceModelFiles): SherpaEngine {
            val recognizer = OfflineRecognizer(
                config = OfflineRecognizerConfig(
                    modelConfig = OfflineModelConfig(
                        whisper = OfflineWhisperModelConfig(encoder = files.encoder.path, decoder = files.decoder.path, task = "transcribe"),
                        tokens = files.tokens.path,
                        numThreads = THREADS,
                        provider = "cpu",
                        modelType = "whisper",
                    ),
                ),
            )
            val vad = runCatching {
                Vad(
                    config = VadModelConfig(
                        sileroVadModelConfig = SileroVadModelConfig(
                            model = files.vad.path,
                            threshold = VAD_THRESHOLD,
                            minSilenceDuration = VAD_MIN_SILENCE_S,
                            minSpeechDuration = VAD_MIN_SPEECH_S,
                            windowSize = VAD_WINDOW,
                            maxSpeechDuration = VAD_MAX_SPEECH_S,
                        ),
                        sampleRate = AudioSource.SAMPLE_RATE,
                        numThreads = 1,
                    ),
                )
            }.onFailure { recognizer.release() }.getOrThrow()
            return SherpaEngine(recognizer, vad)
        }
    }
}
