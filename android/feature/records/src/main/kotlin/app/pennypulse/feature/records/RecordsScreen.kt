package app.pennypulse.feature.records

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.FieldLabel
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyChip
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennyTextField
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.CapFontScale
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.core.ui.theme.semibold
import app.pennypulse.domain.budget.DayGroup
import app.pennypulse.domain.budget.RecordRow
import app.pennypulse.domain.budget.RecordsSummary
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.MoneyFormatter
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class RecordsActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onOpen: (String) -> Unit = {},
    val onClose: () -> Unit = {},
    val onLogExpense: () -> Unit = {},
    val onStartEdit: () -> Unit = {},
    val onCancelEdit: () -> Unit = {},
    val onSaveEdit: () -> Unit = {},
    val onAmount: (String) -> Unit = {},
    val onCategory: (app.pennypulse.domain.model.Category) -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onMerchant: (String) -> Unit = {},
    val onBucket: (Bucket) -> Unit = {},
    val onWhy: (Why) -> Unit = {},
    val onAccount: (String?) -> Unit = {},
    val onDuplicate: () -> Unit = {},
    val onAskDelete: () -> Unit = {},
    val onKeep: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

@Composable
fun RecordsRoute(onLogExpense: () -> Unit, viewModel: RecordsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                RecordsEffect.Updated -> toast.show(res.getString(R.string.toast_updated_title), res.getString(R.string.toast_updated_sub))
                is RecordsEffect.Deleted -> if (e.transfer) {
                    toast.show(res.getString(R.string.toast_transfer_deleted_title), res.getString(R.string.toast_transfer_deleted_sub))
                } else {
                    toast.show(res.getString(R.string.toast_deleted_title), res.getString(R.string.toast_deleted_sub))
                }
                is RecordsEffect.Duplicated -> toast.show(
                    res.getString(R.string.toast_duplicated_title),
                    MoneyFormatter.format(e.summary.amount) + (e.summary.categoryName?.let { " · $it" } ?: ""),
                )
                is RecordsEffect.Failed -> toast.show(res.getString(R.string.toast_failed), e.message)
            }
        }
    }
    RecordsContent(
        state,
        RecordsActions(
            viewModel::previous, viewModel::next, viewModel::open, viewModel::close, onLogExpense, viewModel::startEdit, viewModel::cancelEdit,
            viewModel::saveEdit, viewModel::setAmount, viewModel::setCategory, viewModel::setDate, viewModel::setNote, viewModel::setMerchant,
            viewModel::setBucket, viewModel::setWhy, viewModel::setAccount, viewModel::duplicate, viewModel::askDelete, viewModel::keep, viewModel::delete,
        ),
    )
}

@Composable
fun RecordsContent(state: RecordsUiState, actions: RecordsActions) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            val data = state.data
            CapFontScale { Header(data, actions) }
            if (data != null) {
                CapFontScale { SummaryCard(data.model.summary) }
                SubLine(data.model.summary)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState())
                        .padding(
                            start = PennyTheme.spacing.screen,
                            end = PennyTheme.spacing.screen,
                            top = PennyTheme.spacing.s4,
                            bottom = PennyTheme.spacing.s20,
                        ),
                ) {
                    if (data.model.isEmpty) Empty(actions.onLogExpense)
                    data.model.days.forEach { DayBlock(it, actions.onOpen) }
                }
            } else {
                Box(Modifier.weight(1f))
            }
        }
        state.selected?.let { TxnSheet(it, state, actions) }
    }
}

