package app.pennypulse.feature.speak

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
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
import app.pennypulse.core.ui.components.EngineChip
import app.pennypulse.core.ui.components.PennyMark
import app.pennypulse.core.ui.components.PennyMood
import app.pennypulse.core.ui.components.SpeechNotice
import app.pennypulse.core.ui.components.rememberMicPermission
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.SpeechSession
import app.pennypulse.domain.voice.SpeechUi
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface VoiceChatEffect {
    /** The person tapped the tick: these words open a new chat. */
    data class Send(val words: String) : VoiceChatEffect

    /** Neither engine can listen: the Voice model screen. */
    data object OpenVoiceModel : VoiceChatEffect
}

/**
 * The voice screen that holding + opens (Udit, 30 Nov 2026). It only turns speech into words: nothing is sent or understood until
 * the person taps the tick, and then the words go to a new chat. When the engine stops by itself after a silence, the words wait.
 */
@HiltViewModel
class VoiceChatViewModel @Inject constructor(input: SpeechInput, route: SpeechRoute) : ViewModel() {
    private val session = SpeechSession(input, route, viewModelScope)
    val speech: StateFlow<SpeechUi> = session.state

    private val effects = Channel<VoiceChatEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    /** The tick was tapped while still listening: send as soon as the final words are in. */
    private var sendWhenHeard = false

    init {
        viewModelScope.launch {
            session.state.collect { ui ->
                when {
                    ui is SpeechUi.Done && sendWhenHeard -> send(ui.text)
                    ui == SpeechUi.NotAvailable -> {
                        session.reset()
                        effects.send(VoiceChatEffect.OpenVoiceModel)
                    }
                }
            }
        }
    }

    fun start() {
        sendWhenHeard = false
        session.reset()
        session.start()
    }

    fun confirm() {
        when (val ui = speech.value) {
            is SpeechUi.Listening -> {
                sendWhenHeard = true
                session.stop()
            }
            is SpeechUi.Done -> send(ui.text)
            is SpeechUi.Interrupted -> send(ui.words)
            else -> Unit
        }
    }

    fun sendWords(words: String) = send(words)

    fun cancel() {
        sendWhenHeard = false
        session.cancel()
    }

    fun permissionResult(granted: Boolean, forever: Boolean) = session.permissionResult(granted, forever)

    private fun send(words: String) {
        if (words.isBlank()) return
        sendWhenHeard = false
        session.reset()
        viewModelScope.launch { effects.send(VoiceChatEffect.Send(words.trim())) }
    }
}

/** [onSend] gets the words to open a new chat with. While the finger is still on + ([holding]) there are no buttons yet. */
@Composable
fun VoiceChatHost(
    holding: Boolean,
    onSend: (String) -> Unit,
    onClose: () -> Unit,
    onVoiceModel: () -> Unit = {},
    viewModel: VoiceChatViewModel = hiltViewModel(),
) {
    val speech by viewModel.speech.collectAsStateWithLifecycle()
    val askMic = rememberMicPermission(viewModel::permissionResult)
    LaunchedEffect(viewModel) { viewModel.start() }
    LaunchedEffect(speech is SpeechUi.NeedsPermission) { if (speech is SpeechUi.NeedsPermission) askMic() }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { effect ->
            when (effect) {
                is VoiceChatEffect.Send -> onSend(effect.words)
                VoiceChatEffect.OpenVoiceModel -> {
                    onClose()
                    onVoiceModel()
                }
            }
        }
    }
    VoiceChatScreen(
        speech,
        // The permission dialog takes the finger away without lifting it, so it never hides the buttons.
        holding && speech !is SpeechUi.NeedsPermission,
        VoiceChatActions(
            onDiscard = {
                viewModel.cancel()
                onClose()
            },
            onSend = viewModel::confirm,
            onTryAgain = viewModel::start,
            onSendWords = viewModel::sendWords,
        ),
    )
}

class VoiceChatActions(val onDiscard: () -> Unit = {}, val onSend: () -> Unit = {}, val onTryAgain: () -> Unit = {}, val onSendWords: (String) -> Unit = {})

private val MARK = 220.dp
private val BUTTON = 64.dp

