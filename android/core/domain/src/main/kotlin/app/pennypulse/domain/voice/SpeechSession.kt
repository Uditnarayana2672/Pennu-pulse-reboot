package app.pennypulse.domain.voice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the mic's UI shows for one listening session (LLD 10 §3). The logger strip, the composer and the Speak overlay all read this. */
sealed interface SpeechUi {
    data object Idle : SpeechUi

    /** [engine] shows as the chip. [partial] is empty on the Whisper route (no live words, Phase 0 answer e). [level] is 0.0 to 1.0. */
    data class Listening(val engine: SpeechEngine, val level: Float = 0f, val partial: String = "") : SpeechUi

    /** Words are in. The caller sends them like typed text; the session is over. */
    data class Done(val text: String, val engine: SpeechEngine) : SpeechUi

    /** The microphone is not allowed yet: the screen asks, then calls [SpeechSession.permissionResult]. */
    data class NeedsPermission(val engine: SpeechEngine) : SpeechUi

    /** The permission was refused. [forever] means the system will not ask again: only the app's settings can fix it. */
    data class PermissionDenied(val forever: Boolean) : SpeechUi

    data object NothingHeard : SpeechUi

    /** A call, another app or a headset change cut it. [words] are what was heard so far (may be empty): Send or Try again. */
    data class Interrupted(val words: String) : SpeechUi

    /** Neither engine can listen: the mic opens the Voice model screen. */
    data object NotAvailable : SpeechUi

    data object Failed : SpeechUi
}

/**
 * One mic session as UI state (S8-C8, S8-C10). Pure: events in, [SpeechUi] out. It never cleans the text (S8-C11, the normalisers read it
 * as spoken) and holds nothing after [cancel] or a result. A late event from a cancelled session is ignored.
 */
class SpeechSession(
    private val input: SpeechInput,
    private val route: SpeechRoute,
    private val scope: CoroutineScope,
    private val config: () -> ListenConfig = { ListenConfig() },
) {
    private val flow = MutableStateFlow<SpeechUi>(SpeechUi.Idle)
    val state: StateFlow<SpeechUi> = flow

    private var job: Job? = null

    /** Asks the router which engine to use, then listens. A missing permission is asked for first, never at app start. */
    fun start() {
        if (flow.value is SpeechUi.Listening) return
        job?.cancel()
        job = scope.launch {
            when (val choice = route.choose(config().language)) {
                EngineChoice.NotAvailable -> flow.value = SpeechUi.NotAvailable
                is EngineChoice.AskPermission -> flow.value = SpeechUi.NeedsPermission(choice.engine)
                is EngineChoice.Use -> listen(choice.engine)
            }
        }
    }

    /** The screen's answer to the system permission dialog. */
    fun permissionResult(granted: Boolean, forever: Boolean = false) {
        if (granted) start() else flow.value = SpeechUi.PermissionDenied(forever)
    }

    /** Stop listening and use what was heard (Send, release, silence): the engine then sends its final text. */
    fun stop() = input.stop()

    /** Throw the session away: no text is produced and the state is back to idle. */
    fun cancel() {
        job?.cancel()
        input.stop()
        flow.value = SpeechUi.Idle
    }

    /** After the caller has used a result (or dismissed a message). */
    fun reset() {
        job?.cancel()
        flow.value = SpeechUi.Idle
    }

    private suspend fun listen(engine: SpeechEngine) {
        var heard = ""
        flow.value = SpeechUi.Listening(engine)
        input.listen(config()).collect { event ->
            val now = flow.value
            when (event) {
                SpeechEvent.Ready -> flow.value = SpeechUi.Listening(engine)
                is SpeechEvent.Level -> if (now is SpeechUi.Listening) flow.value = now.copy(level = event.rms.coerceIn(0f, 1f))
                is SpeechEvent.Partial -> {
                    heard = event.text
                    if (now is SpeechUi.Listening) flow.value = now.copy(partial = event.text)
                }
                is SpeechEvent.Final -> flow.value = SpeechUi.Done(event.text, event.engine)
                is SpeechEvent.Error -> flow.value = failure(event.kind, heard)
                SpeechEvent.Ended -> if (flow.value is SpeechUi.Listening) flow.value = SpeechUi.NothingHeard
            }
        }
    }

    private fun failure(kind: SpeechErrorKind, heard: String): SpeechUi =
        when (kind) {
            SpeechErrorKind.PERMISSION_DENIED -> SpeechUi.PermissionDenied(forever = false)
            SpeechErrorKind.NOTHING_HEARD -> SpeechUi.NothingHeard
            SpeechErrorKind.INTERRUPTED -> SpeechUi.Interrupted(heard)
            SpeechErrorKind.NOT_AVAILABLE -> SpeechUi.NotAvailable
            SpeechErrorKind.ENGINE_FAILED -> SpeechUi.Failed
        }
}
