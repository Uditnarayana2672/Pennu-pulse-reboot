package app.pennypulse.domain.voice

import app.pennypulse.domain.gate.GateDecision

/** Where the downloaded voice model is in its life (the install machine's states, Part C). */
enum class VoiceInstallState {
    NOT_INSTALLED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    SELF_TEST,

    /** Passed its self-test. */
    READY,

    /** Installed but slow or wrong in the self-test: Android is preferred when it is available. */
    MARGINAL,

    /** A new version is installing; the old one keeps working until the new one passes. */
    UPDATING,
    FAILED,
}

sealed interface EngineChoice {
    /** Start listening with this engine. */
    data class Use(val engine: SpeechEngine) : EngineChoice

    /** An engine would work, but the microphone permission is not granted yet: ask now (S8-C10). */
    data class AskPermission(val engine: SpeechEngine) : EngineChoice

    /** Neither engine: the mic opens the Voice model screen. */
    data object NotAvailable : EngineChoice
}

/**
 * S8-C3, pure. Order: Whisper installed and allowed, else Android on-device ready, else not available.
 * A MARGINAL or UPDATING model still counts as installed, but a MARGINAL model yields to Android when Android is ready.
 * Only [GateDecision.Allowed] lets Whisper run (voice_local). The Android route is never gated (S8-C4).
 */
object EngineChooser {
    fun choose(
        voiceLocalGate: GateDecision,
        install: VoiceInstallState,
        android: SpeechAvailability,
        hasMicPermission: Boolean,
    ): EngineChoice {
        val androidReady = android == SpeechAvailability.READY || android == SpeechAvailability.NO_PERMISSION
        val whisperUsable = voiceLocalGate is GateDecision.Allowed &&
            (install == VoiceInstallState.READY || install == VoiceInstallState.MARGINAL || install == VoiceInstallState.UPDATING)
        val engine = when {
            whisperUsable && !(install == VoiceInstallState.MARGINAL && androidReady) -> SpeechEngine.WHISPER_LOCAL
            androidReady -> SpeechEngine.ANDROID_ON_DEVICE
            else -> return EngineChoice.NotAvailable
        }
        return if (hasMicPermission) EngineChoice.Use(engine) else EngineChoice.AskPermission(engine)
    }
}
