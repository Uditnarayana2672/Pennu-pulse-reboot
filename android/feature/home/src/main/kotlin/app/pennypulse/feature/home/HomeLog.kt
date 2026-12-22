package app.pennypulse.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.CloudNotice
import app.pennypulse.core.ui.components.DateTimeDialog
import app.pennypulse.core.ui.components.EmptyBox
import app.pennypulse.core.ui.components.LocalLockSafe
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennyMark
import app.pennypulse.core.ui.components.PennyMood
import app.pennypulse.core.ui.components.PennyTag
import app.pennypulse.core.ui.components.PickItem
import app.pennypulse.core.ui.components.PickListDialog
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.Segmented
import app.pennypulse.core.ui.components.ThinProgress
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.components.TourStep
import app.pennypulse.core.ui.components.clockText
import app.pennypulse.core.ui.components.rememberMicPermission
import app.pennypulse.core.ui.components.tourTarget
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.localmodel.NoteGap
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.review.ReviewReason
import app.pennypulse.domain.voice.SpeechUi
import java.time.LocalTime

/** What Home's note box and "Logged today" table do; wired to [HomeViewModel] by the route. */
class LogActions(
    val onNote: (String) -> Unit = {},
    val onMode: (NoteMode) -> Unit = {},
    val onTick: () -> Unit = {},
    val onMic: () -> Unit = {},
    val onMicPermission: (Boolean, Boolean) -> Unit = { _, _ -> },
    val onDownloadText: () -> Unit = {},
    val onTextOnMobileData: () -> Unit = {},
    val onDownloadVoice: () -> Unit = {},
    /** The full form, for what a line can't say: money moving between accounts. */
    val onAdd: () -> Unit = {},
    /** Signing in lets Penny cloud read what the phone can't. */
    val onSignIn: () -> Unit = {},
    val onNoticeLog: (Boolean) -> Unit = {},
    val onNoticeAccept: () -> Unit = {},
    val onNoticeDecline: () -> Unit = {},
    val onPicker: (HomePicker?) -> Unit = {},
    val onDescription: (String, String) -> Unit = { _, _ -> },
    val onAmount: (String, Money) -> Unit = { _, _ -> },
    val onCategory: (String, String) -> Unit = { _, _ -> },
    val onAccount: (String, TransferSide?, String) -> Unit = { _, _, _ -> },
    val onWhen: (String, java.time.LocalDate, LocalTime) -> Unit = { _, _, _ -> },
    val onDelete: (String) -> Unit = {},
    /** "New category" / "Add an account" from a picker: the shell opens its dialog, the new one lands on the row. */
    val onNewCategory: (HomePicker.Category) -> Unit = {},
    val onNewAccount: (HomePicker.Account) -> Unit = {},
)

/**
 * Charan's note box: Text / Voice at the top, the tick at the bottom (Udit, 19 Dec 2026). Typing always works (Udit, 22 Dec 2026): the
 * phone reads what it can and Penny cloud the rest. A model in the plan but not on the phone shows its download under the box.
 */
@Composable
internal fun NoteBox(note: NoteUi, time: LocalTime, actions: LogActions) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth().tourTarget(TourStep.ADD)) {
        Column(Modifier.fillMaxWidth().padding(PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    stringResource(R.string.note_today, clockText(time)),
                    style = PennyTheme.type.s12.colored(c.muted),
                    modifier = Modifier.weight(1f),
                )
                if (note.voiceReady) {
                    Segmented(
                        listOf(stringResource(R.string.note_text), stringResource(R.string.note_voice)),
                        if (note.shownMode == NoteMode.VOICE) 1 else 0,
                        { actions.onMode(if (it == 1) NoteMode.VOICE else NoteMode.TEXT) },
                    )
                }
            }
            if (note.shownMode == NoteMode.VOICE) {
                VoicePane(note, actions)
            } else {
                TextPane(note, actions)
                TickRow(note, actions)
                note.notice?.let { CloudNotice(it, actions.onNoticeLog, actions.onNoticeDecline, actions.onNoticeAccept) }
            }
            ModelRow(stringResource(R.string.note_text_model), note.textModel, actions.onDownloadText, actions.onTextOnMobileData)
            ModelRow(stringResource(R.string.note_voice_model), note.voiceModel, actions.onDownloadVoice)
        }
    }
}

