package app.pennypulse.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pennypulse.core.actions.note.NoteAnswer
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.DialogHeader
import app.pennypulse.core.ui.components.LocalLockSafe
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennyDialog
import app.pennypulse.core.ui.components.PennyTag
import app.pennypulse.core.ui.components.PennyTextField
import app.pennypulse.core.ui.components.PickItem
import app.pennypulse.core.ui.components.PickListDialog
import app.pennypulse.core.ui.components.PickRow
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.clockText
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.note.DayNotes
import app.pennypulse.domain.note.NoteQuestionKind
import app.pennypulse.domain.review.ReviewReason
import java.time.LocalDate

/** Today and the 60 days before it, newest first. */
@Composable
internal fun DayDialog(note: NoteUi, actions: LogActions) {
    val title = stringResource(R.string.note_choose_day)
    PennyDialog(title, { actions.onChooseDay(false) }) {
        DialogHeader(title, { actions.onChooseDay(false) })
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
            for (back in 0L..DayNotes.DAYS_KEPT) {
                val day = note.today.minusDays(back)
                PickRow(dayName(day, note.today), selected = day == note.day, onClick = { actions.onDay(day) }) {
                    TablerIcon("note", size = 16.dp, tint = PennyTheme.colors.muted)
                }
            }
        }
    }
}

@Composable
private fun dayName(day: LocalDate, today: LocalDate): String = when (day) {
    today -> stringResource(R.string.today_word)
    today.minusDays(1) -> stringResource(R.string.note_yesterday)
    else -> DateLabels.weekdayDayMonth(day)
}

/** The floating window for one thing the note left unclear: options where there are options, else a field to type in. */
@Composable
internal fun QuestionDialog(state: HomeUiState, question: LineQuestion, actions: LogActions) {
    val q = question.question
    val close = { actions.onAsk(null) }
    val item = q.item.ifEmpty { question.line }
    val amount = q.amount?.let { MoneyFormatter.format(it) }
    when (q.kind) {
        NoteQuestionKind.CATEGORY -> {
            val income = q.mode == AddMode.INCOME
            PickListDialog(
                title = if (amount == null) stringResource(R.string.ask_category, item) else stringResource(R.string.ask_category_amount, item, amount),
                subtitle = question.line.takeIf { it != item },
                items = (if (income) state.incomeCategories else state.expenseCategories).map { PickItem(it.id, it.name, it.icon, null) },
                selectedId = null,
                addLabel = stringResource(R.string.pick_new_category),
                onPick = { actions.onAnswer(question, NoteAnswer.Category(it)) },
                onAdd = { actions.onNewForQuestion(question) },
                onDismiss = close,
            )
        }
        NoteQuestionKind.ACCOUNT -> {
            val hide = LocalLockSafe.current
            PickListDialog(
                title = stringResource(if (q.mode == AddMode.INCOME) R.string.pick_account_into else R.string.pick_account_paid),
                subtitle = question.line,
                items = state.accounts.map {
                    PickItem(it.account.id, it.account.name, it.account.icon, if (hide) null else MoneyFormatter.formatRounded(Money(it.balanceMinor)))
                },
                selectedId = null,
                addLabel = stringResource(R.string.pick_new_account),
                onPick = { actions.onAnswer(question, NoteAnswer.Account(it)) },
                onAdd = { actions.onNewForQuestion(question) },
                onDismiss = close,
            )
        }
        NoteQuestionKind.AMOUNT -> TypedDialog(
            title = stringResource(R.string.ask_amount, item),
            line = question.line,
            start = "",
            number = true,
            no = stringResource(R.string.ask_later),
            onNo = close,
            onDismiss = close,
        ) { typed -> amountOf(typed)?.let { actions.onAnswer(question, NoteAnswer.Amount(it)) } }
        NoteQuestionKind.DOUBTFUL_AMOUNT -> TypedDialog(
            title = stringResource(R.string.ask_doubt, item, amount.orEmpty()),
            line = question.line,
            start = q.amount?.let { plain(it) }.orEmpty(),
            number = true,
            no = stringResource(R.string.ask_doubt_right),
            onNo = { actions.onAnswer(question, NoteAnswer.Dismiss) },
            onDismiss = close,
        ) { typed ->
            amountOf(typed)?.let { actions.onAnswer(question, if (it == q.amount) NoteAnswer.Dismiss else NoteAnswer.Amount(it)) }
        }
        NoteQuestionKind.UNREAD -> TypedDialog(
            title = stringResource(R.string.ask_unread),
            line = question.line,
            start = question.line,
            number = false,
            no = stringResource(R.string.ask_later),
            onNo = close,
            onDismiss = close,
        ) { typed -> if (typed.isNotBlank()) actions.onRewrite(question, typed) }
        NoteQuestionKind.TRANSFER -> PennyConfirmDialog(
            glyph = "arrows-down-up",
            title = stringResource(R.string.note_gap_transfer),
            summary = question.line,
            no = stringResource(R.string.ask_later),
            yes = stringResource(R.string.note_open_form),
            onNo = close,
            onYes = {
                actions.onAnswer(question, NoteAnswer.Dismiss)
                actions.onAdd()
            },
            danger = false,
        )
    }
}

@Composable
private fun TypedDialog(
    title: String,
    line: String,
    start: String,
    number: Boolean,
    no: String,
    onNo: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var typed by remember(title, line) { mutableStateOf(start) }
    PennyDialog(title, onDismiss, centered = true) {
        DialogHeader(title, onDismiss, subtitle = line)
        PennyTextField(
            typed,
            { typed = it },
            Modifier.fillMaxWidth(),
            keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
            contentDescription = title,
        )
        Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s12), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
            PennyButton(no, onNo, Modifier.weight(1f), style = ButtonStyle.Quiet, size = ButtonSize.Compact)
            PennyButton(stringResource(R.string.ask_save), { onSave(typed) }, Modifier.weight(1f), size = ButtonSize.Compact)
        }
    }
}