@Composable
private fun Header(data: app.pennypulse.core.data.budget.RecordsData?, actions: RecordsActions) {
    val c = PennyTheme.colors
    // As tall as the comp's 32px bell row; the 48dp chevron targets overflow it.
    Box(
        Modifier.fillMaxWidth().padding(
            horizontal = PennyTheme.spacing.screen,
        ).padding(top = PennyTheme.spacing.s10, bottom = PennyTheme.spacing.s12).height(32.dp),
    ) {
        BasicText(stringResource(R.string.records_title), style = PennyTheme.type.s16.semibold(), modifier = Modifier.align(Alignment.CenterStart))
        Row(
            Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
        ) {
            Chevron("chevron-left", stringResource(R.string.records_prev_period), data?.hasPrevious == true, actions.onPrevious)
            BasicText(
                data?.let { DateLabels.range(it.span.startsOn, it.span.endsOn) } ?: "—",
                style = PennyTheme.type.s12.colored(c.mutedBright),
                modifier = Modifier.width(104.dp),
                softWrap = false,
                maxLines = 1,
            )
            Chevron("chevron-right", stringResource(R.string.records_next_period), data?.hasNext == true, actions.onNext)
        }
    }
}

@Composable
private fun Chevron(glyph: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.requiredSize(48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        TablerIcon(glyph, size = 17.dp, tint = if (enabled) PennyTheme.colors.mutedBright else PennyTheme.colors.dot, contentDescription = description)
    }
}

