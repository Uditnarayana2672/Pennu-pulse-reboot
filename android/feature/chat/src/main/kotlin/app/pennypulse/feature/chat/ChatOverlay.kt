package app.pennypulse.feature.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ai.harness.Chip
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.core.config.AllowanceInfo
import app.pennypulse.core.ui.components.ActionChip
import app.pennypulse.core.ui.components.AllowanceLine
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.ChoiceChip
import app.pennypulse.core.ui.components.ChoicePicker
import app.pennypulse.core.ui.components.ExpiredCard
import app.pennypulse.core.ui.components.HistoryGlyph
import app.pennypulse.core.ui.components.LockBadge
import app.pennypulse.core.ui.components.ORB_CORNER
import app.pennypulse.core.ui.components.OrbState
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyOrb
import app.pennypulse.core.ui.components.PennySwitch
import app.pennypulse.core.ui.components.PickChoice
import app.pennypulse.core.ui.components.PickRow
import app.pennypulse.core.ui.components.ReviewForm
import app.pennypulse.core.ui.components.ReviewFormActions
import app.pennypulse.core.ui.components.RouteChip
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.SpeechNotice
import app.pennypulse.core.ui.components.TracePanel
import app.pennypulse.core.ui.components.VisualCard
import app.pennypulse.core.ui.components.reduceMotion
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.affordability.AffordForm
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.voice.SpeechUi
import app.pennypulse.formats.VisualCodec
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

data class ChatActions(
    val onClose: () -> Unit = {},
    val onInput: (String) -> Unit = {},
    val onSend: (String) -> Unit = {},
    val onNewChat: () -> Unit = {},
    val history: ChatHistoryActions = ChatHistoryActions(),
    val memory: ChatMemoryActions = ChatMemoryActions(),
    val onToggleTrace: (String) -> Unit = {},
    val onAmount: (String, String) -> Unit = { _, _ -> },
    val onNote: (String, String) -> Unit = { _, _ -> },
    val onTime: (String, String, java.time.LocalTime?) -> Unit = { _, _, _ -> },
    val onCategory: (String, String) -> Unit = { _, _ -> },
    val onAccount: (String, String) -> Unit = { _, _ -> },
    val onRemove: (String, String) -> Unit = { _, _ -> },
    val onDiscard: (String) -> Unit = {},
    val onSave: (String) -> Unit = {},
    val onPick: (String?) -> Unit = {},
    val onClosePicker: () -> Unit = {},
    val onSeePlans: () -> Unit = {},
    val onToggleStep: (String, Int) -> Unit = { _, _ -> },
    val onChip: (Chip) -> Unit = {},
    val onSuggest: (Suggestion) -> Unit = {},
    val onAfford: (String, AffordForm) -> Unit = { _, _ -> },
    val onFeedback: (String, Boolean) -> Unit = { _, _ -> },
    val onNoticeLog: (Boolean) -> Unit = {},
    val onNoticeAccept: () -> Unit = {},
    val onNoticeDecline: () -> Unit = {},
    val onMicStart: (locked: Boolean) -> Unit = {},
    val onMicLock: () -> Unit = {},
    val onMicFinish: () -> Unit = {},
    val onMicCancel: () -> Unit = {},
    val onVoiceTryAgain: () -> Unit = {},
    val onVoiceSend: (String) -> Unit = {},
)

/**
 * Ask Penny (THEME.md §5 "Chat", PP-D68–PP-D70). Claude Code behaviour in the theme's colours: the user's messages right in a `soft`
 * bubble, answers left as plain text, the trace between each question and its answer. The composer is fixed at the bottom with the
 * suggestion chips, the CFO slot (44dp, 30 while typing), the input and send. It opens over the page you were on: see-through
 * (`aiScrim`, the page blurred under it) or the theme's solid background, as chosen in Settings.
 */
