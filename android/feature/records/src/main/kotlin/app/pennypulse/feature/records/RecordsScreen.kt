package app.pennypulse.feature.records

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ChoiceChip
import app.pennypulse.core.ui.components.EmptyBox
import app.pennypulse.core.ui.components.HeaderStat
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.OutlineIconButton
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyConfirmDialog
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennyStatHeader
import app.pennypulse.core.ui.components.PennyTag
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.SheetStyle
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.CapFontScale
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.tightLine
import app.pennypulse.domain.budget.DayGroup
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.budget.RecordFilter
import app.pennypulse.domain.budget.RecordRow
import app.pennypulse.domain.budget.RecordsModel
import app.pennypulse.domain.budget.RecordsView
import app.pennypulse.domain.budget.filtered
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.review.ReviewReason
import java.time.LocalDate

class RecordsActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onOpen: (String) -> Unit = {},
    val onClose: () -> Unit = {},
    val onLogExpense: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onAskDelete: () -> Unit = {},
    val onKeep: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onFilter: (RecordFilter) -> Unit = {},
    val onClearEvidence: () -> Unit = {},
)

/** [onEditTransaction] opens the logger in edit mode on that transaction (P7 §0.2.1). */
@Composable
fun RecordsRoute(
    onLogExpense: () -> Unit,
    onEditTransaction: (String) -> Unit,
    /** From a chat evidence chip: the period (blank for the current one) and then the entry ids to show. */
    evidence: List<String>? = null,
    onEvidenceShown: () -> Unit = {},
    /** Home's "To review" card asked for what waits. */
    showReview: Boolean = false,
    onReviewShown: () -> Unit = {},
    viewModel: RecordsViewModel = hiltViewModel(),
) {
    LaunchedEffect(evidence) {
        if (evidence != null && evidence.size > 1) {
            viewModel.showEvidence(evidence.first().ifBlank { null }, evidence.drop(1).toSet())
            onEvidenceShown()
        }
    }
    LaunchedEffect(showReview) {
        if (showReview) {
            viewModel.setFilter(RecordFilter.TO_REVIEW)
            onReviewShown()
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is RecordsEffect.Deleted -> if (e.transfer) {
                    toast.show(res.getString(R.string.toast_transfer_deleted_title), res.getString(R.string.toast_transfer_deleted_sub))
                } else {
                    toast.show(res.getString(R.string.toast_deleted_title), res.getString(R.string.records_toast_deleted_sub))
                }
                is RecordsEffect.Failed ->
                    toast.show(res.getString(R.string.toast_failed), if (e.error == PennyError.NotFound) res.getString(R.string.error_txn_not_found) else null)
            }
        }
    }
    RecordsContent(
        state,
        RecordsActions(
            viewModel::previous, viewModel::next, viewModel::open, viewModel::close, onLogExpense,
            { viewModel.startEdit()?.let(onEditTransaction) }, viewModel::askDelete, viewModel::keep, viewModel::delete, viewModel::setFilter,
            viewModel::clearEvidence,
        ),
    )
}

@Composable
fun RecordsContent(state: RecordsUiState, actions: RecordsActions) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            val data = state.data
            CapFontScale { Header(data, state.filter, state.toReview.size, state.evidence.size, actions) }
            if (data != null) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(PennyTheme.spacing.s14),
                ) {
                    val shown = data.model.filtered(state.filter, state.toReview.keys).only(state.evidence)
                    if (data.model.isEmpty) {
                        Empty(actions.onLogExpense)
                    } else if (shown.isEmpty) {
                        FilteredEmpty(state.filter)
                    }
                    shown.days.forEach { DayBlock(it, state.toReview, actions.onOpen) }
                }
            } else {
                Box(Modifier.weight(1f))
            }
        }
        state.selected?.let { TxnSheet(it, state, actions) }
        state.selected?.takeIf { state.confirmDelete }?.let { DeleteDialog(it, actions) }
    }
}