@Composable
private fun TextPane(note: NoteUi, actions: LogActions) {
    val c = PennyTheme.colors
    val style = PennyTheme.type.s16.colored(c.ink)
    // The letters show at once. The note comes back from the view model a moment later, and drawing that echo would drop fast typing.
    var field by remember { mutableStateOf(TextFieldValue(note.text, TextRange(note.text.length))) }
    val sent = remember { mutableListOf<String>() }
    LaunchedEffect(note.text) {
        val echo = sent.lastIndexOf(note.text)
        if (echo >= 0) {
            sent.subList(0, echo + 1).clear()
        } else if (note.text != field.text) {
            sent.clear()
            field = TextFieldValue(note.text, TextRange(note.text.length))
        }
    }
    BasicTextField(
        field,
        {
            val changed = it.text != field.text
            field = it
            if (changed) {
                sent += it.text
                actions.onNote(it.text)
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = NOTE_MIN).semantics { contentDescription = "" },
        textStyle = style,
        cursorBrush = SolidColor(c.ink),
        enabled = !note.busy,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        decorationBox = { inner ->
            Box {
                if (field.text.isEmpty()) BasicText(stringResource(R.string.note_placeholder), style = style.colored(c.mutedDim))
                inner()
            }
        },
    )
}

@Composable
private fun VoicePane(note: NoteUi, actions: LogActions) {
    val c = PennyTheme.colors
    val ask = rememberMicPermission(actions.onMicPermission)
    LaunchedEffect(note.speech) { if (note.speech is SpeechUi.NeedsPermission) ask() }
    val listening = note.speech as? SpeechUi.Listening
    Column(
        Modifier.fillMaxWidth().heightIn(min = NOTE_MIN),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
    ) {
        val label = stringResource(if (listening != null) R.string.note_mic_stop else R.string.note_mic_start)
        Box(Modifier.clickable(role = Role.Button, onClick = actions.onMic).semantics { contentDescription = label }) {
            PennyMark(
                VOICE_ORB,
                mood = if (listening !=
                    null
                ) {
                    PennyMood.LISTENING
                } else {
                    PennyMood.REST
                },
                level = listening?.level ?: 0f,
                still = listening == null,
            )
        }
        BasicText(
            stringResource(
                when (note.speech) {
                    is SpeechUi.Listening -> R.string.note_listening
                    SpeechUi.NothingHeard -> R.string.note_nothing_heard
                    is SpeechUi.PermissionDenied -> R.string.note_mic_denied
                    SpeechUi.Failed, SpeechUi.NotAvailable -> R.string.note_mic_failed
                    else -> R.string.note_say_it
                },
            ),
            style = PennyTheme.type.s13.colored(c.muted).copy(textAlign = TextAlign.Center),
        )
        listening?.partial?.takeIf { it.isNotBlank() }?.let { BasicText(it, style = PennyTheme.type.s15.colored(c.ink).copy(textAlign = TextAlign.Center)) }
    }
}

/** A model the person may have but hasn't downloaded: its size and Download, then the progress. Ready or not offered: nothing. */
@Composable
private fun ModelRow(name: String, availability: ModelAvailability, onDownload: () -> Unit, onMobileData: (() -> Unit)? = null) {
    val c = PennyTheme.colors
    when (availability) {
        is ModelAvailability.CanDownload -> Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
        ) {
            TablerIcon("download", size = 16.dp, tint = c.muted)
            Column(Modifier.weight(1f)) {
                BasicText(name, style = PennyTheme.type.s13.medium())
                val sub = when {
                    availability.spaceShortBytes > 0 -> stringResource(R.string.note_model_space, mb(availability.spaceShortBytes))
                    availability.failed -> stringResource(R.string.note_model_failed)
                    else -> stringResource(R.string.note_model_size, mb(availability.sizeBytes))
                }
                BasicText(sub, style = PennyTheme.type.s115.colored(if (availability.failed) c.bad else c.muted))
            }
            if (availability.spaceShortBytes <= 0) {
                PennyButton(
                    stringResource(R.string.note_download),
                    onDownload,
                    style = ButtonStyle.Outline,
                    size = ButtonSize.Compact,
                    modifier = Modifier.width(DOWNLOAD_W),
                )
            }
        }
        is ModelAvailability.Downloading -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
            val pct = if (availability.totalBytes > 0) (availability.doneBytes * PERCENT / availability.totalBytes).toInt() else 0
            BasicText(
                stringResource(if (availability.paused) R.string.note_model_paused else R.string.note_model_downloading, name, pct),
                style = PennyTheme.type.s12.colored(c.muted),
            )
            ThinProgress(pct / PERCENT.toFloat())
            if (availability.paused && onMobileData != null) {
                PennyButton(stringResource(R.string.note_mobile_data), onMobileData, style = ButtonStyle.Outline, size = ButtonSize.Compact)
            }
        }
        else -> Unit
    }
}