@Composable
fun ChatOverlay(
    state: ChatUiState,
    actions: ChatActions,
) {
    val c = PennyTheme.colors
    val title = stringResource(R.string.chat_title)
    BackHandler(onBack = if (state.history.open) actions.history.onClose else actions.onClose)
    Box(
        Modifier.fillMaxSize().background(if (state.background == ChatBackground.SOLID) c.bg else c.aiScrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .semantics { paneTitle = title },
    ) {
        if (state.history.open) {
            ChatHistoryPage(state.history, actions.history)
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                TopBar(state.title, actions)
                val list = rememberLazyListState()
                Thread(state, actions, Modifier.weight(1f), list)
                // While the microphone is open, Penny listens just above the message box (Udit, 30 Nov 2026).
                if (state.voice is SpeechUi.Listening) ListeningMark(state.voice.level)
                Composer(state, actions, list.canScrollForward)
            }
        }
        state.picker?.let { Picker(state, it, actions) }
        ChatDialogs(state.history, actions.history)
        if (state.notices.forgetAll != null) ForgetAllDialog(actions.memory)
    }
}

@Composable
private fun TopBar(chatTitle: String?, actions: ChatActions) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(
            start = PennyTheme.spacing.s4,
            end = PennyTheme.spacing.s8,
            top = PennyTheme.spacing.s6,
            bottom = PennyTheme.spacing.s6,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
    ) {
        val back = stringResource(R.string.chat_close)
        Box(
            Modifier.size(48.dp).clickable(role = Role.Button, onClick = actions.onClose).semantics {
                contentDescription = back
            },
            contentAlignment = Alignment.Center,
        ) {
            TablerIcon("chevron-left", size = 20.dp, tint = c.ink)
        }
        // A saved chat shows its own title, cut to one line; a tap renames it (LLD 22 §10.3).
        val rename = stringResource(R.string.chat_rename_title)
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .then(if (chatTitle != null) Modifier.clickable(role = Role.Button, onClickLabel = rename) { actions.history.onAskRename(null) } else Modifier),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                chatTitle ?: stringResource(R.string.chat_title),
                style = PennyTheme.type.s17.medium().heading(PennyTheme.type.headingFamily),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        RouteChip(stringResource(R.string.chat_route_phone), cloud = false)
        val history = stringResource(R.string.chat_history)
        Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = actions.history.onOpen), contentAlignment = Alignment.Center) {
            HistoryGlyph(history)
        }
        val newChat = stringResource(R.string.chat_new)
        Box(
            Modifier.size(48.dp).clickable(role = Role.Button, onClick = actions.onNewChat).semantics {
                contentDescription = newChat
            },
            contentAlignment = Alignment.Center,
        ) {
            TablerIcon("plus", size = 19.dp, tint = c.ink)
        }
    }
}

@Composable
private fun Thread(
    state: ChatUiState,
    actions: ChatActions,
    modifier: Modifier,
    list: LazyListState,
) {
    if (state.empty) {
        Welcome(modifier)
        return
    }
    // Nothing said yet: the welcome stays, with the memory notices above it (design/p16b H and I).
    if (state.items.all { it.isNotice }) {
        Column(modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s10),
                verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
            ) {
                state.items.forEach { Notice(it, actions.memory) }
            }
            Welcome(Modifier.weight(1f))
        }
        return
    }
    FollowNewest(state.items, list)
    LazyColumn(
        modifier.fillMaxWidth(),
        state = list,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s10),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
    ) {
        items(state.items, key = { it.key }) { item ->
            when (item) {
                is ChatItem.User -> UserBubble(item.text, item.byVoice)
                is ChatItem.Answer -> Answer(item, item.key in state.openTraces, steps(state, item.key), actions)
                is ChatItem.Note -> SystemNote(noteText(item.text))
                is ChatItem.ExpiredAsk -> ExpiredCard(item.question, stringResource(R.string.chat_ask_expired))
                is ChatItem.ExpiredForm -> SystemNote(stringResource(R.string.chat_form_expired))
                is ChatItem.Remembered, is ChatItem.Goal -> Notice(item, actions.memory)
                ChatItem.NumbersUpdated -> SystemNote(stringResource(R.string.chat_numbers_updated))
                is ChatItem.Draft -> Draft(item)
                is ChatItem.Form -> Form(item, state.busy, actions)
                is ChatItem.Live -> TracePanel(
                    item.trace,
                    expanded = true,
                    onToggle = {},
                    openSteps = steps(state, ChatItem.LIVE),
                    onToggleStep = { actions.onToggleStep(ChatItem.LIVE, it) },
                )
                is ChatItem.Thinking -> ThinkingLine(item.lines)
                is ChatItem.Notice -> CloudNotice(item.questionLog, actions)
            }
        }
        // Penny's small mark under the newest answer or the running trace: it moves while she works and rests under what she said.
        if (state.working || state.items.any { it is ChatItem.Answer }) {
            item(key = PRESENCE) { Presence(state.working) }
        }
    }
}