/** The rows a chat answer pointed at; everything when there are none. */
private fun RecordsModel.only(ids: Set<String>) = if (ids.isEmpty()) {
    this
} else {
    copy(days = days.map { day -> day.copy(rows = day.rows.filter { it.txn.id in ids }) }.filter { it.rows.isNotEmpty() })
}

@Composable
private fun Header(data: RecordsView?, filter: RecordFilter, toReview: Int, evidence: Int, actions: RecordsActions) {
    val c = PennyTheme.colors
    val s = data?.model?.summary
    val footer = s?.let {
        if (it.transactionCount == 1) {
            stringResource(R.string.records_count_one, it.loggedDays, it.elapsedDays)
        } else {
            stringResource(R.string.records_count, it.transactionCount, it.loggedDays, it.elapsedDays)
        }
    }
    PennyStatHeader(
        periodLabel = data?.let { DateLabels.range(it.span.startsOn, it.span.endsOn) } ?: "—",
        hasPrevious = data?.hasPrevious == true,
        hasNext = data?.hasNext == true,
        onPrevious = actions.onPrevious,
        onNext = actions.onNext,
        previousDescription = stringResource(R.string.records_prev_period),
        nextDescription = stringResource(R.string.records_next_period),
        stats = listOf(
            HeaderStat(stringResource(R.string.records_expense), MoneyFormatter.formatRounded(s?.expense ?: Money.ZERO), c.ink),
            HeaderStat(stringResource(R.string.records_income), MoneyFormatter.formatRounded(s?.income ?: Money.ZERO), c.pos),
            HeaderStat(
                stringResource(R.string.records_net),
                MoneyFormatter.formatRounded(s?.net ?: Money.ZERO),
                if (s?.net?.isNegative ==
                    true
                ) {
                    c.neg
                } else {
                    c.pos
                },
            ),
        ),
        footer = footer,
        below = { FilterChips(filter, toReview, evidence, actions) },
    )
}

/** `.fchips`: All / Expense / Income / To review, 6dp apart (PP-D64). To review carries its count in a `signal` badge (comp `.fchips em`). */
@Composable
private fun FilterChips(filter: RecordFilter, toReview: Int, evidence: Int, actions: RecordsActions) {
    val onFilter = actions.onFilter
    val labels = listOf(
        RecordFilter.ALL to R.string.records_filter_all,
        RecordFilter.EXPENSE to R.string.records_filter_expense,
        RecordFilter.INCOME to R.string.records_filter_income,
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Only while showing a chat answer's entries; tapping it, or any other chip, shows everything again.
        if (evidence > 0) {
            ChoiceChip(stringResource(R.string.records_filter_evidence, evidence), selected = true, onClick = actions.onClearEvidence)
        }
        labels.forEach { (f, label) -> ChoiceChip(stringResource(label), selected = evidence == 0 && f == filter, onClick = { onFilter(f) }) }
        val reviewLabel = stringResource(R.string.records_filter_review)
        val description = if (toReview > 0) stringResource(R.string.records_filter_review_count, toReview) else reviewLabel
        Box(Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
            ChoiceChip(reviewLabel, selected = filter == RecordFilter.TO_REVIEW, onClick = { onFilter(RecordFilter.TO_REVIEW) })
            if (toReview > 0) ReviewBadge(toReview, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp))
        }
    }
}

@Composable
private fun ReviewBadge(count: Int, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    BasicText(
        count.toString(),
        style = PennyTheme.type.s10.medium().colored(c.onSignal).copy(textAlign = TextAlign.Center),
        modifier = modifier.background(c.signal, RoundedCornerShape(PennyTheme.radii.pill)).widthIn(min = 16.dp)
            .padding(horizontal = PennyTheme.spacing.s4, vertical = PennyTheme.spacing.s1),
    )
}

/** A chip with nothing in this period (the comp's `.emptybox`, margin-top 30). */
@Composable
private fun FilteredEmpty(filter: RecordFilter) {
    val text = when (filter) {
        RecordFilter.INCOME -> R.string.records_no_income
        RecordFilter.TO_REVIEW -> R.string.records_no_review
        else -> R.string.records_no_expenses
    }
    EmptyBox(stringResource(text), Modifier.padding(top = 30.dp))
}

