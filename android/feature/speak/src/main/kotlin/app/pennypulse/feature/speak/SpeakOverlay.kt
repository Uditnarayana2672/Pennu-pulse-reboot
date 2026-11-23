package app.pennypulse.feature.speak

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.ui.R as UiR
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.EngineChip
import app.pennypulse.core.ui.components.LevelBars
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.SpeechNotice
import app.pennypulse.core.ui.components.TracePanel
import app.pennypulse.core.ui.components.VoiceNotice
import app.pennypulse.core.ui.components.VoiceResultNotice
import app.pennypulse.core.ui.components.rememberMicPermission
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.domain.voice.SpeechEngine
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** What the Speak overlay asks of its host. Opened by the + long-press, the app shortcut, TalkBack, or Settings → Internal testing. */
sealed interface SpeakEffect {
    /** Entries went to the review form (or the logger): the overlay gets out of the way. */
    data object Done : SpeakEffect

    /** Neither engine: the Voice model screen. */
    data object OpenVoiceModel : SpeakEffect
}

@HiltViewModel
class SpeakViewModel @Inject constructor(input: SpeechInput, route: SpeechRoute, intake: VoiceIntake) : ViewModel() {
    private val session = VoiceEntrySession(SpeechSession(input, route, viewModelScope), intake, viewModelScope)
    val entry: StateFlow<VoiceEntryUi> = session.state

    private val effects = Channel<SpeakEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    init {
        viewModelScope.launch {
            session.state.collect { s ->
                if (stopWhenListening && (s as? VoiceEntryUi.Speech)?.ui is SpeechUi.Listening) {
                    stopWhenListening = false
                    session.stop()
                }
                when {
                    s == VoiceEntryUi.Speech(SpeechUi.NotAvailable) -> {
                        session.reset()
                        effects.send(SpeakEffect.OpenVoiceModel)
                    }
                    s is VoiceEntryUi.Finished && s.result is VoiceIntakeResult.Proposed -> {
                        session.reset()
                        effects.send(SpeakEffect.Done)
                    }
                }
            }
        }
    }

    private var stopWhenListening = false

    fun start() {
        stopWhenListening = false
        session.start()
    }

    fun send() = session.stop()

    /**
     * The finger came up on + (step 9). Listening: send now. Not yet listening (the engine is starting): send the moment it is, which
     * for a brush of the button is "Didn't hear anything". Waiting on the mic permission dialog: carry on hands-free once it is granted.
     */
    fun released() {
        when ((entry.value as? VoiceEntryUi.Speech)?.ui) {
            is SpeechUi.Listening -> session.stop()
            SpeechUi.Idle -> stopWhenListening = true
            else -> Unit
        }
    }

    fun sendWords(words: String) = session.sendWords(words)

    fun cancel() = session.cancel()

    fun permissionResult(granted: Boolean, forever: Boolean) = session.permissionResult(granted, forever)
}

@Composable
fun SpeakHost(
    onClose: () -> Unit,
    onVoiceModel: () -> Unit = {},
    hold: SpeakHold = remember { SpeakHold() },
    viewModel: SpeakViewModel = hiltViewModel(),
) {
    val entry by viewModel.entry.collectAsStateWithLifecycle()
    val phase = hold.phase
    LaunchedEffect(phase) {
        when (phase) {
            HoldPhase.RELEASED -> viewModel.released()
            HoldPhase.CANCELLED -> {
                viewModel.cancel()
                onClose()
            }
            else -> Unit
        }
    }
    val askMic = rememberMicPermission(viewModel::permissionResult)
    LaunchedEffect(viewModel) { viewModel.start() }
    LaunchedEffect((entry as? VoiceEntryUi.Speech)?.ui is SpeechUi.NeedsPermission) {
        if ((entry as? VoiceEntryUi.Speech)?.ui is SpeechUi.NeedsPermission) askMic()
    }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                SpeakEffect.Done -> onClose()
                SpeakEffect.OpenVoiceModel -> {
                    onClose()
                    onVoiceModel()
                }
            }
        }
    }
    SpeakOverlay(
        entry,
        phase,
        SpeakActions(
            onClose = {
                viewModel.cancel()
                onClose()
            },
            onSend = viewModel::send,
            onTryAgain = viewModel::start,
            onSendWords = viewModel::sendWords,
        ),
    )
}

class SpeakActions(val onClose: () -> Unit = {}, val onSend: () -> Unit = {}, val onTryAgain: () -> Unit = {}, val onSendWords: (String) -> Unit = {})

private val SWIPE_CLOSE = 96.dp

/**
 * The Speak overlay (THEME.md §5, comp `#ov-speak`, LLD 10 §4): over the last page with the scrim (the host blurs the page on Android 12+),
 * engine chip top left, close top right. Listening: the words so far (none on the Whisper route, only the meter), Cancel and Send.
 * Then what was said as a bubble, the trace of what really ran, and the result. Entries go to the review form, never saved here.
 */