private const val PRESENCE = "penny-presence"

/** Further than any thread is tall: the list stops at its end. */
private const val TO_THE_END = Int.MAX_VALUE / 2

/**
 * The thread stays at its newest line, as Claude Code does: a growing trace pushes up and never runs off the bottom. Scrolling up
 * to read stops that; coming back to the end, or sending a message, starts it again.
 */
@Composable
private fun FollowNewest(items: List<ChatItem>, list: LazyListState) {
    var following by remember { mutableStateOf(true) }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(list) {
        // Only the reader's own scrolling decides: a finger on the list, and the fling it leaves behind.
        var byReader = false
        snapshotFlow { dragged to list.isScrollInProgress }.collect { (touching, moving) ->
            if (touching) byReader = true
            if (byReader && !touching && !moving) {
                following = !list.canScrollForward
                byReader = false
            } else if (touching) {
                following = false
            }
        }
    }
    val asked = items.count { it is ChatItem.User }
    var seen by remember { mutableIntStateOf(asked) }
    LaunchedEffect(items) {
        if (asked > seen) following = true
        seen = asked
        if (following) list.toEnd()
    }
    // The keyboard opening or the composer growing makes the thread shorter: stay at the end.
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.viewportSize.height }.collect { if (following) list.toEnd() }
    }
}

private suspend fun LazyListState.toEnd() {
    val last = layoutInfo.totalItemsCount - 1
    // One more than was laid out may have just been added: an index past the end is brought back to the last item.
    if (last >= 0) scrollToItem(last + 1, TO_THE_END)
}

@Composable
private fun Presence(working: Boolean) {
    val label = stringResource(R.string.chat_penny_working)
    Box(
        Modifier.fillMaxWidth().padding(end = PennyTheme.spacing.s6, top = PennyTheme.spacing.s4, bottom = PennyTheme.spacing.s4)
            .then(if (working) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.CenterEnd,
    ) {
        PennyOrb(PRESENCE_SIZE, state = if (working) OrbState.THINKING else OrbState.REST, still = !working)
    }
}

@Composable
private fun ListeningMark(level: Float) {
    Box(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s6), contentAlignment = Alignment.Center) {
        PennyOrb(ORB_CORNER, state = OrbState.LISTENING, level = level)
    }
}

private val PRESENCE_SIZE = 26.dp

@Composable
private fun Welcome(modifier: Modifier) {
    val c = PennyTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        PennyOrb(96.dp)
        BasicText(
            stringResource(R.string.chat_welcome_title),
            style = PennyTheme.type.s16.medium().heading(PennyTheme.type.headingFamily),
            modifier = Modifier.padding(top = PennyTheme.spacing.s14),
        )
        BasicText(
            stringResource(R.string.chat_welcome_body),
            style = PennyTheme.type.s125.colored(c.muted).leading(1.5f).copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = PennyTheme.spacing.s8),
        )
    }
}

/** `.ubub`: right, `soft`, 16/16/4/16, at most 80% wide. */
@Composable
private fun UserBubble(text: String, byVoice: Boolean = false) {
    val c = PennyTheme.colors
    val r = PennyTheme.radii
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        BasicText(
            text,
            style = PennyTheme.type.s13.colored(c.onSoft).leading(1.45f),
            modifier = Modifier.widthIn(max = 300.dp).background(c.soft, RoundedCornerShape(r.r16, r.r16, r.r4, r.r16))
                .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s10),
        )
        if (byVoice) ByVoiceCaption(Modifier.padding(top = PennyTheme.spacing.s4))
    }
}

/** The steps of the trace [key] that are open, by index. */
private fun steps(
    state: ChatUiState,
    key: String,
): Set<Int> = state.openSteps.mapNotNull { s -> s.substringAfterLast('#').toIntOrNull()?.takeIf { s.substringBeforeLast('#') == key } }.toSet()

/** The phone's answer as it will read, with a short mark while Penny polishes the words. */
@Composable
private fun Draft(item: ChatItem.Draft) {
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
        BasicText(answerAnnotated(item.text), style = PennyTheme.type.s135.leading(1.55f))
        item.visuals.forEach { VisualCard(it) }
        if (item.polishing) BasicText(stringResource(R.string.chat_polishing), style = PennyTheme.type.s105.colored(PennyTheme.colors.muted))
    }
}

