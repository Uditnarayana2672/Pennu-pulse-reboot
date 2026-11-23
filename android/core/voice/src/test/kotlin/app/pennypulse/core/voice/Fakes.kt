package app.pennypulse.core.voice

/**
 * A scripted microphone. Each entry is one 100 ms chunk: a loudness (0 = silence) or an error code.
 * After the script ends, reads keep returning silence until the session stops it.
 */
internal class FakeAudio(private val script: List<Float>, private val startOk: Boolean = true) : AudioSource {
    private var i = 0
    var started = false
    var stopped = false
    var released = false
    var lastBuffer: FloatArray? = null

    override fun start(): Boolean = startOk.also { started = it }

    override fun read(buffer: FloatArray): Int {
        lastBuffer = buffer
        val step = if (i < script.size) script[i++] else 0f
        if (step < 0f) return step.toInt()
        buffer.fill(step)
        return buffer.size
    }

    override fun stop() {
        stopped = true
    }

    override fun release() {
        released = true
    }

    companion object {
        /** [seconds] of speech (loudness 0.1), as 100 ms chunks. */
        fun speech(seconds: Double) = List((seconds * 10).toInt()) { 0.1f }
        fun silence(seconds: Double) = List((seconds * 10).toInt()) { 0f }
    }
}

/** Speech is "any chunk louder than 0.01". A segment closes when the speech ends or on flush. */
internal class FakeDetector : SpeechDetector {
    private var open = ArrayList<Float>()
    private val done = ArrayList<FloatArray>()
    private var speech = false
    var resets = 0

    override fun accept(samples: FloatArray) {
        speech = samples.isNotEmpty() && samples[0] > LOUD
        if (speech) {
            open.addAll(samples.toList())
        } else if (open.isNotEmpty()) {
            closeSegment()
        }
    }

    override fun isSpeech() = speech
    override fun takeSegments(): List<FloatArray> = done.toList().also { done.clear() }
    override fun flush() {
        if (open.isNotEmpty()) closeSegment()
    }

    override fun reset() {
        open = ArrayList()
        done.clear()
        speech = false
        resets++
    }

    private fun closeSegment() {
        done += open.toFloatArray()
        open = ArrayList()
    }

    private companion object {
        const val LOUD = 0.01f
    }
}

/** Answers with the next scripted text, or throws. */
internal class FakeTranscriber(private val answers: List<String>, private val fails: Boolean = false) : Transcriber {
    var calls = 0
    val languages = ArrayList<String?>()
    val sizes = ArrayList<Int>()

    override fun transcribe(samples: FloatArray, language: String?): String {
        if (fails) error("boom")
        languages += language
        sizes += samples.size
        return answers[calls++ % answers.size]
    }
}

internal class FakeEngine(override val transcriber: Transcriber, override val detector: SpeechDetector = FakeDetector()) : WhisperEngine {
    var closed = false
    override fun close() {
        closed = true
    }
}
