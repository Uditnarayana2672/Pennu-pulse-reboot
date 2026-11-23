package app.pennypulse.core.voice

import android.content.Context
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechErrorKind
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow

/**
 * The model holder for the voice model (S8-C7), shared by the adapter and the app wiring. [modelFiles] returns the installed
 * files, or null when there is no model or the gate says no: it is asked on every load, so a config change takes effect
 * on the next use without deleting the file (Part C4).
 */
class VoiceHost internal constructor(scope: CoroutineScope, idleMillis: Long, loader: () -> WhisperEngine?) {
    constructor(scope: CoroutineScope, modelFiles: () -> VoiceModelFiles?) : this(
        scope,
        IDLE_MILLIS,
        { modelFiles()?.let { files -> runCatching { SherpaEngine.load(files) }.getOrNull() } },
    )

    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "pp-voice") }.asCoroutineDispatcher()
    internal val holder = IdleHolder(scope, dispatcher, idleMillis, loader)

    val isLoaded: Boolean get() = holder.isLoaded

    /** Unload now. The app wiring calls this before the local understanding model loads (never both resident, S8-C7). */
    suspend fun release() = holder.release()

    /** From Application/Activity onTrimMemory: unload from RUNNING_LOW (level 10) upward. */
    fun onTrimMemory(level: Int) {
        if (level >= TRIM_RUNNING_LOW) holder.releaseAsync()
    }

    private companion object {
        const val IDLE_MILLIS = 120_000L
        const val TRIM_RUNNING_LOW = 10 // ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
    }
}

/** Whisper tiny by sherpa-onnx, on the phone (S8-C2, S8-C3). Chosen by EngineChooser when the model is installed and allowed. */
class SherpaWhisperSpeechInput internal constructor(
    private val host: VoiceHost,
    private val micPermission: MicPermission,
    private val modelInstalled: () -> Boolean,
    private val audioFactory: () -> AudioSource,
) : SpeechInput {
    constructor(context: Context, host: VoiceHost, modelInstalled: () -> Boolean) : this(
        host,
        MicPermission {
            context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        },
        modelInstalled,
        { AndroidAudioSource(context.applicationContext) },
    )

    @Volatile private var stopFlag = false

    override suspend fun availability(language: String?): SpeechAvailability = when {
        !micPermission.granted() -> SpeechAvailability.NO_PERMISSION
        !modelInstalled() -> SpeechAvailability.MODEL_NOT_INSTALLED
        else -> SpeechAvailability.READY
    }

    override fun listen(config: ListenConfig): Flow<SpeechEvent> = channelFlow {
        if (!micPermission.granted()) {
            send(SpeechEvent.Error(SpeechErrorKind.PERMISSION_DENIED))
            send(SpeechEvent.Ended)
            return@channelFlow
        }
        stopFlag = false
        val ran = host.holder.use { engine ->
            WhisperSession(audioFactory(), engine) { stopFlag }.run(config).collect { send(it) }
        }
        if (ran == null) {
            send(SpeechEvent.Error(SpeechErrorKind.NOT_AVAILABLE))
            send(SpeechEvent.Ended)
        }
    }

    override fun stop() {
        stopFlag = true
    }
}