@Composable
private fun Empty(onLog: () -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 70.dp, start = 10.dp, end = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s13),
    ) {
        IconTile(glyph = "receipt-off", size = 52.dp, radius = PennyTheme.radii.r16, glyphSize = 22.dp, background = c.surface)
        BasicText(stringResource(R.string.records_empty_title), style = PennyTheme.type.s16.medium())
        BasicText(
            stringResource(R.string.records_empty_body),
            style = PennyTheme.type.s125.colored(c.mutedDim).leading(1.5f).copy(textAlign = TextAlign.Center),
        )
        PennyButton(stringResource(R.string.records_empty_action), onLog, Modifier.padding(top = PennyTheme.spacing.s2))
    }
}

@Composable
private fun DayBlock(day: DayGroup, toReview: Map<String, ReviewReason>, onOpen: (String) -> Unit) {
    val c = PennyTheme.colors
    Column(Modifier.padding(bottom = PennyTheme.spacing.s14)) {
        Row(
            Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s3, end = PennyTheme.spacing.s3, bottom = PennyTheme.spacing.s7),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(dayLabel(day), style = PennyTheme.type.s115.medium())
            BasicText(dayTotals(day), style = PennyTheme.type.s11.colored(c.muted))
        }
        PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r13) {
            Column {
                day.rows.forEachIndexed { i, row ->
                    if (i > 0) RowDivider()
                    TxnRow(row, toReview[row.txn.id]) { onOpen(row.txn.id) }
                }
            }
        }
    }
}

private fun dayTotals(day: DayGroup): String =
    listOfNotNull(
        day.expense.takeIf { it.minor > 0 }?.let { "−" + MoneyFormatter.formatExact(it) },
        day.income.takeIf { it.minor > 0 }?.let { "+" + MoneyFormatter.formatExact(it) },
    ).joinToString("   ")