@Composable
private fun TickRow(note: NoteUi, actions: LogActions) {
    val c = PennyTheme.colors
    val lines = note.text.lines().count { it.isNotBlank() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            when {
                note.busy -> stringResource(R.string.note_reading)
                note.heard -> stringResource(R.string.note_check_heard)
                note.gaps.isNotEmpty() -> gapText(note.gaps, note.cloud)
                lines == 0 -> stringResource(R.string.note_hint)
                else -> pluralLines(lines)
            },
            style = PennyTheme.type.s12.colored(if (note.gaps.isNotEmpty()) c.warn else c.muted),
            modifier = Modifier.weight(1f).padding(end = PennyTheme.spacing.s10),
        )
        // The one thing that would get a waiting line logged, beside the tick.
        when {
            NoteGap.TRANSFER in note.gaps -> GapButton(R.string.note_open_form, actions.onAdd)
            note.gaps.any { it.forCloud } && note.cloud == NoteCloudStop.SIGN_IN -> GapButton(R.string.note_sign_in, actions.onSignIn)
        }
        val enabled = lines > 0 && !note.busy
        val label = stringResource(R.string.note_tick)
        Box(
            Modifier.size(TICK_TOUCH).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = actions.onTick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(Modifier.size(TICK).background(if (enabled) c.accent else c.fillSubtle, CircleShape), contentAlignment = Alignment.Center) {
                TablerIcon("check", size = 18.dp, tint = if (enabled) c.onAccent else c.mutedDim)
            }
        }
    }
}

@Composable
private fun pluralLines(n: Int) = if (n == 1) stringResource(R.string.note_one_line) else stringResource(R.string.note_lines, n)

@Composable
private fun GapButton(label: Int, onClick: () -> Unit) {
    PennyButton(
        stringResource(label),
        onClick,
        Modifier.width(DOWNLOAD_W).padding(end = PennyTheme.spacing.s8),
        style = ButtonStyle.Outline,
        size = ButtonSize.Compact,
    )
}

/** What reading the line better could fix; a missing amount or account is for the person to say. */
private val NoteGap.forCloud: Boolean get() = this == NoteGap.CATEGORY || this == NoteGap.UNREAD

@Composable
private fun gapText(gaps: List<NoteGap>, cloud: NoteCloudStop): String {
    val unread = gaps.all { it.forCloud }
    return stringResource(
        when {
            unread && cloud == NoteCloudStop.SIGN_IN -> R.string.note_gap_sign_in
            unread && cloud == NoteCloudStop.OFFLINE -> R.string.note_gap_offline
            gaps.all { it == NoteGap.AMOUNT } -> R.string.note_gap_amount
            gaps.all { it == NoteGap.ACCOUNT } -> R.string.note_gap_account
            gaps.all { it == NoteGap.CATEGORY } -> R.string.note_gap_category
            gaps.all { it == NoteGap.TRANSFER } -> R.string.note_gap_transfer
            else -> R.string.note_gap_any
        },
    )
}

/** "Logged today": the table (type, description and cost in view; category, account, date and time scroll), or the empty box. */
@Composable
internal fun LoggedToday(state: HomeUiState, actions: LogActions) {
    val c = PennyTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s4), verticalAlignment = Alignment.Bottom) {
            BasicText(stringResource(R.string.today_title), style = PennyTheme.type.s15.medium(), modifier = Modifier.weight(1f))
            if (state.today.isNotEmpty()) {
                BasicText(
                    if (state.today.size == 1) stringResource(R.string.today_one) else stringResource(R.string.today_count, state.today.size),
                    style = PennyTheme.type.s12.colored(c.muted),
                )
            }
        }
        if (state.today.isEmpty()) {
            EmptyBox(stringResource(R.string.today_empty_note))
        } else {
            Table(state.today, actions)
        }
    }
}