/**
 * The trace, then the answer as plain text (13.5sp, 1.55), its charts (LLD 11 §1), the latest answer's chips and, under a workflow
 * answer, "Did I get that right? Yes · No" (`design/ai-trace` screen 4).
 */
@Composable
private fun Answer(
    item: ChatItem.Answer,
    traceOpen: Boolean,
    openSteps: Set<Int>,
    actions: ChatActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
        item.trace?.let {
            TracePanel(it, traceOpen, { actions.onToggleTrace(item.key) }, openSteps = openSteps, onToggleStep = { i -> actions.onToggleStep(item.key, i) })
        }
        val sections = item.trace?.sections.orEmpty()
        sections.forEach { section ->
            BasicText(section.title, style = PennyTheme.type.s14.medium())
            BasicText(answerAnnotated(section.text), style = PennyTheme.type.s135.leading(1.55f))
            section.visual?.let(VisualCodec::decode)?.let { VisualCard(it) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                section.followups.forEach { label -> ActionChip(label, onClick = { actions.onSend(label) }) }
            }
        }
        if (sections.isEmpty() && item.text.isNotBlank()) BasicText(answerAnnotated(item.text), style = PennyTheme.type.s135.leading(1.55f))
        if (sections.isEmpty()) item.visuals.forEach { VisualCard(it) }
        if (item.chips.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                item.chips.forEach { chip -> ActionChip(chip.label, onClick = { actions.onChip(chip) }) }
            }
        }
        if (item.askFeedback) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                BasicText(stringResource(R.string.chat_feedback_ask), style = PennyTheme.type.s105.colored(PennyTheme.colors.muted))
                ActionChip(stringResource(R.string.chat_feedback_yes), onClick = { actions.onFeedback(item.key, true) })
                ActionChip(stringResource(R.string.chat_feedback_no), onClick = { actions.onFeedback(item.key, false) })
            }
        }
    }
}

/**
 * The thinking line (THEME.md §6, `design/ai-trace` `.quote`): a quote in the heading family, italic, centred, changing every 4 s with
 * a 250 ms fade (150 ms with Reduce motion), never repeating while the list lasts. It only shows for waits over a second.
 */
@Composable
private fun ThinkingLine(lines: List<String>) {
    val reduce = reduceMotion()
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(lines) {
        while (lines.size > 1) {
            delay(THINK_ROTATE_MS)
            index = (index + 1) % lines.size
        }
    }
    Crossfade(lines[index % lines.size], animationSpec = tween(if (reduce) FADE_REDUCED_MS else FADE_MS), label = "thinking") { line ->
        BasicText(
            line,
            style = PennyTheme.type.s14.copy(fontFamily = PennyTheme.type.headingFamily, fontStyle = FontStyle.Italic, textAlign = TextAlign.Center)
                .colored(PennyTheme.colors.muted).leading(1.45f),
            modifier = Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s20),
        )
    }
}

private const val SLOT_MARK = 0.78f
private const val THINK_ROTATE_MS = 4_000L
private const val FADE_MS = 250
private const val FADE_REDUCED_MS = 150

/**
 * Gate 6 (LLD 21 §7.3, PP-D60): the one-time card before the first message leaves this phone. What is sent, what stays, and the
 * question-log switch (on by default). Continue asks the waiting message; Not now sends nothing.
 */
@Composable
private fun CloudNotice(
    questionLog: Boolean,
    actions: ChatActions,
) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            BasicText(stringResource(R.string.chat_notice_title), style = PennyTheme.type.s16.medium().heading(PennyTheme.type.headingFamily))
            NoticeLine(stringResource(R.string.chat_notice_sent_label), stringResource(R.string.chat_notice_sent))
            NoticeLine(stringResource(R.string.chat_notice_kept_label), stringResource(R.string.chat_notice_kept))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText(stringResource(R.string.chat_notice_log), style = PennyTheme.type.s125.colored(c.ink))
                    BasicText(
                        stringResource(R.string.chat_notice_log_detail),
                        style = PennyTheme.type.s11.colored(c.muted).leading(1.45f),
                        modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                    )
                }
                PennySwitch(questionLog, actions.onNoticeLog, contentDescription = stringResource(R.string.chat_notice_log))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                PennyButton(
                    stringResource(R.string.chat_notice_not_now),
                    actions.onNoticeDecline,
                    Modifier.weight(1f),
                    style = ButtonStyle.Quiet,
                    size = ButtonSize.Compact,
                )
                PennyButton(stringResource(R.string.chat_notice_continue), actions.onNoticeAccept, Modifier.weight(1f), size = ButtonSize.Compact)
            }
        }
    }
}