@Composable
private fun TxnRow(row: RecordRow, review: ReviewReason?, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val t = row.txn
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        IconTile(
            glyph = "arrows-down-up",
            size = 34.dp,
            radius = PennyTheme.radii.r10,
            glyphSize = 17.dp,
            content = if (row.isTransfer) null else ({ TokenIcon(t.categoryIcon ?: "tabler:dots", size = 17.dp) }),
        )
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    rowTitle(row),
                    style = PennyTheme.type.s125,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                SourceMark(t.origin)
                if (review != null) ReviewTag()
            }
            (payeeLine(row, review) ?: review?.let { reviewReason(it) } ?: rowSub(row) ?: t.counterparty)?.let {
                BasicText(
                    it,
                    style = PennyTheme.type.s105.colored(c.muted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = PennyTheme.spacing.s1),
                )
            }
        }
        val description = stringResource(
            when {
                t.direction == "in" -> R.string.records_desc_income
                row.isTransfer -> R.string.records_desc_transfer
                else -> R.string.records_desc_expense
            },
            MoneyFormatter.format(t.amount),
        )
        val text = when {
            row.isTransfer -> MoneyFormatter.formatExact(t.amount)
            t.direction == "in" -> "+" + MoneyFormatter.formatExact(t.amount)
            else -> "−" + MoneyFormatter.formatExact(t.amount)
        }
        BasicText(
            text,
            style = PennyTheme.type.s135.colored(
                when {
                    row.isTransfer -> c.muted
                    t.direction == "in" -> c.pos
                    else -> c.neg
                },
            ),
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

/** For a bank message still to be checked: what it said moved, and to or from whom. */
@Composable
private fun payeeLine(row: RecordRow, review: ReviewReason?): String? {
    val who = row.txn.counterparty ?: return null
    if (review != ReviewReason.SMS_AUTO_ASSIGNED) return null
    val id = if (row.txn.direction == "in") R.string.records_sms_received else R.string.records_sms_sent
    return stringResource(id, MoneyFormatter.formatExact(row.txn.amount), who)
}

/** Beside the category: how the entry got here, when not typed into the form (Udit, 25 Dec 2026). */
@Composable
private fun SourceMark(origin: EntryOrigin?) {
    val gap = Modifier.padding(start = PennyTheme.spacing.s6)
    when (origin) {
        EntryOrigin.NOTE -> Box(gap) {
            TablerIcon("note", size = 13.dp, tint = PennyTheme.colors.muted, contentDescription = stringResource(R.string.records_from_note))
        }
        EntryOrigin.SMS -> PennyTag(stringResource(R.string.records_from_sms), gap)
        null -> Unit
    }
}

/** `.rvtag`: a small "Review" tag on a row still to check, `signal` at 22% under `ink` text. */
@Composable
private fun ReviewTag() {
    val c = PennyTheme.colors
    BasicText(
        stringResource(R.string.records_review_tag).uppercase(java.util.Locale.ROOT),
        style = PennyTheme.type.s9.medium().copy(letterSpacing = TAG_TRACKING.em).colored(c.ink),
        modifier = Modifier.padding(start = PennyTheme.spacing.s6).background(c.signal.copy(alpha = TAG_ALPHA), RoundedCornerShape(PennyTheme.radii.r4))
            .padding(horizontal = PennyTheme.spacing.s6, vertical = PennyTheme.spacing.s2),
    )
}

private const val TAG_ALPHA = 0.22f
private const val TAG_TRACKING = 0.06f

/** The reason as the row's subtitle (THEME.md §5). */
@Composable
private fun reviewReason(reason: ReviewReason): String =
    stringResource(
        when (reason) {
            ReviewReason.CATEGORY_GUESSED -> R.string.records_review_category_guessed
            ReviewReason.POSSIBLE_DUPLICATE -> R.string.records_review_possible_duplicate
            ReviewReason.SMS_AUTO_ASSIGNED -> R.string.records_review_sms_auto
            ReviewReason.LOCKED_QUICK_ADD -> R.string.records_review_locked
        },
    )

/** The comp's `dateLbl`: "Today", else "Tue 11 Aug". */
@Composable
private fun dateLabel(date: LocalDate, today: LocalDate): String =
    if (date == today) stringResource(R.string.txn_today) else DateLabels.weekdayDayMonth(date)

/**
 * S-RE-7, P7 §0.1.2: amount, date, the category row, then Note, Paid from / Received into (or From and To) and Date. Edit opens the
 * logger; the trash asks first. The sheet drags down to dismiss.
 */
@Composable
fun TxnSheet(row: RecordRow, state: RecordsUiState, actions: RecordsActions) {
    val c = PennyTheme.colors
    val t = row.txn
    val income = t.direction == "in" && !row.isTransfer
    PennySheet(onDismiss = actions.onClose, style = SheetStyle.Grab) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s2, bottom = PennyTheme.spacing.s16),
            horizontalAlignment = Alignment.End,
        ) {
            BasicText(
                (if (income) "+" else "") + MoneyFormatter.formatExact(t.amount),
                style = PennyTheme.type.s34.medium().colored(
                    when {
                        income -> c.pos
                        row.isTransfer -> c.ink
                        else -> c.neg
                    },
                ),
                // The comp's `.num` at 34px is a 40px line, tighter than Instrument Sans' own 1.22 (measured).
                modifier = Modifier.tightLine(PennyTheme.type.s34, AMOUNT_LINE),
            )
            BasicText(
                dateLabel(t.occurredOn, state.today),
                style = PennyTheme.type.s115.colored(c.muted),
                modifier = Modifier.padding(top = PennyTheme.spacing.s4),
            )
        }
        RowDivider(color = c.divider)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = PennyTheme.spacing.s13),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
        ) {
            IconTile(
                glyph = "arrows-down-up",
                size = 34.dp,
                radius = PennyTheme.radii.r10,
                glyphSize = 17.dp,
                tint = c.muted,
                content = if (row.isTransfer) null else ({ TokenIcon(t.categoryIcon ?: "tabler:dots", size = 17.dp, tint = c.muted) }),
            )
            Column(Modifier.weight(1f)) {
                val title = if (row.isTransfer) stringResource(R.string.txn_transfer_name, t.accountName ?: "?", t.peerAccountName ?: "?") else rowTitle(row)
                BasicText(title, style = PennyTheme.type.s14.medium(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = when {
                    row.isTransfer -> stringResource(R.string.txn_transfer_meta)
                    income -> stringResource(R.string.txn_meta_income)
                    else -> stringResource(R.string.txn_meta_expense, t.bucket.orEmpty())
                }
                BasicText(
                    meta,
                    style = PennyTheme.type.s105.copy(letterSpacing = META_TRACKING.em).colored(c.muted),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                )
            }
        }
        RowDivider(color = c.divider)
        val none = stringResource(R.string.txn_none)
        Field(R.string.txn_field_note, t.note ?: none)
        if (row.isTransfer) {
            Field(R.string.txn_field_from, t.accountName ?: none)
            Field(R.string.txn_field_to, t.peerAccountName ?: none)
        } else {
            Field(if (income) R.string.txn_field_received_into else R.string.txn_field_paid_from, t.accountName ?: none)
        }
        Field(R.string.txn_field_date, DateLabels.weekdayDayMonth(t.occurredOn))
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s16),
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
        ) {
            PennyButton(
                stringResource(R.string.txn_edit),
                actions.onEdit,
                Modifier.weight(1f),
                size = ButtonSize.Compact,
                radius = PennyTheme.radii.r11,
                glyph = "note",
            )
            OutlineIconButton("trash", stringResource(R.string.txn_delete), actions.onAskDelete)
        }
        BasicText(
            stringResource(R.string.txn_footnote),
            style = PennyTheme.type.s105.colored(c.mutedDim).leading(1.5f),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s10, bottom = PennyTheme.spacing.s24),
        )
    }
}