@Composable
fun SpeakOverlay(entry: VoiceEntryUi, phase: HoldPhase, actions: SpeakActions) {
    val c = PennyTheme.colors
    val title = stringResource(R.string.speak_pane)
    val swipePx = with(LocalDensity.current) { SWIPE_CLOSE.toPx() }
    BackHandler(onBack = actions.onClose)
    Box(
        Modifier.fillMaxSize().background(c.aiScrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > swipePx) actions.onClose() }) { _, dy -> total += dy }
            }
            .semantics { paneTitle = title },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopRow(entry, actions)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PennyTheme.spacing.s16)) {
                Body(entry, phase, actions)
            }
            BottomRow(entry, phase, actions)
        }
    }
}

private fun engineOf(entry: VoiceEntryUi): SpeechEngine? =
    when (entry) {
        is VoiceEntryUi.Speech -> (entry.ui as? SpeechUi.Listening)?.engine
        is VoiceEntryUi.Understanding -> entry.engine
        is VoiceEntryUi.Finished -> null
    }

@Composable
private fun TopRow(entry: VoiceEntryUi, actions: SpeakActions) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s16, end = PennyTheme.spacing.s12, top = PennyTheme.spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { engineOf(entry)?.let { EngineChip(it) } }
        val close = stringResource(R.string.speak_close)
        Box(
            Modifier.size(48.dp).clickable(role = Role.Button, onClick = actions.onClose).semantics { contentDescription = close },
            contentAlignment = Alignment.Center,
        ) { TablerIcon("x", size = 19.dp, tint = c.ink) }
    }
}

@Composable
private fun Body(entry: VoiceEntryUi, phase: HoldPhase, actions: SpeakActions) {
    val c = PennyTheme.colors
    when (entry) {
        is VoiceEntryUi.Speech -> when (val ui = entry.ui) {
            is SpeechUi.Listening -> Listening(ui, phase)
            SpeechUi.Idle, is SpeechUi.NeedsPermission, SpeechUi.NotAvailable, is SpeechUi.Done -> Unit
            else -> SpeechNotice(ui, actions.onTryAgain, actions.onSendWords, Modifier.padding(top = PennyTheme.spacing.s20))
        }
        is VoiceEntryUi.Understanding -> {
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { TranscriptBubble(entry.text) }
            VoiceNotice(stringResource(UiR.string.ui_voice_understanding), Modifier.padding(top = PennyTheme.spacing.s16))
        }
        is VoiceEntryUi.Finished -> {
            // TalkBack reads the final text (E6).
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { TranscriptBubble(entry.text) }
            var open by remember { mutableStateOf(false) }
            entry.result.trace?.let { TracePanel(it, open, { open = !open }, Modifier.padding(top = PennyTheme.spacing.s12)) }
            when (val r = entry.result) {
                is VoiceIntakeResult.Replied -> BasicText(
                    r.text,
                    style = PennyTheme.type.s14.colored(c.ink).leading(1.5f),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s16),
                )
                else -> VoiceResultNotice(entry.result, actions.onTryAgain, Modifier.padding(top = PennyTheme.spacing.s16))
            }
        }
    }
}

/** The comp's listening phase: the words so far at 22sp centred (a ghost caret while there are none), the 7-bar meter, the hint. */
@Composable
private fun Listening(ui: SpeechUi.Listening, phase: HoldPhase) {
    val c = PennyTheme.colors
    val listening = stringResource(UiR.string.ui_listening)
    Column(
        Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s22).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = listening
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            ui.partial.ifBlank { "|" },
            style = PennyTheme.type.s22.colored(if (ui.partial.isBlank()) c.mutedDim else c.ink).leading(1.4f).copy(textAlign = TextAlign.Center),
        )
        LevelBars(ui.level, Modifier.padding(top = PennyTheme.spacing.s22), bars = 7, barWidth = 4.dp, height = 34.dp)
        BasicText(
            stringResource(if (phase == HoldPhase.HELD) R.string.speak_hint_held else R.string.speak_hint),
            style = PennyTheme.type.s12.colored(c.muted).copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = PennyTheme.spacing.s14),
        )
    }
}

@Composable
private fun BottomRow(entry: VoiceEntryUi, phase: HoldPhase, actions: SpeakActions) {
    val listening = entry is VoiceEntryUi.Speech && entry.ui is SpeechUi.Listening
    // While the finger is still down, release is Send: the buttons appear once it slides up and locks (or the finger is lifted).
    if (listening && phase == HoldPhase.HELD) return
    Row(
        Modifier.fillMaxWidth().padding(
            start = PennyTheme.spacing.s16,
            end = PennyTheme.spacing.s16,
            top = PennyTheme.spacing.s12,
            bottom = PennyTheme.spacing.s26,
        ),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        PennyButton(
            stringResource(if (listening) R.string.speak_cancel else R.string.speak_close),
            actions.onClose,
            Modifier.weight(1f),
            style = ButtonStyle.Quiet,
            size = ButtonSize.Compact,
        )
        if (listening) PennyButton(stringResource(UiR.string.ui_voice_send), actions.onSend, Modifier.weight(2f), size = ButtonSize.Compact)
    }
}
