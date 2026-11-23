package app.pennypulse.core.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder

/**
 * The microphone as 16 kHz mono float PCM, held in memory only (S8-C2): nothing here writes a file.
 * Audio focus is taken for the session; losing it (a call, another app) ends reads with [AudioSource.INTERRUPTED],
 * and so does a dead or silenced recorder (headset change, another app taking the mic).
 */
internal class AndroidAudioSource(context: Context) : AudioSource {
    private val audioManager = context.getSystemService(AudioManager::class.java)

    @Volatile private var focusLost = false
    private var record: AudioRecord? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) focusLost = true
    }
    private val focusRequest: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setOnAudioFocusChangeListener(focusListener)
        .build()

    @SuppressLint("MissingPermission") // The caller checks RECORD_AUDIO first (SherpaWhisperSpeechInput.availability).
    override fun start(): Boolean {
        focusLost = false
        val min = AudioRecord.getMinBufferSize(AudioSource.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        if (min <= 0) return false
        // About 4 s of float samples, so a slow moment on the host thread does not drop audio.
        val bytes = maxOf(min, AudioSource.SAMPLE_RATE * FLOAT_BYTES * BUFFER_SECONDS)
        val rec = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(AudioSource.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(bytes)
                .build()
        } catch (ignored: UnsupportedOperationException) {
            return false
        } catch (ignored: IllegalArgumentException) {
            return false
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }
        audioManager.requestAudioFocus(focusRequest)
        return try {
            rec.startRecording()
            record = rec
            rec.recordingState == AudioRecord.RECORDSTATE_RECORDING
        } catch (ignored: IllegalStateException) {
            rec.release()
            audioManager.abandonAudioFocusRequest(focusRequest)
            false
        }
    }

    override fun read(buffer: FloatArray): Int {
        val rec = record ?: return AudioSource.FAILED
        if (focusLost) return AudioSource.INTERRUPTED
        val n = rec.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
        return if (n < 0) AudioSource.INTERRUPTED else n
    }

    override fun stop() {
        record?.let { runCatching { it.stop() } }
    }

    override fun release() {
        record?.release()
        record = null
        audioManager.abandonAudioFocusRequest(focusRequest)
    }

    private companion object {
        const val FLOAT_BYTES = 4
        const val BUFFER_SECONDS = 4
    }
}
