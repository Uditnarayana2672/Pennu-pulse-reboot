package app.pennypulse.core.voice

import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.EngineChooser
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechErrorKind
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.VoiceInstallState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * The one [SpeechInput] the app binds (S8-C3): asks [EngineChooser] on every session and hands over to Whisper or to the Android
 * on-device recogniser. The gate, the install state and the microphone are asked fresh each time, so a config change or a new
 * download takes effect on the next tap with no restart.
 */
class RoutingSpeechInput(
    private val whisper: SpeechInput,
    private val android: SpeechInput,
    private val gate: () -> GateDecision,
    private val installState: () -> VoiceInstallState,
    private val hasMicPermission: () -> Boolean,
) : SpeechInput,
    SpeechRoute {
    override suspend fun choose(language: String?): EngineChoice =
        EngineChooser.choose(gate(), installState(), android.availability(language), hasMicPermission())

    override suspend fun availability(language: String?): SpeechAvailability =
        when (val choice = choose(language)) {
            is EngineChoice.Use -> SpeechAvailability.READY
            is EngineChoice.AskPermission -> SpeechAvailability.NO_PERMISSION
            EngineChoice.NotAvailable -> android.availability(language).takeIf { it != SpeechAvailability.READY && it != SpeechAvailability.NO_PERMISSION }
                ?: SpeechAvailability.NO_ON_DEVICE_RECOGNIZER
        }

    override fun listen(config: ListenConfig): Flow<SpeechEvent> =
        flow {
            when (val choice = choose(config.language)) {
                is EngineChoice.Use -> emitAll(engine(choice.engine).listen(config))
                is EngineChoice.AskPermission -> {
                    emit(SpeechEvent.Error(SpeechErrorKind.PERMISSION_DENIED))
                    emit(SpeechEvent.Ended)
                }
                EngineChoice.NotAvailable -> {
                    emit(SpeechEvent.Error(SpeechErrorKind.NOT_AVAILABLE))
                    emit(SpeechEvent.Ended)
                }
            }
        }

    override fun stop() {
        whisper.stop()
        android.stop()
    }

    private fun engine(e: SpeechEngine): SpeechInput = if (e == SpeechEngine.WHISPER_LOCAL) whisper else android
}