@Composable
private fun SummaryCard(s: RecordsSummary) {
    val c = PennyTheme.colors
    PennyCard(Modifier.padding(horizontal = PennyTheme.spacing.screen).fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Cell(stringResource(R.string.records_expense), MoneyFormatter.formatRounded(s.expense), Modifier.weight(1f))
            Box(Modifier.width(0.5.dp).fillMaxSize().background(c.hairline))
            Cell(stringResource(R.string.records_income), MoneyFormatter.formatRounded(s.income), Modifier.weight(1f))
            Box(Modifier.width(0.5.dp).fillMaxSize().background(c.hairline))
            Cell(stringResource(R.string.records_net), MoneyFormatter.formatRounded(s.net), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Cell(label: String, value: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11)) {
        BasicText(
            label.uppercase(Locale.ROOT),
            style = PennyTheme.type.s10.copy(letterSpacing = PennyTheme.type.label.letterSpacing).colored(PennyTheme.colors.mutedDim),
        )
        BasicText(value, style = PennyTheme.type.s15, modifier = Modifier.padding(top = PennyTheme.spacing.s3))
    }
}

@Composable
private fun SubLine(s: RecordsSummary) {
    val text = if (s.transactionCount == 1) {
        stringResource(R.string.records_count_one, s.loggedDays, s.elapsedDays)
    } else {
        stringResource(R.string.records_count, s.transactionCount, s.loggedDays, s.elapsedDays)
    }
    BasicText(
        text,
        style = PennyTheme.type.s11.colored(PennyTheme.colors.mutedDim),
        modifier = Modifier.padding(
            start = PennyTheme.spacing.screen,
            end = PennyTheme.spacing.screen,
            top = PennyTheme.spacing.s8,
            bottom = PennyTheme.spacing.s4,
        ),
    )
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
private fun DayBlock(day: DayGroup, onOpen: (String) -> Unit) {
    val c = PennyTheme.colors
    Column(Modifier.padding(bottom = PennyTheme.spacing.s6)) {
        Row(
            Modifier.fillMaxWidth().padding(
                start = PennyTheme.spacing.s2,
                end = PennyTheme.spacing.s2,
                top = PennyTheme.spacing.s12,
                bottom = PennyTheme.spacing.s7,
            ),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(dayLabel(day), style = PennyTheme.type.s115.colored(c.mutedBright))
            BasicText(dayTotals(day), style = PennyTheme.type.s115.colored(c.mutedDim))
        }
        PennyCard(Modifier.fillMaxWidth()) {
            Column {
                day.rows.forEachIndexed { i, row ->
                    if (i > 0) RowDivider()
                    TxnRow(row) { onOpen(row.txn.id) }
                }
            }
        }
    }
}

private fun dayTotals(day: DayGroup): String =
    listOfNotNull(
        day.expense.takeIf { it.minor > 0 }?.let { "−" + MoneyFormatter.format(it) },
        day.income.takeIf { it.minor > 0 }?.let { "+" + MoneyFormatter.format(it) },
    ).joinToString("   ")

@Composable
private fun TxnRow(row: RecordRow, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val t = row.txn
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11),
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
            BasicText(rowTitle(row), style = PennyTheme.type.s135.medium(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(
                rowSub(row),
                style = PennyTheme.type.s11.colored(c.mutedDim),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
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
            row.isTransfer -> MoneyFormatter.format(t.amount)
            t.direction == "in" -> "+" + MoneyFormatter.format(t.amount)
            else -> "−" + MoneyFormatter.format(t.amount)
        }
        BasicText(
            text,
            style = PennyTheme.type.s14.colored(if (row.isTransfer) c.muted else c.ink),
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** The when-line of the sheet: "Wed 29 Jul, 6:10 pm", or "today, 6:10 pm". */
@Composable
private fun whenLine(row: RecordRow, today: LocalDate): String {
    val time = row.txn.occurredAt.atZone(ZoneId.systemDefault()).toLocalTime().format(timeFormat).lowercase(Locale.ENGLISH)
    val day = if (row.txn.occurredOn == today) stringResource(R.string.txn_today) else DateLabels.weekdayDayMonth(row.txn.occurredOn)
    return stringResource(R.string.txn_when, day, time)
}

/** S-RE-7..S-RE-11: view mode and edit mode share one sheet and one header. */
@Composable
fun TxnSheet(row: RecordRow, state: RecordsUiState, actions: RecordsActions) {
    val c = PennyTheme.colors
    val t = row.txn
    PennySheet(onDismiss = actions.onClose) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s4, bottom = PennyTheme.spacing.s14),
            horizontalAlignment = Alignment.End,
        ) {
            val sign = if (t.direction == "in" && !row.isTransfer) "+" else ""
            BasicText(sign + MoneyFormatter.format(t.amount), style = PennyTheme.type.s36.medium())
            BasicText(whenLine(row, state.today), style = PennyTheme.type.s12.colored(c.mutedDim), modifier = Modifier.padding(top = PennyTheme.spacing.s4))
        }
        RowDivider(color = c.dividerSoft)
        val form = state.edit
        if (form != null) EditBlock(form, state, actions) else ViewBlock(row, state, actions)
    }
}

@Composable
private fun ViewBlock(row: RecordRow, state: RecordsUiState, actions: RecordsActions) {
    val c = PennyTheme.colors
    val t = row.txn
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
            content = if (row.isTransfer) null else ({ TokenIcon(t.categoryIcon ?: "tabler:dots", size = 17.dp) }),
        )
        Column(Modifier.weight(1f)) {
            val title = if (row.isTransfer) stringResource(R.string.txn_transfer_name, t.accountName ?: "?", t.peerAccountName ?: "?") else rowTitle(row)
            BasicText(title, style = PennyTheme.type.s14.medium())
            val meta = if (row.isTransfer) {
                stringResource(R.string.txn_transfer_meta)
            } else {
                listOfNotNull(
                    stringResource(if (t.direction == "in") R.string.txn_meta_income else R.string.txn_meta_expense),
                    t.bucket,
                    t.why?.let { whyText(it) },
                ).joinToString(" · ")
            }
            BasicText(meta, style = PennyTheme.type.s11.colored(c.mutedDim), modifier = Modifier.padding(top = PennyTheme.spacing.s2))
        }
    }
    val none = stringResource(R.string.txn_none)
    Field(R.string.txn_field_note, t.note ?: none)
    if (!row.isTransfer) {
        Field(R.string.txn_field_account, t.accountName ?: none)
        Field(R.string.txn_field_merchant, t.merchant ?: none)
    } else {
        Field(R.string.txn_field_linked, stringResource(R.string.txn_linked_value))
    }
    Field(R.string.txn_field_logged_on, DateLabels.weekdayDayMonth(t.createdOn))
    Field(R.string.txn_field_source, t.source)
    Field(R.string.txn_field_version, "v${t.version}")
    if (state.confirmDelete) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s16), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            BasicText(
                if (row.isTransfer) {
                    stringResource(R.string.txn_delete_confirm_transfer)
                } else {
                    stringResource(
                        R.string.txn_delete_confirm,
                        stringResource(
                            if (t.direction ==
                                "in"
                            ) {
                                R.string.txn_meta_income
                            } else {
                                R.string.txn_meta_expense
                            },
                        ).lowercase(),
                    )
                },
                style = PennyTheme.type.s13,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                PennyButton(stringResource(R.string.txn_keep), actions.onKeep, Modifier.weight(1f), style = ButtonStyle.Secondary)
                PennyButton(stringResource(R.string.txn_delete_yes), actions.onDelete, Modifier.weight(1f))
            }
        }
    } else {
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s16), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyButton(stringResource(R.string.txn_edit), actions.onStartEdit, Modifier.weight(1f))
            if (!row.isTransfer) IconAction("copy", stringResource(R.string.txn_duplicate), actions.onDuplicate)
            IconAction("trash", stringResource(R.string.txn_delete), actions.onAskDelete)
        }
    }
    BasicText(
        stringResource(if (row.isTransfer) R.string.txn_footnote_transfer else R.string.txn_footnote),
        style = PennyTheme.type.s11.colored(c.mutedDim).leading(1.5f),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s10, bottom = PennyTheme.spacing.s26),
    )
}