@Composable
private fun NoticeLine(
    label: String,
    text: String,
) {
    Column {
        BasicText(label, style = PennyTheme.type.s105.medium().colored(PennyTheme.colors.muted))
        BasicText(text, style = PennyTheme.type.s125.colored(PennyTheme.colors.ink).leading(1.45f), modifier = Modifier.padding(top = PennyTheme.spacing.s2))
    }
}

@Composable
private fun SystemNote(text: String) {
    BasicText(
        text,
        style = PennyTheme.type.s11.colored(PennyTheme.colors.mutedDim).copy(textAlign = TextAlign.Center),
        modifier = Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s20),
    )
}

@Composable
private fun Form(
    item: ChatItem.Form,
    busy: Boolean,
    actions: ChatActions,
) {
    val saved = item.savedCount
    if (saved != null) {
        SystemNote(stringResource(if (item.savedInRecords) R.string.chat_saved else R.string.chat_saved_changes, saved))
        return
    }
    ReviewForm(
        rows = item.rows,
        totalText = MoneyFormatter.format(item.total),
        saveCount = item.saveCount,
        busy = busy,
        actions = ReviewFormActions(
            onAmount = actions.onAmount,
            onCategory = { actions.onCategory(item.batchId, it) },
            onAccount = { actions.onAccount(item.batchId, it) },
            onNote = actions.onNote,
            onTime = { row, time -> actions.onTime(item.batchId, row, time) },
            onRemove = { actions.onRemove(item.batchId, it) },
            onDiscard = { actions.onDiscard(item.batchId) },
            onSave = { actions.onSave(item.batchId) },
        ),
    )
}

@Composable
private fun Composer(
    state: ChatUiState,
    actions: ChatActions,
    scrolledUp: Boolean,
) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        RowDivider(color = c.hairline)
        val focus = remember { FocusRequester() }
        state.agentAsk?.takeIf { it.sheet?.needsCard == true }?.let { ask ->
            AskSheetView(ask, checkNotNull(ask.sheet)) { label, value ->
                state.agentId?.let { id -> actions.onChip(Chip(label, ChipAction.AnswerOption(id, ask.text, value))) }
            }
        }
        state.agentAsk?.takeIf { it.sheet?.needsCard != true }?.let { ask ->
            var collapsed by remember(ask, scrolledUp) { mutableStateOf(scrolledUp) }
            Column(Modifier.fillMaxWidth().padding(PennyTheme.spacing.s12), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                if (!state.optionsOnly || collapsed) {
                    BasicText(
                        if (collapsed) stringResource(R.string.chat_asked, ask.text) else ask.text,
                        modifier = Modifier.fillMaxWidth().clickable { collapsed = !collapsed },
                        style = PennyTheme.type.s14.medium(),
                    )
                }
                if (!collapsed) {
                    ask.options.forEach { option ->
                        PickRow(option.label, false, {
                            state.agentId?.let { id ->
                                actions.onChip(Chip(option.label, ChipAction.AnswerOption(id, ask.text, option.value)))
                            }
                        }, trailing = option.hint) {}
                    }
                    if (state.voice !is SpeechUi.Listening) PickRow(stringResource(R.string.chat_other), false, { focus.requestFocus() }) {}
                }
            }
        }
        ComposerBody(state, actions, focus)
    }
}