/** The listening rings reach past the mark: the words start below them. */
private val WORDS_GAP = 56.dp
private val BUTTON_GAP = 56.dp

/**
 * A plain page with Penny listening large in the middle, the words under her as they come, and, once the finger is off +, a cross to
 * throw them away and a tick to send them.
 */
@Composable
fun VoiceChatScreen(speech: SpeechUi, holding: Boolean, actions: VoiceChatActions) {
    val c = PennyTheme.colors
    val title = stringResource(R.string.voice_chat_pane)
    val listening = speech is SpeechUi.Listening
    val words = when (speech) {
        is SpeechUi.Listening -> speech.partial
        is SpeechUi.Done -> speech.text
        is SpeechUi.Interrupted -> speech.words
        else -> ""
    }
    BackHandler(onBack = actions.onDiscard)
    Column(
        Modifier.fillMaxSize().background(c.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .semantics { paneTitle = title }.statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(PennyTheme.spacing.s14)) {
            (speech as? SpeechUi.Listening)?.let { EngineChip(it.engine) }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = PennyTheme.spacing.s20),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            PennyMark(
                MARK,
                mood = if (listening) PennyMood.LISTENING else PennyMood.REST,
                level = (speech as? SpeechUi.Listening)?.level ?: 0f,
            )
            Box(Modifier.heightIn(min = 96.dp, max = 220.dp).padding(top = WORDS_GAP).verticalScroll(rememberScrollState())) {
                val waiting = words.isBlank() && (listening || speech == SpeechUi.Idle)
                if (waiting || words.isNotBlank()) {
                    BasicText(
                        if (waiting) stringResource(UiR.string.ui_listening) else words,
                        style = PennyTheme.type.s22.colored(if (waiting) c.mutedDim else c.ink).leading(1.4f).copy(textAlign = TextAlign.Center),
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            // What stopped it, with its own way on; an interruption's words are above, and the tick sends them.
            if (speech is SpeechUi.PermissionDenied || speech == SpeechUi.NothingHeard || speech == SpeechUi.Failed || speech is SpeechUi.Interrupted) {
                SpeechNotice(speech, actions.onTryAgain, actions.onSendWords, Modifier.padding(top = PennyTheme.spacing.s14))
            }
        }
        Box(Modifier.heightIn(min = BUTTON).padding(bottom = PennyTheme.spacing.s26)) {
            if (!holding) {
                Row(horizontalArrangement = Arrangement.spacedBy(BUTTON_GAP)) {
                    RoundButton(Mark.CROSS, stringResource(R.string.voice_chat_discard), primary = false, enabled = true, actions.onDiscard)
                    RoundButton(Mark.TICK, stringResource(R.string.voice_chat_send), primary = true, enabled = listening || words.isNotBlank(), actions.onSend)
                }
            }
        }
    }
}

@Composable
private fun RoundButton(glyph: Mark, label: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val fill = when {
        !primary -> c.surface
        enabled -> c.accent
        else -> c.fillSubtle
    }
    val tint = when {
        !primary -> c.ink
        enabled -> c.onAccent
        else -> c.mutedDim
    }
    Box(
        Modifier.size(BUTTON).background(fill, CircleShape).pennyBorder(if (primary) fill else c.hairlineStrong, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        // Drawn in a 24 box like the + button's plus: the icon font's glyphs don't sit in the middle of a circle.
        Canvas(Modifier.size(GLYPH)) {
            val u = size.width / GLYPH_BOX
            glyph.lines.forEach { (from, to) ->
                drawLine(tint, Offset(from.first * u, from.second * u), Offset(to.first * u, to.second * u), GLYPH_STROKE * u, StrokeCap.Round)
            }
        }
    }
}

private val GLYPH = 28.dp
private const val GLYPH_BOX = 24f
private const val GLYPH_STROKE = 2.2f

private enum class Mark(val lines: List<Pair<Pair<Float, Float>, Pair<Float, Float>>>) {
    CROSS(listOf((6f to 6f) to (18f to 18f), (18f to 6f) to (6f to 18f))),
    TICK(listOf((5f to 12f) to (10f to 17f), (10f to 17f) to (19f to 7f))),
}
