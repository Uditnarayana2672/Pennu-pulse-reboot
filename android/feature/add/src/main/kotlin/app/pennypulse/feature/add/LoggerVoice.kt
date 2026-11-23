package app.pennypulse.feature.add

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.ui.components.ListeningStrip
import app.pennypulse.core.ui.components.SpeechNotice
import app.pennypulse.core.ui.components.VoiceNotice
import app.pennypulse.core.ui.components.VoiceResultNotice
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.SpeechSession
import app.pennypulse.domain.voice.SpeechUi
import app.pennypulse.domain.voice.VoiceEntrySession
import app.pennypulse.domain.voice.VoiceEntryUi
import app.pennypulse.domain.voice.VoiceIntake
import app.pennypulse.domain.voice.VoiceIntakeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** What the logger needs from the mic (P14 E2): whether to draw it, and what the session is doing. */
data class LoggerVoice(val micShown: Boolean = false, val entry: VoiceEntryUi = VoiceEntryUi.Speech(SpeechUi.Idle)) {
    val listening: Boolean get() = (entry as? VoiceEntryUi.Speech)?.ui is SpeechUi.Listening
}

class LoggerVoiceActions(val onMic: () -> Unit = {}, val onTryAgain: () -> Unit = {}, val onSend: (String) -> Unit = {})

sealed interface LoggerVoiceEffect {
    /** Several entries: the logger closes and the review form (over the page) takes them (PP-D66). */
    data object CloseLogger : LoggerVoiceEffect

    /** Neither engine: the mic opens the Voice model screen with the comp's toast. */
    data object OpenVoiceModel : LoggerVoiceEffect
}

/**
 * The logger's mic (S8-C9). One spoken entry lands in the review machinery as a `voice` batch, which fills this logger with a short
 * flash (the review host does that); two or more close the logger and open the form. Nothing here writes a transaction.
 */
@HiltViewModel
class LoggerVoiceViewModel @Inject constructor(input: SpeechInput, private val route: SpeechRoute, intake: VoiceIntake, private val gate: FeatureGate) :
    ViewModel() {
    private val session = VoiceEntrySession(SpeechSession(input, route, viewModelScope), intake, viewModelScope)
    val entry: StateFlow<VoiceEntryUi> = session.state

    private val shown = MutableStateFlow(false)
    val micShown: StateFlow<Boolean> = shown

    private val effects = Channel<LoggerVoiceEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    init {
        viewModelScope.launch {
            session.state.collect { s ->
                when {
                    s == VoiceEntryUi.Speech(SpeechUi.NotAvailable) -> {
                        session.reset()
                        effects.send(LoggerVoiceEffect.OpenVoiceModel)
                    }
                    s is VoiceEntryUi.Finished && s.result is VoiceIntakeResult.Proposed -> {
                        val rows = (s.result as VoiceIntakeResult.Proposed).rows
                        session.reset()
                        if (rows > 1) effects.send(LoggerVoiceEffect.CloseLogger)
                    }
                }
            }
        }
    }

    /** Called when the logger opens: the mic is hidden only when no engine can listen AND the gate says Hidden (S8-C9, E2). */
    fun refresh() {
        viewModelScope.launch {
            shown.value = route.choose(null) != EngineChoice.NotAvailable || gate.canUse(FeatureKeys.VOICE_LOCAL) !is GateDecision.Hidden
        }
    }

    /** Tap: starts listening; while listening it stops and uses what was heard. */
    fun onMic() {
        if ((entry.value as? VoiceEntryUi.Speech)?.ui is SpeechUi.Listening) session.stop() else session.start()
    }

    fun permissionResult(granted: Boolean, forever: Boolean) = session.permissionResult(granted, forever)

    fun send(words: String) = session.sendWords(words)

    /** The logger closed or was left: nothing keeps listening. */
    fun cancel() = session.cancel()
}

/** The strip (or the line that replaces it) between the note row and the keypad (comp `.lglisten`, margin 0 14 12). */
@Composable
internal fun LoggerVoiceArea(voice: LoggerVoice, actions: LoggerVoiceActions) {
    val shown = voice.entry
    val content = when {
        shown is VoiceEntryUi.Speech && shown.ui is SpeechUi.Listening -> true
        shown is VoiceEntryUi.Understanding -> true
        shown is VoiceEntryUi.Speech ->
            shown.ui !is SpeechUi.Idle &&
                shown.ui !is SpeechUi.NeedsPermission &&
                shown.ui !is SpeechUi.NotAvailable &&
                shown.ui !is SpeechUi.Done
        shown is VoiceEntryUi.Finished -> shown.result !is VoiceIntakeResult.Proposed
        else -> false
    }
    if (!content) return
    Box(Modifier.padding(start = PennyTheme.spacing.s14, end = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s12)) {
        when (shown) {
            is VoiceEntryUi.Understanding -> VoiceNotice(stringResource(app.pennypulse.core.ui.R.string.ui_voice_understanding))
            is VoiceEntryUi.Finished -> VoiceResultNotice(shown.result, actions.onTryAgain)
            is VoiceEntryUi.Speech -> when (val ui = shown.ui) {
                is SpeechUi.Listening -> ListeningStrip(ui.level, ui.partial, ui.engine, actions.onMic)
                else -> SpeechNotice(ui, actions.onTryAgain, actions.onSend)
            }
        }
    }
}