@Composable
private fun Table(rows: List<TodayRow>, actions: LogActions) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Type, description and cost fill the visible width; the rest is a swipe away (item 10).
            val pad = PennyTheme.spacing.s12
            val desc = (maxWidth - TYPE_W - COST_W - pad * 2).coerceAtLeast(DESC_MIN)
            Column(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = pad)) {
                HeaderRow(desc)
                rows.forEachIndexed { i, r ->
                    if (i > 0) RowDivider(Modifier.width(desc + TYPE_W + COST_W + CAT_W + ACCT_W + WHEN_W + RM_W))
                    TableRow(r, desc, actions)
                }
            }
        }
    }
}

@Composable
private fun HeaderRow(desc: Dp) {
    val style = PennyTheme.type.s11.colored(PennyTheme.colors.muted)
    Row(Modifier.padding(vertical = PennyTheme.spacing.s10)) {
        BasicText(stringResource(R.string.col_type), style = style, modifier = Modifier.width(TYPE_W))
        BasicText(stringResource(R.string.col_description), style = style, modifier = Modifier.width(desc))
        BasicText(
            stringResource(R.string.col_cost),
            style = style.copy(textAlign = TextAlign.End),
            modifier = Modifier.width(COST_W).padding(end = PennyTheme.spacing.s8),
        )
        BasicText(stringResource(R.string.col_category), style = style, modifier = Modifier.width(CAT_W))
        BasicText(stringResource(R.string.col_account), style = style, modifier = Modifier.width(ACCT_W))
        BasicText(stringResource(R.string.col_when), style = style, modifier = Modifier.width(WHEN_W))
    }
}

@Composable
private fun TableRow(r: TodayRow, desc: Dp, actions: LogActions) {
    val c = PennyTheme.colors
    val tone = when (r.mode) {
        AddMode.EXPENSE -> c.neg
        AddMode.INCOME -> c.pos
        AddMode.TRANSFER -> c.signal
    }
    Row(Modifier.heightIn(min = ROW_H), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(TYPE_W)) {
            PennyTag(
                stringResource(
                    when (r.mode) {
                        AddMode.EXPENSE -> R.string.type_expense
                        AddMode.INCOME -> R.string.type_income
                        AddMode.TRANSFER -> R.string.type_transfer
                    },
                ),
                background = tone.copy(alpha = TAG_ALPHA),
                contentColor = tone,
            )
        }
        DescriptionCell(r, desc, actions)
        val sign = when (r.mode) {
            AddMode.EXPENSE -> "−"
            AddMode.INCOME -> "+"
            AddMode.TRANSFER -> ""
        }
        EditCell(
            MoneyFormatter.format(r.amount),
            Modifier.width(COST_W).padding(end = PennyTheme.spacing.s8),
            stringResource(R.string.col_cost),
            prefix = sign,
            editText = (r.amount.minor / PAISE).toString().let {
                if (r.amount.minor % PAISE ==
                    0L
                ) {
                    it
                } else {
                    MoneyFormatter.format(r.amount).filter { ch -> ch.isDigit() || ch == '.' }
                }
            },
            number = true,
            color = if (r.mode == AddMode.INCOME) {
                c.pos
            } else if (r.mode == AddMode.TRANSFER) {
                c.muted
            } else {
                c.ink
            },
        ) { text -> (ExpressionEvaluator.evaluate(text) as? ExpressionResult.Ok)?.let { actions.onAmount(r.id, it.amount) } }
        Box(Modifier.width(CAT_W)) {
            if (r.mode == AddMode.TRANSFER) {
                BasicText(stringResource(R.string.type_transfer), style = PennyTheme.type.s125.colored(c.muted))
            } else {
                val kind = if (r.mode == AddMode.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
                CellButton(r.categoryName ?: stringResource(R.string.cell_pick_category), r.categoryIcon) { actions.onPicker(HomePicker.Category(r.id, kind)) }
            }
        }
        Box(Modifier.width(ACCT_W)) {
            if (r.mode == AddMode.TRANSFER) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
                    CellButton(r.accountName ?: "—", null, Modifier.weight(1f)) { actions.onPicker(HomePicker.Account(r.id, TransferSide.FROM)) }
                    TablerIcon("arrow-right", size = 12.dp, tint = c.muted)
                    CellButton(r.peerAccountName ?: "—", null, Modifier.weight(1f)) { actions.onPicker(HomePicker.Account(r.id, TransferSide.TO)) }
                }
            } else {
                CellButton(r.accountName ?: stringResource(R.string.cell_pick_account), null) { actions.onPicker(HomePicker.Account(r.id, null)) }
            }
        }
        Column(Modifier.width(WHEN_W).clickable(role = Role.Button) { actions.onPicker(HomePicker.When(r.id)) }.padding(vertical = PennyTheme.spacing.s4)) {
            BasicText(DateLabels.dayMonth(r.date), style = PennyTheme.type.s125.colored(c.ink))
            BasicText(clockText(r.time), style = PennyTheme.type.s115.colored(c.muted))
        }
        val remove = stringResource(R.string.cell_remove)
        Box(
            Modifier.size(RM_W).clickable(role = Role.Button) { actions.onPicker(HomePicker.Delete(r.id)) }.semantics { contentDescription = remove },
            contentAlignment = Alignment.Center,
        ) { TablerIcon("x", size = 14.dp, tint = c.muted) }
    }
}