private const val META_TRACKING = 0.03f
private const val AMOUNT_LINE = 40f / 34f

/** P7 §0.1.4: "Delete this transaction?" over `Category · −₹amount · Tue 11 Aug`; No closes only the dialog, Yes soft-deletes. */
@Composable
private fun DeleteDialog(row: RecordRow, actions: RecordsActions) {
    val t = row.txn
    val sign = if (t.direction == "out") "−" else ""
    val summary = listOf(rowTitle(row), sign + MoneyFormatter.formatExact(t.amount), DateLabels.weekdayDayMonth(t.occurredOn)).joinToString(" · ")
    PennyConfirmDialog(
        glyph = "trash",
        title = stringResource(R.string.records_delete_title),
        summary = summary,
        no = stringResource(R.string.delete_no),
        yes = stringResource(R.string.delete_yes),
        onNo = actions.onKeep,
        onYes = actions.onDelete,
    )
}

@Composable
private fun Field(label: Int, value: String) {
    val c = PennyTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = PennyTheme.spacing.s12), horizontalArrangement = Arrangement.SpaceBetween) {
        BasicText(stringResource(label), style = PennyTheme.type.s125.colored(c.muted))
        BasicText(
            value,
            style = PennyTheme.type.s125.copy(textAlign = TextAlign.End),
            modifier = Modifier.padding(start = PennyTheme.spacing.s16),
            maxLines = 2,
        )
    }
    RowDivider(color = c.divider)
}

@Composable
private fun dayLabel(day: DayGroup): String =
    DateLabels.weekdayDayMonth(day.date).let { if (day.isToday) stringResource(R.string.records_today, it) else it }

@Composable
private fun rowTitle(row: RecordRow): String = when {
    row.isTransfer -> stringResource(R.string.records_transfer)
    row.missingCategory -> stringResource(R.string.records_deleted_category)
    else -> row.title
}

/** P7 §0.1.1: the note, else the account; a transfer reads "A → B · not spending". Nothing when there is neither. */
@Composable
private fun rowSub(row: RecordRow): String? {
    val t = row.txn
    if (row.isTransfer) return stringResource(R.string.records_transfer_sub, t.accountName ?: "?", t.peerAccountName ?: "?")
    return row.subLine
}