@Composable
private fun IconAction(glyph: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).pennyBorder(PennyTheme.colors.hairlineStrong, RoundedCornerShape(PennyTheme.radii.r10))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { TablerIcon(glyph, size = 16.dp, contentDescription = description) }
}

@Composable
private fun Field(label: Int, value: String) {
    val c = PennyTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = PennyTheme.spacing.s11), horizontalArrangement = Arrangement.SpaceBetween) {
        BasicText(stringResource(label), style = PennyTheme.type.s125.colored(c.mutedDim))
        BasicText(value, style = PennyTheme.type.s125, modifier = Modifier.padding(start = PennyTheme.spacing.s16), maxLines = 2)
    }
    RowDivider(color = c.divider)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditBlock(form: EditForm, state: RecordsUiState, actions: RecordsActions) {
    val c = PennyTheme.colors
    val context = LocalContext.current
    Column(
        Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s26),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s13),
    ) {
        Column {
            FieldLabel(stringResource(R.string.edit_amount))
            PennyTextField(
                form.amount,
                actions.onAmount,
                keyboardType = KeyboardType.Decimal,
                contentDescription = stringResource(R.string.edit_amount),
                horizontalPadding = PennyTheme.spacing.s12,
                verticalPadding = PennyTheme.spacing.s11,
                textStyle = PennyTheme.type.s15,
            )
            if (form.amountError) {
                BasicText(
                    stringResource(R.string.edit_amount_invalid),
                    style = PennyTheme.type.s115,
                    modifier = Modifier.padding(top = PennyTheme.spacing.s6),
                )
            }
        }
        if (!form.isTransfer) {
            Column {
                FieldLabel(stringResource(R.string.edit_category))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                    verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                ) {
                    (if (form.isIncome) state.incomeCategories else state.expenseCategories).forEach { cat ->
                        CategoryChip(cat.shortLabel ?: cat.name, cat.icon, cat.id == form.categoryId) { actions.onCategory(cat) }
                    }
                }
            }
        }
        Column {
            FieldLabel(stringResource(R.string.edit_date))
            val d = form.date
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.surface, RoundedCornerShape(PennyTheme.radii.r10))
                    .pennyBorder(c.hairlineMedium, RoundedCornerShape(PennyTheme.radii.r10)).clickable(role = Role.Button) {
                        DatePickerDialog(context, { _, y, m, day -> actions.onDate(LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth)
                            .apply { datePicker.maxDate = state.today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.show()
                    }.padding(horizontal = PennyTheme.spacing.s12),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
            ) {
                TablerIcon("calendar", size = 15.dp, tint = c.mutedDim)
                BasicText(DateLabels.weekdayDayMonth(d) + " " + d.year, style = PennyTheme.type.s14)
            }
        }
        if (!form.isTransfer) {
            Column {
                FieldLabel(stringResource(R.string.edit_merchant))
                PennyTextField(
                    form.merchant,
                    actions.onMerchant,
                    contentDescription = stringResource(R.string.edit_merchant),
                    horizontalPadding = PennyTheme.spacing.s12,
                    verticalPadding = PennyTheme.spacing.s11,
                )
            }
        }
        Column {
            FieldLabel(stringResource(R.string.edit_note))
            PennyTextField(
                form.note,
                actions.onNote,
                placeholder = stringResource(R.string.edit_note_hint),
                contentDescription = stringResource(R.string.edit_note),
                horizontalPadding = PennyTheme.spacing.s12,
                verticalPadding = PennyTheme.spacing.s11,
            )
        }
        if (!form.isTransfer && !form.isIncome) {
            Column {
                FieldLabel(stringResource(R.string.edit_bucket))
                Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                    Bucket.userSelectable.forEach { b -> PennyChip(b.name, form.bucket == b, { actions.onBucket(b) }) }
                }
            }
            if (form.bucket == Bucket.WANTS) {
                Column {
                    FieldLabel(stringResource(R.string.edit_why))
                    Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                        Why.entries.forEach { w ->
                            PennyChip(
                                whyText(w.stored),
                                form.why == w,
                                { actions.onWhy(w) },
                            )
                        }
                    }
                }
            }
        }
        if (!form.isTransfer) {
            Column {
                FieldLabel(stringResource(R.string.edit_account))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                    verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                ) {
                    PennyChip(stringResource(R.string.edit_no_account), form.accountId == null, { actions.onAccount(null) })
                    state.accounts.forEach { a -> PennyChip(a.account.name, form.accountId == a.account.id, { actions.onAccount(a.account.id) }) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyButton(stringResource(R.string.edit_cancel), actions.onCancelEdit, Modifier.weight(1f), style = ButtonStyle.Secondary)
            PennyButton(stringResource(R.string.edit_save), actions.onSaveEdit, Modifier.weight(1f), enabled = !state.busy)
        }
        BasicText(stringResource(R.string.edit_footnote), style = PennyTheme.type.s11.colored(c.mutedDim).leading(1.5f))
    }
}