/** What it was, in the person's own words, and why the row deserves another look. */
@Composable
private fun DescriptionCell(r: TodayRow, desc: Dp, actions: LogActions) {
    val c = PennyTheme.colors
    Column(Modifier.width(desc).padding(vertical = PennyTheme.spacing.s4)) {
        // With no words of their own yet, the category stands in, dimmed, and the edit starts empty.
        EditCell(
            r.description,
            Modifier.fillMaxWidth(),
            stringResource(R.string.col_description),
            editText = r.note.orEmpty(),
            color = if (r.note == null) c.mutedDim else c.ink,
            pencil = true,
        ) { actions.onDescription(r.id, it) }
        val flag = when (r.review) {
            ReviewReason.POSSIBLE_DUPLICATE -> R.string.today_similar
            ReviewReason.CATEGORY_GUESSED -> R.string.today_guessed
            else -> null
        }
        flag?.let {
            BasicText(
                stringResource(it),
                style = PennyTheme.type.s105.colored(c.warn),
                modifier = Modifier.padding(start = PennyTheme.spacing.s8, bottom = PennyTheme.spacing.s4),
            )
        }
    }
}

/** A cell that looks like the field it is (Udit, 22 Dec 2026) and opens for typing on tap; the edit is saved when the field loses focus or Done is pressed. */
@Composable
private fun EditCell(
    shown: String,
    modifier: Modifier,
    label: String,
    prefix: String = "",
    editText: String = shown,
    number: Boolean = false,
    color: Color = PennyTheme.colors.ink,
    pencil: Boolean = false,
    onCommit: (String) -> Unit,
) {
    val c = PennyTheme.colors
    var editing by remember { mutableStateOf(false) }
    var text by remember(shown) { mutableStateOf(editText) }
    val focus = remember { FocusRequester() }
    val style = PennyTheme.type.s13.colored(color).copy(textAlign = if (number) TextAlign.End else TextAlign.Start)
    val shape = RoundedCornerShape(PennyTheme.radii.r8)
    Box(modifier.padding(end = PennyTheme.spacing.s6)) {
        if (editing) {
            var focused by remember { mutableStateOf(false) }
            val commit = {
                editing = false
                if (text.trim() != editText.trim()) onCommit(text)
            }
            BasicTextField(
                text,
                { text = it },
                singleLine = true,
                textStyle = style,
                cursorBrush = SolidColor(c.ink),
                keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                modifier = Modifier.fillMaxWidth().background(c.fillSubtle, shape).padding(horizontal = PennyTheme.spacing.s6, vertical = PennyTheme.spacing.s6)
                    .focusRequester(focus)
                    .onFocusChanged {
                        if (focused && !it.isFocused) commit()
                        focused = it.isFocused
                    }
                    .semantics { contentDescription = label },
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        } else {
            val edit = stringResource(R.string.cell_edit)
            Row(
                Modifier.fillMaxWidth().background(c.fillSubtle, shape).clickable(onClickLabel = edit, role = Role.Button) {
                    text = editText
                    editing = true
                }.padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s6)
                    .semantics(mergeDescendants = true) { contentDescription = "$label: $prefix$shown" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5),
            ) {
                BasicText(prefix + shown, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (pencil) TablerIcon("pencil", size = 12.dp, tint = c.mutedDim)
            }
        }
    }
}

@Composable
private fun CellButton(text: String, icon: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = PennyTheme.colors
    Row(
        modifier.padding(
            end = PennyTheme.spacing.s6,
        ).background(c.fillSubtle, RoundedCornerShape(PennyTheme.radii.r8)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s6),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5),
    ) {
        icon?.let { TokenIcon(it, size = 13.dp, tint = c.muted) }
        BasicText(
            text,
            style = PennyTheme.type.s125.colored(c.ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        TablerIcon("chevron-down", size = 11.dp, tint = c.mutedDim)
    }
}

/** The picker a cell opened: the same category and account overlays as the logger, the calendar and clock, or the delete confirm. */
@Composable
internal fun HomePickers(state: HomeUiState, actions: LogActions) {
    val picker = state.picker ?: return
    val close = { actions.onPicker(null) }
    val row = state.today.firstOrNull { r ->
        r.id == when (picker) {
            is HomePicker.Category -> picker.rowId
            is HomePicker.Account -> picker.rowId
            is HomePicker.When -> picker.rowId
            is HomePicker.Delete -> picker.rowId
        }
    } ?: return
    when (picker) {
        is HomePicker.Category -> {
            val income = picker.kind == CategoryKind.INCOME
            PickListDialog(
                title = stringResource(if (income) R.string.pick_income_category else R.string.pick_category),
                subtitle = null,
                items = (if (income) state.incomeCategories else state.expenseCategories).map {
                    PickItem(it.id, it.name, it.icon, it.bucket?.name ?: stringResource(R.string.pick_income_meta).takeIf { income })
                },
                selectedId = row.categoryId,
                addLabel = stringResource(R.string.pick_new_category),
                onPick = { actions.onCategory(row.id, it) },
                onAdd = { actions.onNewCategory(picker) },
                onDismiss = close,
                capsTrailing = true,
            )
        }
        is HomePicker.Account -> {
            val hide = LocalLockSafe.current
            PickListDialog(
                title = stringResource(
                    when (picker.side) {
                        TransferSide.FROM -> R.string.pick_account_from
                        TransferSide.TO -> R.string.pick_account_to
                        null -> if (row.mode == AddMode.INCOME) R.string.pick_account_into else R.string.pick_account_paid
                    },
                ),
                subtitle = null,
                items = state.accounts.map {
                    PickItem(it.account.id, it.account.name, it.account.icon, if (hide) null else MoneyFormatter.formatRounded(Money(it.balanceMinor)))
                },
                selectedId = if (picker.side == TransferSide.TO) null else row.accountId,
                addLabel = stringResource(R.string.pick_new_account),
                onPick = { actions.onAccount(row.id, picker.side, it) },
                onAdd = { actions.onNewAccount(picker) },
                onDismiss = close,
            )
        }
        is HomePicker.When -> DateTimeDialog(row.date, row.time, state.now, onSave = { d, t -> actions.onWhen(row.id, d, t) }, onDismiss = close)
        is HomePicker.Delete -> PennyConfirmDialog(
            glyph = "trash",
            title = stringResource(R.string.delete_title),
            summary = stringResource(R.string.delete_body, row.description, MoneyFormatter.format(row.amount)),
            no = stringResource(R.string.today_delete_no),
            yes = stringResource(R.string.today_delete_yes),
            onNo = close,
            onYes = { actions.onDelete(row.id) },
        )
    }
}

private fun mb(bytes: Long) = ((bytes + MB - 1) / MB).toString()

private const val MB = 1_048_576L
private const val PERCENT = 100L
private const val PAISE = 100L
private const val TAG_ALPHA = 0.12f
private val NOTE_MIN = 96.dp
private val VOICE_ORB = 72.dp
private val TICK = 40.dp
private val TICK_TOUCH = 48.dp
private val DOWNLOAD_W = 104.dp
private val ROW_H = 48.dp
private val TYPE_W = 84.dp
private val COST_W = 92.dp
private val DESC_MIN = 96.dp
private val CAT_W = 150.dp
private val ACCT_W = 170.dp
private val WHEN_W = 84.dp
private val RM_W = 40.dp
