package app.pennypulse.feature.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pennypulse.core.config.AllowanceInfo
import app.pennypulse.core.ui.components.AllowanceLine
import app.pennypulse.core.ui.components.CfoFigure
import app.pennypulse.core.ui.components.ChoiceChip
import app.pennypulse.core.ui.components.ChoicePicker
import app.pennypulse.core.ui.components.LockBadge
import app.pennypulse.core.ui.components.PickChoice
import app.pennypulse.core.ui.components.ReviewForm
import app.pennypulse.core.ui.components.ReviewFormActions
import app.pennypulse.core.ui.components.RouteChip
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.TracePanel
import app.pennypulse.core.ui.components.VisualCard
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.MoneyFormatter
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ChatActions(
    val onClose: () -> Unit = {},
    val onInput: (String) -> Unit = {},
    val onSend: (String) -> Unit = {},
    val onNewChat: () -> Unit = {},
    val onToggleTrace: (String) -> Unit = {},
    val onAmount: (String, String) -> Unit = { _, _ -> },
    val onNote: (String, String) -> Unit = { _, _ -> },
    val onCategory: (String, String) -> Unit = { _, _ -> },
    val onAccount: (String, String) -> Unit = { _, _ -> },
    val onRemove: (String, String) -> Unit = { _, _ -> },
    val onDiscard: (String) -> Unit = {},
    val onSave: (String) -> Unit = {},
    val onPick: (String?) -> Unit = {},
    val onClosePicker: () -> Unit = {},
    val onSeePlans: () -> Unit = {},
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
    BackHandler(onBack = actions.onClose)
    Box(
        Modifier.fillMaxSize().background(if (state.background == ChatBackground.SOLID) c.bg else c.aiScrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .semantics { paneTitle = title },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            TopBar(actions)
            Thread(state, actions, Modifier.weight(1f))
            Composer(state, actions)
        }
        state.picker?.let { Picker(state, it, actions) }
    }
}

@Composable
private fun TopBar(actions: ChatActions) {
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
        BasicText(
            stringResource(R.string.chat_title),
            style = PennyTheme.type.s17.medium().heading(PennyTheme.type.headingFamily),
            modifier = Modifier.weight(1f),
        )
        RouteChip(stringResource(R.string.chat_route_phone), cloud = false)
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
) {
    if (state.empty) {
        Welcome(modifier)
        return
    }
    val list = rememberLazyListState()
    LaunchedEffect(state.items.size) { if (state.items.isNotEmpty()) list.animateScrollToItem(state.items.lastIndex) }
    LazyColumn(
        modifier.fillMaxWidth(),
        state = list,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s10),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
    ) {
        items(state.items, key = { it.key }) { item ->
            when (item) {
                is ChatItem.User -> UserBubble(item.text)
                is ChatItem.Answer -> Answer(item, item.key in state.openTraces, actions)
                is ChatItem.Note -> SystemNote(noteText(item.text))
                is ChatItem.Form -> Form(item, state.busy, actions)
            }
        }
    }
}

@Composable
private fun Welcome(modifier: Modifier) {
    val c = PennyTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CfoFigure(width = 64.dp)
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
private fun UserBubble(text: String) {
    val c = PennyTheme.colors
    val r = PennyTheme.radii
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        BasicText(
            text,
            style = PennyTheme.type.s13.colored(c.onSoft).leading(1.45f),
            modifier = Modifier.widthIn(max = 300.dp).background(c.soft, RoundedCornerShape(r.r16, r.r16, r.r4, r.r16))
                .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s10),
        )
    }
}

/** The trace, then the answer as plain text (13.5sp, 1.55), then its charts (LLD 11 §1). */
@Composable
private fun Answer(
    item: ChatItem.Answer,
    traceOpen: Boolean,
    actions: ChatActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
        item.trace?.let { TracePanel(it, traceOpen, { actions.onToggleTrace(item.key) }) }
        if (item.text.isNotBlank()) BasicText(item.text, style = PennyTheme.type.s135.leading(1.55f))
        item.visuals.forEach { VisualCard(it) }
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
        SystemNote(stringResource(R.string.chat_saved, saved))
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
) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        RowDivider(color = c.hairline)
        ComposerBody(state, actions)
    }
}

@Composable
private fun ComposerBody(
    state: ChatUiState,
    actions: ChatActions,
) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .padding(start = PennyTheme.spacing.s12, end = PennyTheme.spacing.s12, top = PennyTheme.spacing.s8, bottom = PennyTheme.spacing.s10),
    ) {
        state.allowance?.let { AllowanceRow(it, actions) }
        if (!state.typing) {
            val chips =
                listOf(stringResource(R.string.chat_suggest_today), stringResource(R.string.chat_suggest_week), stringResource(R.string.chat_suggest_budget))
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(bottom = PennyTheme.spacing.s8),
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
            ) {
                chips.forEach { ChoiceChip(it, selected = false, onClick = { actions.onSend(it) }) }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            val slot by animateDpAsState(if (state.typing) 30.dp else 44.dp, label = "cfo")
            Box(Modifier.size(slot, 48.dp), contentAlignment = Alignment.BottomStart) { CfoFigure(width = slot) }
            Input(state.input, actions, Modifier.weight(1f))
            val send = stringResource(R.string.chat_send)
            val enabled = state.typing
            Box(
                Modifier.size(44.dp).background(if (enabled) c.accent else c.fillSubtle, CircleShape)
                    .clickable(enabled = enabled, role = Role.Button) { actions.onSend(state.input) }.semantics { contentDescription = send },
                contentAlignment = Alignment.Center,
            ) { TablerIcon("send", size = 18.dp, tint = if (enabled) c.onAccent else c.mutedDim) }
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
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    val hint = stringResource(R.string.chat_hint)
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

/** The text of a system note: its own words for the codes the view model uses, otherwise the stub relay's reply as it came. */
@Composable
private fun noteText(code: String): String = when (code) {
    ChatViewModel.NOT_YET -> stringResource(R.string.chat_not_yet)
    ChatViewModel.LOCKED -> stringResource(R.string.chat_note_locked)
    ChatViewModel.ALLOWANCE -> stringResource(R.string.chat_note_allowance)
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