@Composable
private fun ComposerBody(
    state: ChatUiState,
    actions: ChatActions,
    focus: FocusRequester,
) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .padding(start = PennyTheme.spacing.s12, end = PennyTheme.spacing.s12, top = PennyTheme.spacing.s8, bottom = PennyTheme.spacing.s10),
    ) {
        state.allowance?.let { AllowanceRow(it, actions) }
        if (state.agentAsk == null && !state.typing && state.voice !is SpeechUi.Listening) {
            // Each suggestion runs its template workflow on the phone: free, offline, and still there when the allowance is used up.
            val chips = listOf(
                Suggestion(stringResource(R.string.chat_suggest_today), ChatViewModel.SUGGEST_TODAY),
                Suggestion(stringResource(R.string.chat_suggest_week), ChatViewModel.SUGGEST_MONTH),
                Suggestion(stringResource(R.string.chat_suggest_budget), ChatViewModel.SUGGEST_BUDGETS),
            )
            var sheet by remember { mutableStateOf(false) }
            if (sheet) {
                AffordSheetView(state.today, { label, form ->
                    sheet = false
                    actions.onAfford(label, form)
                }, { sheet = false })
            } else {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(bottom = PennyTheme.spacing.s8),
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                ) {
                    chips.forEach { ChoiceChip(it.label, selected = false, onClick = { actions.onSuggest(it) }) }
                    ChoiceChip(stringResource(R.string.chat_suggest_afford), selected = false, onClick = { sheet = true })
                }
            }
        }
        SpeechNotice(state.voice, actions.onVoiceTryAgain, actions.onVoiceSend, Modifier.padding(bottom = PennyTheme.spacing.s8))
        if (state.voice is SpeechUi.Listening && !state.voiceLocked) {
            Box(Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s6), contentAlignment = Alignment.CenterEnd) { LockHint() }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            val slot by animateDpAsState(if (state.typing) 30.dp else 44.dp, label = "cfo")
            val recording = state.voice is SpeechUi.Listening
            // While listening, Penny is the larger mark above, so this one steps aside and the wave gets the room.
            if (!recording) {
                Box(Modifier.size(slot, 48.dp), contentAlignment = Alignment.Center) { PennyOrb(slot * SLOT_MARK, still = true) }
            }
            if (recording) {
                RecordingBar(state, actions, Modifier.weight(1f))
            } else {
                Input(
                    state.input,
                    actions,
                    Modifier.weight(1f).focusRequester(focus),
                    state.agentAsk != null,
                )
            }
            if (state.micShown && !state.typing) {
                // The mic stays in place while held: the gesture would be lost if the node changed.
                MicButton(state, actions)
            } else {
                val send = stringResource(R.string.chat_send)
                val enabled = state.typing
                Box(
                    Modifier.size(44.dp).background(if (enabled) c.accent else c.fillSubtle, CircleShape)
                        .clickable(enabled = enabled, role = Role.Button) { actions.onSend(state.input) }.semantics { contentDescription = send },
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("send", size = 18.dp, tint = if (enabled) c.onAccent else c.mutedDim) }
            }
        }
        BasicText(
            stringResource(R.string.chat_footer),
            style = PennyTheme.type.s95.colored(c.mutedDim).copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s8),
        )
    }
}

@Composable
private fun Input(
    text: String,
    actions: ChatActions,
    modifier: Modifier,
    answering: Boolean,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    val hint = stringResource(if (answering) R.string.chat_answer_hint else R.string.chat_hint)
    BasicTextField(
        value = text,
        onValueChange = actions.onInput,
        textStyle = PennyTheme.type.s14,
        cursorBrush = SolidColor(c.ink),
        maxLines = 4,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { actions.onSend(text) }),
        modifier = modifier.semantics { contentDescription = hint },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).background(c.surface, shape).pennyBorder(c.hairline, shape)
                    .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
            ) {
                if (text.isEmpty()) BasicText(hint, style = PennyTheme.type.s14.colored(c.mutedDim))
                inner()
            }
        },
    )
}

@Composable
private fun Picker(
    state: ChatUiState,
    picker: ChatPicker,
    actions: ChatActions,
) {
    val selected = state.items.filterIsInstance<ChatItem.Form>().firstOrNull { it.batchId == picker.batchId }?.rows?.firstOrNull { it.id == picker.rowId }
    if (picker.account) {
        val none = stringResource(R.string.chat_no_account)
        ChoicePicker(
            title = stringResource(if (picker.income) R.string.chat_received_into else R.string.chat_paid_from),
            choices = state.accounts.map { PickChoice(it.account.id, it.account.name, it.account.icon ?: "tabler:wallet") } + PickChoice(null, none, null),
            selectedName = selected?.accountLabel ?: none,
            onPick = actions.onPick,
            onDismiss = actions.onClosePicker,
        )
    } else {
        val kind = if (picker.income) CategoryKind.INCOME else CategoryKind.EXPENSE
        ChoicePicker(
            title = stringResource(R.string.chat_category),
            choices = state.categories.filter { it.kind == kind }.map { PickChoice(it.id, it.name, it.icon) },
            selectedName = selected?.categoryLabel,
            onPick = actions.onPick,
            onDismiss = actions.onClosePicker,
        )
    }
}

