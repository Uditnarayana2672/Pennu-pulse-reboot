package app.pennypulse.core.voice

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.voice.VoiceSelfTestClip
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** One self-test clip on disk (shipped inside the model download, never in the APK) and what it must say. */
data class VoiceSelfTestInput(val clip: VoiceSelfTestClip, val file: File)

/** Port: loads the model at [files], runs the clips, frees it. The installer calls it after the hashes match and before the model is used. */
fun interface VoiceSelfTester {
    suspend fun run(files: VoiceModelFiles, clips: List<VoiceSelfTestInput>): PennyResult<VoiceSelfTestReport>
}

/** The bar (S8-C6, Part C3): every amount right (money is never guessed), most words right, and decoding faster than the audio plays. */
data class VoiceSelfTestLimits(val maxWordErrorPermille: Int = 300, val maxRealTimeFactorPermille: Int = 1_000)

/** Pure: scores what a [Transcriber] says for clips against the expected text. Time is injected (nanoseconds). */
internal class VoiceSelfTestRunner(private val nanoTime: () -> Long, private val limits: VoiceSelfTestLimits = VoiceSelfTestLimits()) {
    fun run(clips: List<Pair<VoiceSelfTestClip, FloatArray>>, transcriber: Transcriber): VoiceSelfTestReport {
        var edits = 0
        var words = 0
        var amountClips = 0
        var amountsRight = 0
        var decodeNanos = 0L
        var audioNanos = 0L
        for ((clip, samples) in clips) {
            val start = nanoTime()
            val said = transcriber.transcribe(samples, null)
            decodeNanos += nanoTime() - start
            audioNanos += samples.size * NANOS_PER_SECOND / AudioSource.SAMPLE_RATE
            val expected = tokens(clip.expectedText)
            edits += editDistance(expected, tokens(said))
            words += expected.size
            val wantedNumbers = numbers(clip.expectedText)
            if (wantedNumbers.isNotEmpty()) {
                amountClips++
                if (numbers(said).containsAll(wantedNumbers)) amountsRight++
            }
        }
        val wer = if (words == 0) 0 else edits * THOUSAND / words
        val rtf = if (audioNanos == 0L) 0 else (decodeNanos * THOUSAND / audioNanos).toInt()
        val passed = amountsRight == amountClips && wer <= limits.maxWordErrorPermille && rtf <= limits.maxRealTimeFactorPermille
        return VoiceSelfTestReport(clips.size, amountClips, amountsRight, wer, rtf, passed)
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000L
        const val THOUSAND = 1_000

        /** Lower case words; letters, digits and the combining marks of Devanagari stay, "1,250" becomes "1250". */
        fun tokens(text: String): List<String> {
            val joined = text.replace(Regex("(?<=\\d),(?=\\d)"), "").lowercase()
            val cleaned = joined.map { c -> if (c.isLetterOrDigit() || isMark(c)) c else ' ' }.joinToString("")
            return cleaned.split(' ').filter { it.isNotEmpty() }
        }

        fun isMark(c: Char): Boolean {
            val t = Character.getType(c)
            return t == Character.NON_SPACING_MARK.toInt() || t == Character.COMBINING_SPACING_MARK.toInt()
        }

        fun numbers(text: String): Set<String> = tokens(text).filter { w -> w.all { it.isDigit() } }.toSet()

        fun editDistance(a: List<String>, b: List<String>): Int {
            var prev = IntArray(b.size + 1) { it }
            for (i in 1..a.size) {
                val cur = IntArray(b.size + 1).also { it[0] = i }
                for (j in 1..b.size) {
                    cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                }
                prev = cur
            }
            return prev[b.size]
        }
    }
}

/** RIFF/WAVE, PCM 16-bit, mono, 16 kHz: the one format the self-test clips use. Anything else is null, never guessed. */
internal object WavReader {
    private const val HEADER = 12
    private const val PCM = 1
    private const val BITS = 16
    private const val FMT_MIN = 16
    private const val SHORT_MAX = 32_768f

    fun read(bytes: ByteArray): FloatArray? {
        if (bytes.size < HEADER || String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" || String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return null
        var pos = HEADER
        var formatOk = false
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = le32(bytes, pos + 4)
            val body = pos + 8
            if (size < 0) return null
            when (id) {
                "fmt " -> {
                    if (size < FMT_MIN || body + FMT_MIN > bytes.size) return null
                    formatOk = le16(bytes, body) == PCM &&
                        le16(bytes, body + 2) == 1 &&
                        le32(bytes, body + 4) == AudioSource.SAMPLE_RATE &&
                        le16(bytes, body + 14) == BITS
                }
                "data" -> {
                    if (!formatOk) return null
                    val end = minOf(bytes.size.toLong(), body.toLong() + size).toInt()
                    val count = (end - body) / 2
                    return FloatArray(count) { i -> le16s(bytes, body + 2 * i) / SHORT_MAX }
                }
            }
            val next = body.toLong() + size + (size and 1)
            if (next > bytes.size) return null
            pos = next.toInt()
        }
        return null
    }

    private fun le16(b: ByteArray, i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
    private fun le16s(b: ByteArray, i: Int) = le16(b, i).toShort().toInt()
    private fun le32(b: ByteArray, i: Int) = le16(b, i) or (le16(b, i + 2) shl 16)
}

/**
 * The real self-test: loads the new model by itself (the old one is released first, never two resident), decodes each clip, frees it.
 * Runs on [dispatcher], a thread of its own, because the native model is not shared between threads.
 */
class SherpaSelfTester(private val dispatcher: CoroutineDispatcher, private val nanoTime: () -> Long, limits: VoiceSelfTestLimits = VoiceSelfTestLimits()) :
    VoiceSelfTester {
    private val runner = VoiceSelfTestRunner(nanoTime, limits)

    override suspend fun run(files: VoiceModelFiles, clips: List<VoiceSelfTestInput>): PennyResult<VoiceSelfTestReport> =
        withContext(dispatcher) {
            val audio = clips.map { input ->
                val samples = runCatching { WavReader.read(input.file.readBytes()) }.getOrNull()
                    ?: return@withContext PennyResult.Err(PennyError.Unexpected(VoiceInstallReason.BAD_CLIP))
                input.clip to samples
            }
            val engine = runCatching { SherpaEngine.load(files) }.getOrNull()
                ?: return@withContext PennyResult.Err(PennyError.Unexpected(VoiceInstallReason.LOAD_FAILED))
            try {
                PennyResult.Ok(runner.run(audio, engine.transcriber))
            } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
                PennyResult.Err(PennyError.Unexpected(VoiceInstallReason.CRASHED))
            } finally {
                engine.close()
            }
        }
}