private fun amountOf(typed: String): Money? = (ExpressionEvaluator.evaluate(typed) as? ExpressionResult.Ok)?.amount?.takeIf { it.minor > 0 }

/** The amount as it would be typed: no rupee sign or grouping, paise only when there are some. */
internal fun plain(amount: Money): String =
    if (amount.minor % PAISE == 0L) {
        (amount.minor / PAISE).toString()
    } else {
        MoneyFormatter.format(amount).filter { it.isDigit() || it == '.' }
    }

/** The day's entries, all of them, to look through, correct in place and confirm (Udit, 25 Dec 2026). */
@Composable
internal fun ReviewDialog(state: HomeUiState, review: DayReview, actions: LogActions) {
    val c = PennyTheme.colors
    val title = stringResource(R.string.review_title, dayName(review.day, state.now))
    PennyDialog(title, actions.onCloseReview) {
        DialogHeader(
            title,
            actions.onCloseReview,
            subtitle = if (review.rows.size == 1) stringResource(R.string.today_one) else stringResource(R.string.today_count, review.rows.size),
        )
        review.rows.forEachIndexed { i, row ->
            if (i > 0) RowDivider(color = c.dividerSoft)
            ReviewEntry(row, actions)
        }
        PennyButton(
            stringResource(R.string.review_confirm),
            { actions.onConfirmReview(review) },
            Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s14),
        )
    }
}

/** What it was and what it cost, then its category, account and time; each is edited where it stands. */
@Composable
private fun ReviewEntry(r: TodayRow, actions: LogActions) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s9), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SourceMark(r.origin)
            EditCell(
                r.description,
                Modifier.weight(1f),
                stringResource(R.string.col_description),
                editText = r.note.orEmpty(),
                color = if (r.note == null) c.mutedDim else c.ink,
                pencil = true,
            ) { actions.onDescription(r.id, it) }
            EditCell(
                MoneyFormatter.format(r.amount),
                Modifier.width(COST_W),
                stringResource(R.string.col_cost),
                prefix = when (r.mode) {
                    AddMode.EXPENSE -> "−"
                    AddMode.INCOME -> "+"
                    AddMode.TRANSFER -> ""
                },
                editText = plain(r.amount),
                number = true,
                color = when (r.mode) {
                    AddMode.INCOME -> c.pos
                    AddMode.TRANSFER -> c.muted
                    AddMode.EXPENSE -> c.ink
                },
            ) { text -> amountOf(text)?.let { actions.onAmount(r.id, it) } }
            val remove = stringResource(R.string.cell_remove)
            Box(
                Modifier.size(RM_W).clickable(role = Role.Button) { actions.onPicker(HomePicker.Delete(r.id)) }.semantics { contentDescription = remove },
                contentAlignment = Alignment.Center,
            ) { TablerIcon("x", size = 14.dp, tint = c.muted) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (r.mode == AddMode.TRANSFER) {
                CellButton(r.accountName ?: "—", null, Modifier.weight(1f)) { actions.onPicker(HomePicker.Account(r.id, TransferSide.FROM)) }
                CellButton(r.peerAccountName ?: "—", null, Modifier.weight(1f)) { actions.onPicker(HomePicker.Account(r.id, TransferSide.TO)) }
            } else {
                val kind = if (r.mode == AddMode.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
                CellButton(r.categoryName ?: stringResource(R.string.cell_pick_category), r.categoryIcon, Modifier.weight(1f)) {
                    actions.onPicker(HomePicker.Category(r.id, kind))
                }
                CellButton(r.accountName ?: stringResource(R.string.cell_pick_account), null, Modifier.weight(1f)) {
                    actions.onPicker(HomePicker.Account(r.id, null))
                }
            }
            BasicText(
                clockText(r.time),
                style = PennyTheme.type.s115.colored(c.muted),
                modifier = Modifier.clickable(role = Role.Button) { actions.onPicker(HomePicker.When(r.id)) }.padding(PennyTheme.spacing.s6),
            )
        }
        val flag = when (r.review) {
            ReviewReason.POSSIBLE_DUPLICATE -> R.string.today_similar
            ReviewReason.CATEGORY_GUESSED -> R.string.today_guessed
            else -> null
        }
        r.counterparty?.let {
            val id = if (r.mode == AddMode.INCOME) R.string.sms_from_payee else R.string.sms_to_payee
            BasicText(stringResource(id, it), style = PennyTheme.type.s105.colored(c.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        flag?.let { BasicText(stringResource(it), style = PennyTheme.type.s105.colored(c.warn)) }
    }
}

/** How an entry got here: from the note, or from a bank message. */
@Composable
private fun SourceMark(origin: EntryOrigin?) {
    when (origin) {
        EntryOrigin.NOTE -> {
            val label = stringResource(R.string.from_note)
            Box(Modifier.padding(end = PennyTheme.spacing.s6)) {
                TablerIcon("note", size = 14.dp, tint = PennyTheme.colors.muted, contentDescription = label)
            }
        }
        EntryOrigin.SMS -> Box(Modifier.padding(end = PennyTheme.spacing.s6)) { PennyTag(stringResource(R.string.from_sms)) }
        null -> Unit
    }
}

private const val PAISE = 100L
private val COST_W = 92.dp
private val RM_W = 40.dp
