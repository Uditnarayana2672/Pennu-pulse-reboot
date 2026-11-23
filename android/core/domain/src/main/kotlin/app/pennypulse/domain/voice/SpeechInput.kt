package app.pennypulse.domain.voice

import kotlinx.coroutines.flow.Flow

/** Which engine turned speech into text. Both run on the phone; audio never leaves it (S8-C2). */
enum class SpeechEngine { WHISPER_LOCAL, ANDROID_ON_DEVICE }

/** Whether a listening session could start right now (LLD 10 §2). */
enum class SpeechAvailability { READY, LANGUAGE_PACK_MISSING, NO_ON_DEVICE_RECOGNIZER, NO_PERMISSION, MODEL_NOT_INSTALLED }

/**
 * One listening session. [language] is a short tag ("en", "hi") from the app's language setting, or null to auto-detect.
 * The limits are data so a config change can move them (S8-C15); the defaults are LLD 10 §3 and S8-C8.
 */
data class ListenConfig(val language: String? = null, val maxSeconds: Int = 60, val silenceStopMillis: Int = 1_500, val noSpeechMillis: Int = 6_000)

enum class SpeechErrorKind {
    /** Microphone permission missing or taken back. */
    PERMISSION_DENIED,

    /** Nothing was said before the no-speech limit, or the result was filtered as silence (S8-C8). */
    NOTHING_HEARD,

    /** A call, another app or a headset change cut the session; words so far were already sent as Partial. */
    INTERRUPTED,

    /** The engine failed to load or run. */
    ENGINE_FAILED,
    NOT_AVAILABLE,
}

sealed interface SpeechEvent {
    data object Ready : SpeechEvent

    /** Loudness 0.0 to 1.0, for the level meter. */
    data class Level(val rms: Float) : SpeechEvent

    /** Words so far. Only the Android route sends these; Whisper has none (Phase 0 answer e). */
    data class Partial(val text: String) : SpeechEvent
    data class Final(val text: String, val engine: SpeechEngine) : SpeechEvent
    data class Error(val kind: SpeechErrorKind) : SpeechEvent
    data object Ended : SpeechEvent
}

/** Port (LLD 10 §2): speech in, text out. Feature modules only see this; adapters live in :core:voice. */
interface SpeechInput {
    suspend fun availability(language: String?): SpeechAvailability
    fun listen(config: ListenConfig): Flow<SpeechEvent>
    fun stop()
}

/**
 * Port: which engine a tap on the mic would use right now (S8-C3), so the UI can show the chip, ask for the microphone or send the
 * person to the Voice model screen before it listens. A separate port, so [SpeechInput] stays as it was.
 */
fun interface SpeechRoute {
    suspend fun choose(language: String?): EngineChoice
}