/**
 * The text of a system note: its own words for the codes the view model stores (`code|arg|...` carries the allowance's numbers and
 * the locked feature's key), otherwise the text as it came.
 */
@Composable
private fun noteText(stored: String): String {
    val parts = stored.split('|')
    val code = parts.first()
    return when {
        code == ChatViewModel.ALLOWANCE && parts.size == 4 -> {
            val reset = runCatching {
                java.time.LocalDate.parse(parts[3]).format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
            }.getOrDefault(parts[3])
            stringResource(R.string.chat_note_allowance_numbers, parts[1].toIntOrNull() ?: 0, parts[2].toIntOrNull() ?: 0, reset)
        }
        code == ChatViewModel.LOCKED && parts.size == 2 -> lockedText(parts[1])
        else -> codeText(stored)
    }
}

/** Which feature a lock stopped (P13 part H): the note names it, and says what still works. */
@Composable
private fun lockedText(key: String): String = when (key) {
    FeatureKeys.CHAT_LOGGING -> stringResource(R.string.chat_note_locked_logging)
    FeatureKeys.CHAT_SETUP -> stringResource(R.string.chat_note_locked_setup)
    FeatureKeys.CHAT_SETTINGS -> stringResource(R.string.chat_note_locked_settings)
    else -> stringResource(R.string.chat_note_locked_answer)
}

@Composable
private fun codeText(code: String): String = when (code) {
    ChatViewModel.NOT_YET -> stringResource(R.string.chat_not_yet)
    ChatViewModel.LOCKED -> stringResource(R.string.chat_note_locked)
    ChatViewModel.ALLOWANCE -> stringResource(R.string.chat_note_allowance)
    ChatViewModel.NOTICE_DECLINED -> stringResource(R.string.chat_note_notice_declined)
    ChatViewModel.FEEDBACK_NO -> stringResource(R.string.chat_note_feedback_no)
    ChatViewModel.LOCAL_UNAVAILABLE -> stringResource(R.string.chat_note_local_unavailable)
    ChatViewModel.RATE_LIMITED -> stringResource(R.string.chat_note_rate_limited)
    ChatViewModel.BUSY -> stringResource(R.string.chat_note_busy)
    ChatViewModel.DEVICE -> stringResource(R.string.chat_note_device)
    ChatViewModel.OFFLINE -> stringResource(R.string.chat_note_offline)
    ChatViewModel.FAILED -> stringResource(R.string.chat_note_failed)
    ChatViewModel.SIGNIN_NEEDED -> stringResource(R.string.chat_note_signin_needed)
    ChatViewModel.SIGNIN_FAILED -> stringResource(R.string.chat_note_signin_failed)
    ChatViewModel.PRIVACY -> stringResource(R.string.chat_note_privacy)
    ChatViewModel.APP_LOCKED -> stringResource(R.string.chat_note_app_locked)
    else -> code
}

/** Above the composer: how many cloud questions are left, that they are used up, or that the plan does not include them (LLD 05 §7). */
@Composable
private fun AllowanceRow(info: AllowanceInfo, actions: ChatActions) {
    val plans = stringResource(R.string.chat_see_plans)
    val day = { date: java.time.LocalDate -> date.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        when (info) {
            is AllowanceInfo.Left ->
                AllowanceLine(pluralStringResource(R.plurals.chat_allowance_left, info.left, info.left))
            is AllowanceInfo.Reached ->
                AllowanceLine(
                    stringResource(R.string.chat_allowance_reached, info.used, info.limit, day(info.resetsOn)),
                    plansLabel = plans,
                    onSeePlans = actions.onSeePlans,
                )
            AllowanceInfo.NotIncluded -> {
                LockBadge(stringResource(R.string.chat_locked_description), Modifier.padding(end = PennyTheme.spacing.s6))
                AllowanceLine(stringResource(R.string.chat_allowance_locked), plansLabel = plans, onSeePlans = actions.onSeePlans)
            }
        }
    }
}