@Composable
private fun CategoryChip(label: String, icon: String, selected: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r9)
    Row(
        Modifier.heightIn(min = 40.dp).background(if (selected) c.ink else c.surface, shape).pennyBorder(if (selected) c.ink else c.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }
            .padding(horizontal = PennyTheme.spacing.s10, vertical = PennyTheme.spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
    ) {
        TokenIcon(icon, size = 14.dp, tint = if (selected) c.inkOnFill else c.muted)
        BasicText(label, style = PennyTheme.type.s115.medium().colored(if (selected) c.inkOnFill else c.muted))
    }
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

/** `merchant · why · note` (the why text localised), the transfer's "A → B · not spending", or "No details". */
@Composable
private fun rowSub(row: RecordRow): String {
    val t = row.txn
    if (row.isTransfer) return stringResource(R.string.records_transfer_sub, t.accountName ?: "?", t.peerAccountName ?: "?")
    return listOfNotNull(
        t.merchant,
        t.why?.let {
            whyText(it)
        },
        t.note,
    ).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { stringResource(R.string.records_no_details) }
}

@Composable
private fun whyText(stored: String): String = when (stored) {
    "planned" -> stringResource(R.string.why_planned)
    "impulse" -> stringResource(R.string.why_impulse)
    "social" -> stringResource(R.string.why_social)
    "emergency" -> stringResource(R.string.why_emergency)
    else -> stored
}
