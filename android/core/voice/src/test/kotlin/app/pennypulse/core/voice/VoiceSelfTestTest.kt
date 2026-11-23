package app.pennypulse.core.voice

import app.pennypulse.domain.voice.VoiceSelfTestClip
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class VoiceSelfTestTest {
    private var now = 0L
    private val second = FloatArray(16_000)
    private fun clip(expected: String) = VoiceSelfTestClip("c.wav", expected) to second

    private fun runner(decodeNanos: Long = 100_000_000L) = VoiceSelfTestRunner({ now.also { now += decodeNanos } })

    @Test fun rightWordsAndAmountsPass() {
        val r = runner().run(listOf(clip("auto 250, dinner 1,250")), { _, _ -> "Auto 250 dinner 1250." })
        assertTrue(r.passed)
        assertEquals(0, r.wordErrorPermille)
        assertEquals(1, r.amountClips)
        assertEquals(1, r.amountsRight)
    }

    @Test fun aWrongAmountFailsEvenWhenMostWordsAreRight() {
        val r = runner().run(listOf(clip("chai 20 aur samosa 30 aur dahi 40")), { _, _ -> "chai 20 aur samosa 13 aur dahi 40" })
        assertFalse(r.passed, "money is never guessed")
        assertEquals(0, r.amountsRight)
    }

    @Test fun tooManyWrongWordsFails() {
        val r = runner().run(listOf(clip("one two three four")), { _, _ -> "one" })
        assertEquals(750, r.wordErrorPermille)
        assertFalse(r.passed)
    }

    @Test fun silenceInsteadOfSpeechFails() {
        assertFalse(runner().run(listOf(clip("auto 250")), { _, _ -> "" }).passed)
    }

    @Test fun slowerThanTheAudioIsMarginal() {
        // 1 s of audio, decoded in 1.8 s
        val r = runner(decodeNanos = 1_800_000_000L).run(listOf(clip("auto 250")), { _, _ -> "auto 250" })
        assertTrue(r.realTimeFactorPermille > 1_000)
        assertFalse(r.passed)
    }

    @Test fun devanagariDigitsAndMarksSurviveScoring() {
        val r = runner().run(listOf(clip("चाय 20 रुपये")), { _, _ -> "चाय 20 रुपये" })
        assertEquals(0, r.wordErrorPermille)
        assertTrue(r.passed)
    }

    @Test fun noClipsScoreNothing() {
        val r = runner().run(emptyList(), { _, _ -> "" })
        assertEquals(0, r.clips)
    }

    private fun wav(samples: ShortArray, rate: Int = 16_000, channels: Int = 1): ByteArray {
        fun le(v: Int, n: Int) = ByteArray(n) { i -> (v shr (8 * i)).toByte() }
        val data = ByteArray(samples.size * 2) { i -> (samples[i / 2].toInt() shr (8 * (i % 2))).toByte() }
        return "RIFF".toByteArray() + le(36 + data.size, 4) + "WAVEfmt ".toByteArray() + le(16, 4) + le(1, 2) + le(channels, 2) +
            le(rate, 4) + le(rate * 2, 4) + le(2, 2) + le(16, 2) + "data".toByteArray() + le(data.size, 4) + data
    }

    @Test fun aWavFileIsReadAsFloats() {
        val out = WavReader.read(wav(shortArrayOf(0, 16_384, -32_768)))
        assertContentEquals(floatArrayOf(0f, 0.5f, -1f), out)
    }

    @Test fun anyOtherWavFormatIsNullNeverGuessed() {
        assertNull(WavReader.read(wav(shortArrayOf(1), rate = 44_100)))
        assertNull(WavReader.read(wav(shortArrayOf(1), channels = 2)))
        assertNull(WavReader.read(ByteArray(5)))
        assertNull(WavReader.read("not a wav file at all".toByteArray()))
    }
}
