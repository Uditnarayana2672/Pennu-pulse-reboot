package app.pennypulse.domain.voice

import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.chat.Trace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Why a spoken message was not understood: the same gates as typed chat, worded by the screen. */
enum class VoiceBlock { SIGN_IN, CLOUD_NOTICE, LOCKED, LIMIT, OFFLINE, BUSY, UNAVAILABLE, APP_LOCKED, OTHER }

/**
 * A spoken question on its way to a new chat (LLD 22 §13): the [text] as heard, what was already [understood] of its questions, and
 * the [requestId] that understanding ran under, so the chat neither asks the model to read it again nor counts it twice.
 */
data class SpokenQuestion(val text: String, val understood: Understanding, val requestId: String)

sealed interface VoiceIntakeResult {
    val trace: Trace?

    /**
     * [rows] entries went into the review form as a voice batch. One row fills the logger, several open the form (PP-D66). A
     * [question] said with them is asked in chat once the form is saved or discarded (PP-D42).
     */
    data class Proposed(val rows: Int, override val trace: Trace? = null, val question: SpokenQuestion? = null) : VoiceIntakeResult

    /** The words were a question and nothing else: it is asked in a new chat. */
    data class Question(val question: SpokenQuestion, override val trace: Trace? = null) : VoiceIntakeResult

    /** The words were a question, and this is the answer. */
    data class Replied(val text: String, override val trace: Trace? = null) : VoiceIntakeResult

    data class Blocked(val why: VoiceBlock, override val trace: Trace? = null) : VoiceIntakeResult

    /** Nothing in the words was an entry or a question Penny could use. */
    data class NothingUnderstood(override val trace: Trace? = null) : VoiceIntakeResult
}

/**
 * Port: spoken words in, exactly like typed text but marked Channel.VOICE (S8-C9): every gate applies and nothing is written, rows wait
 * in the review form. Implemented over a second harness whose rows are `voice` batches, so the review form picks them up.
 */
fun interface VoiceIntake {
    suspend fun submit(text: String): VoiceIntakeResult
}

/** One mic session as the logger and the Speak overlay see it: listening, then understanding, then a result. */
sealed interface VoiceEntryUi {
    data class Speech(val ui: SpeechUi) : VoiceEntryUi

    /** The words are with the harness. */
    data class Understanding(val text: String, val engine: SpeechEngine) : VoiceEntryUi

    data class Finished(val text: String, val result: VoiceIntakeResult) : VoiceEntryUi
}

/**
 * [SpeechSession] then [VoiceIntake]. Pure, so the logger, the Speak overlay and their tests share one flow. [sendWords] sends what an
 * interruption kept ("Send what I heard"). A late result from a cancelled session is ignored.
 */
class VoiceEntrySession(private val speech: SpeechSession, private val intake: VoiceIntake, private val scope: CoroutineScope) {
    private val flow = MutableStateFlow<VoiceEntryUi>(VoiceEntryUi.Speech(SpeechUi.Idle))
    val state: StateFlow<VoiceEntryUi> = flow

    private var submitJob: Job? = null

    init {
        scope.launch {
            speech.state.collect { ui ->
                if (flow.value is VoiceEntryUi.Speech || ui !is SpeechUi.Idle) {
                    if (ui is SpeechUi.Done) {
                        submit(ui.text, ui.engine)
                    } else if (flow.value !is VoiceEntryUi.Understanding) {
                        flow.value = VoiceEntryUi.Speech(ui)
                    }
                }
            }
        }
    }

    fun start() {
        submitJob?.cancel()
        speech.start()
    }

    fun permissionResult(granted: Boolean, forever: Boolean = false) = speech.permissionResult(granted, forever)

    fun stop() = speech.stop()

    fun cancel() {
        submitJob?.cancel()
        speech.cancel()
        flow.value = VoiceEntryUi.Speech(SpeechUi.Idle)
    }

    /** Back to idle after the caller used the result or the person dismissed a message. */
    fun reset() {
        submitJob?.cancel()
        speech.reset()
        flow.value = VoiceEntryUi.Speech(SpeechUi.Idle)
    }

    /** Sends words the person chose to keep (an interruption's words). */
    fun sendWords(text: String) = submit(text, SpeechEngine.WHISPER_LOCAL)

    private fun submit(text: String, engine: SpeechEngine) {
        flow.value = VoiceEntryUi.Understanding(text, engine)
        submitJob?.cancel()
        submitJob = scope.launch {
            val result = intake.submit(text)
            flow.value = VoiceEntryUi.Finished(text, result)
        }
    }
}
