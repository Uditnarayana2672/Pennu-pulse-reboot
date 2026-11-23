package app.pennypulse.core.voice

import java.io.File

/** Where the installed voice model files are (filled by the installer in Part C, from the manifest). */
data class VoiceModelFiles(val encoder: File, val decoder: File, val tokens: File, val vad: File)

/** Microphone permission, read at the moment it matters. Small so the JVM tests can fake it. */
fun interface MicPermission {
    fun granted(): Boolean
}

/** 16 kHz mono float PCM, in memory only (S8-C2). */
internal interface AudioSource {
    /** False when the microphone could not be opened. */
    fun start(): Boolean

    /** Blocks for a short while. Returns the sample count, or [INTERRUPTED] / [FAILED]. */
    fun read(buffer: FloatArray): Int
    fun stop()
    fun release()

    companion object {
        const val INTERRUPTED = -1
        const val FAILED = -2
        const val SAMPLE_RATE = 16_000
    }
}

/** Voice activity detection over the audio stream (Silero in production). One instance serves one session at a time. */
internal interface SpeechDetector {
    fun accept(samples: FloatArray)
    fun isSpeech(): Boolean

    /** Completed speech segments, each at most 30 s. Each is returned once. */
    fun takeSegments(): List<FloatArray>

    /** End of audio: close any speech still open so it shows up in [takeSegments]. */
    fun flush()
    fun reset()
}

internal fun interface Transcriber {
    /** Blocking. [language] is a short tag or null for auto-detect. */
    fun transcribe(samples: FloatArray, language: String?): String
}

/** The loaded Whisper side: recogniser and VAD. Closing frees the native memory. */
internal interface WhisperEngine : AutoCloseable {
    val transcriber: Transcriber
    val detector: SpeechDetector
}
