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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.data.records.EditChoice
import app.pennypulse.core.data.records.RecordsData
import app.pennypulse.core.data.records.TxnDetail
import app.pennypulse.core.ui.components.FieldLabel
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyChip
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennyTextField
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.SquareIconButton
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.core.ui.theme.semibold
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.records.RecordDay
import app.pennypulse.domain.records.RecordRow
import app.pennypulse.domain.records.RecordsBuilder
import app.pennypulse.domain.records.TxnDirection
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

data class RecordsActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onNotifications: () -> Unit = {},
    val onLogExpense: () -> Unit = {},
    val onOpen: (String) -> Unit = {},
    val onClose: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onDuplicate: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onCancelEdit: () -> Unit = {},
    val onAmount: (String) -> Unit = {},
    val onCategory: (String) -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onMerchant: (String) -> Unit = {},
    val onAccount: (String?) -> Unit = {},
    val onBucket: (Bucket) -> Unit = {},
    val onSave: () -> Unit = {},
)

@Composable
fun RecordsRoute(onLogExpense: () -> Unit, onNotifications: () -> Unit, notificationDot: Boolean, viewModel: RecordsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                RecordsEffect.Updated -> toast.show(res.getString(R.string.txn_updated_title), res.getString(R.string.txn_updated_sub))
                is RecordsEffect.Deleted ->
                    if (e.transfer) {
                        toast.show(res.getString(R.string.txn_transfer_deleted_title), res.getString(R.string.txn_transfer_deleted_sub))
                    } else {
                        toast.show(res.getString(R.string.txn_deleted_title), res.getString(R.string.txn_deleted_sub))
                    }
                is RecordsEffect.Duplicated -> toast.show(
                    res.getString(R.string.txn_duplicated_title),
                    MoneyFormatter.format(e.amount) + (e.categoryName?.let { " · $it" } ?: ""),
                )
                is RecordsEffect.Failed -> toast.show(res.getString(R.string.txn_failed), e.message)
            }
        }
    }
    RecordsContent(
        state,
        RecordsActions(
            onPrevious = viewModel::previous, onNext = viewModel::next, onNotifications = onNotifications, onLogExpense = onLogExpense,
            onOpen = viewModel::open, onClose = viewModel::close, onEdit = viewModel::startEdit, onDuplicate = viewModel::duplicate,
            onDelete = viewModel::delete, onCancelEdit = viewModel::cancelEdit, onAmount = viewModel::setAmount, onCategory = viewModel::setCategory,
            onDate = viewModel::setDate, onNote = viewModel::setNote, onMerchant = viewModel::setMerchant, onAccount = viewModel::setAccount,
            onBucket = viewModel::setBucket, onSave = viewModel::saveEdit,
        ),
        zone = viewModel.zone,
        notificationDot = notificationDot,
    )
}

@Composable
fun RecordsContent(state: RecordsUiState, actions: RecordsActions, zone: ZoneId, notificationDot: Boolean = false) {
    Box(Modifier.fillMaxSize().background(PennyTheme.colors.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            val data = state.data
            Header(data, actions, notificationDot)
            if (data != null) {
                Summary(data)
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
                    data.model.days.forEach { DayGroup(it, actions.onOpen) }
                }
            } else {
                Box(Modifier.weight(1f))
            }
        }
        state.detail?.let { TxnSheet(it, state, actions, zone) }
    }
}

@Composable
private fun Header(data: RecordsData?, actions: RecordsActions, dot: Boolean) {
    val c = PennyTheme.colors
    Box(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.screen).padding(top = PennyTheme.spacing.s10, bottom = PennyTheme.spacing.s12)
            .height(32.dp),
    ) {
        BasicText(
            stringResource(R.string.records_title),
            style = PennyTheme.type.s16.semibold(),
            modifier = Modifier.align(Alignment.CenterStart).semantics { heading() },
        )
        Row(
            Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
        ) {
            Chevron("chevron-left", stringResource(R.string.records_prev_period), data?.hasPrevious == true, actions.onPrevious)
            BasicText(
                data?.let { DateLabels.range(it.span.startsOn, it.span.endsOn) } ?: "—",
                style = PennyTheme.type.s12.colored(c.mutedBright).copy(textAlign = TextAlign.Center),
                modifier = Modifier.widthIn(min = 104.dp),
                softWrap = false,
                maxLines = 1,
            )
            Chevron("chevron-right", stringResource(R.string.records_next_period), data?.hasNext == true, actions.onNext)
        }
        SquareIconButton(
            "bell",
            stringResource(R.string.records_notifications),
            actions.onNotifications,
            Modifier.align(Alignment.CenterEnd).requiredSize(48.dp),
            dot = dot,
        )
    }
}

@Composable
private fun Chevron(glyph: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.requiredSize(48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        TablerIcon(glyph, size = 17.dp, tint = if (enabled) PennyTheme.colors.mutedBright else PennyTheme.colors.dot, contentDescription = description)
    }
}

@Composable
private fun Summary(data: RecordsData) {
    val c = PennyTheme.colors
    val s = data.model.summary
    PennyCard(Modifier.padding(horizontal = PennyTheme.spacing.screen).fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Cell(stringResource(R.string.records_expense), MoneyFormatter.formatRounded(s.expense), Modifier.weight(1f))
            Box(Modifier.width(0.5.dp).fillMaxSize().background(c.hairline))
            Cell(stringResource(R.string.records_income), MoneyFormatter.formatRounded(s.income), Modifier.weight(1f))
            Box(Modifier.width(0.5.dp).fillMaxSize().background(c.hairline))
            Cell(stringResource(R.string.records_net), RecordsBuilder.net(s.net), Modifier.weight(1f))
        }
    }
    BasicText(
        pluralStringResource(R.plurals.records_logged, s.count, s.count, s.loggedDays, s.daysSoFar),
        style = PennyTheme.type.s11.colored(c.mutedDim),
        modifier = Modifier.padding(
            start = PennyTheme.spacing.screen,
            end = PennyTheme.spacing.screen,
            top = PennyTheme.spacing.s8,
            bottom = PennyTheme.spacing.s4,
        ),
    )
}

@Composable
private fun Cell(label: String, value: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11)) {
        BasicText(
            label.uppercase(Locale.ROOT),
            style = PennyTheme.type.s10.copy(letterSpacing = PennyTheme.type.tag.letterSpacing).colored(PennyTheme.colors.mutedDim),
        )
        BasicText(value, style = PennyTheme.type.s15, modifier = Modifier.padding(top = PennyTheme.spacing.s3), maxLines = 1)
    }
}

@Composable
private fun Empty(onLog: () -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 70.dp, start = PennyTheme.spacing.s26, end = PennyTheme.spacing.s26),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s13),
    ) {
        val shape = RoundedCornerShape(PennyTheme.radii.r16)
        Box(Modifier.size(52.dp).background(c.surface, shape).pennyBorder(c.hairline, shape), contentAlignment = Alignment.Center) {
            TablerIcon("receipt-off", size = 22.dp)
        }
        BasicText(stringResource(R.string.records_empty_title), style = PennyTheme.type.s16.medium())
        BasicText(
            stringResource(R.string.records_empty_body),
            style = PennyTheme.type.s125.colored(c.mutedDim).leading(1.5f).copy(textAlign = TextAlign.Center),
        )
        InkButton(stringResource(R.string.records_empty_action), onLog, Modifier.padding(top = PennyTheme.spacing.s2))
    }
}

@Composable
private fun InkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Box(
        modifier.heightIn(min = 48.dp).background(c.ink, shape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s20, vertical = PennyTheme.spacing.s12),
        contentAlignment = Alignment.Center,
    ) { BasicText(text, style = PennyTheme.type.s135.medium().colored(c.inkOnFill)) }
}

@Composable
private fun DayGroup(day: RecordDay, onOpen: (String) -> Unit) {
    val c = PennyTheme.colors
    Column(Modifier.padding(bottom = PennyTheme.spacing.s6)) {
        Row(
            Modifier.fillMaxWidth().padding(
                start = PennyTheme.spacing.s2,
                end = PennyTheme.spacing.s2,
                top = PennyTheme.spacing.s12,
                bottom = PennyTheme.spacing.s7,
            )
                .semantics(mergeDescendants = true) { heading() },
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                if (day.isToday) stringResource(R.string.records_today_prefix, day.label) else day.label,
                style = PennyTheme.type.s115.colored(c.mutedBright),
                softWrap = false,
            )
            BasicText(day.totals, style = PennyTheme.type.s115.colored(c.mutedDim), softWrap = false)
        }
        PennyCard(Modifier.fillMaxWidth()) {
            Column {
                day.rows.forEachIndexed { i, row ->
                    if (i > 0) RowDivider()
                    RecordRowView(row) { onOpen(row.id) }
                }
            }
        }
    }
}

@Composable
private fun RecordRowView(row: RecordRow, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val name: String
    val sub: String
    val amount: String
    val icon: @Composable () -> Unit
    val amountColor: Color
    when (row) {
        is RecordRow.Transfer -> {
            val unknown = stringResource(R.string.records_unknown_account)
            name = stringResource(R.string.records_transfer)
            sub = stringResource(R.string.records_transfer_sub, row.from ?: unknown, row.to ?: unknown)
            amount = MoneyFormatter.format(row.amount)
            icon = { TablerIcon("arrows-down-up", size = 17.dp) }
            amountColor = c.muted
        }
        is RecordRow.Entry -> {
            name = row.categoryName ?: stringResource(R.string.records_deleted_category)
            sub = row.subLine ?: stringResource(R.string.records_no_details)
            amount = RecordsBuilder.signed(row.amount, row.income)
            val token = row.icon
            icon = { if (token != null) TokenIcon(token, size = 17.dp) else TablerIcon("dots", size = 17.dp) }
            amountColor = if (row.income) c.ink else c.ink.copy(alpha = 0.92f)
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        IconTile("", size = 34.dp, radius = PennyTheme.radii.r10, content = icon)
        Column(Modifier.weight(1f)) {
            BasicText(name, style = PennyTheme.type.s135.medium(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(
                sub,
                style = PennyTheme.type.s11.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicText(amount, style = PennyTheme.type.s14.colored(amountColor), softWrap = false)
    }
}

/** "6:10 pm" in the injected zone, with no locale involved. */
internal fun timeLabel(detail: TxnDetail, zone: ZoneId): String {
    val t = detail.occurredAt.atZone(zone).toLocalTime()
    val h = if (t.hour % 12 == 0) 12 else t.hour % 12
    return "$h:${t.minute.toString().padStart(2, '0')} ${if (t.hour < 12) "am" else "pm"}"
}

@Composable
private fun TxnSheet(d: TxnDetail, state: RecordsUiState, actions: RecordsActions, zone: ZoneId) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onClose) {
        Column(Modifier.padding(bottom = PennyTheme.spacing.s26)) {
            Column(
                Modifier.fillMaxWidth().padding(
                    start = PennyTheme.spacing.s20,
                    end = PennyTheme.spacing.s20,
                    top = PennyTheme.spacing.s2,
                    bottom = PennyTheme.spacing.s16,
                ),
            ) {
                BasicText(
                    (if (d.direction == TxnDirection.IN) "+" else "") + MoneyFormatter.format(d.amount),
                    style = PennyTheme.type.s36.medium().copy(textAlign = TextAlign.End),
                    modifier = Modifier.fillMaxWidth(),
                )
                val day = if (d.occurredOn == state.today) stringResource(R.string.txn_today) else DateLabels.weekdayDayMonth(d.occurredOn)
                BasicText(
                    stringResource(R.string.txn_when, day, timeLabel(d, zone)),
                    style = PennyTheme.type.s12.colored(c.mutedDim).copy(textAlign = TextAlign.End),
                    modifier = Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s4),
                )
            }
            RowDivider(color = c.dividerSoft)
            val edit = state.edit
            if (edit == null) TxnView(d, state.busy, actions) else TxnEditForm(d, edit, state.today, zone, actions)
        }
    }
}

@Composable
private fun TxnView(d: TxnDetail, busy: Boolean, actions: RecordsActions) {
    val c = PennyTheme.colors
    val transfer = d.direction == TxnDirection.TRANSFER
    val none = stringResource(R.string.txn_none)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s20, vertical = PennyTheme.spacing.s13),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        IconTile("", size = 34.dp, radius = PennyTheme.radii.r10) {
            val token = d.categoryIcon
            when {
                transfer -> TablerIcon("arrows-down-up", size = 17.dp)
                token != null -> TokenIcon(token, size = 17.dp)
                else -> TablerIcon("dots", size = 17.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                if (transfer) {
                    "${d.accountName ?: none} → ${d.peerAccountName ?: none}"
                } else {
                    d.categoryName ?: stringResource(
                        R.string.records_deleted_category,
                    )
                },
                style = PennyTheme.type.s14.medium(),
            )
            BasicText(
                if (transfer) {
                    stringResource(R.string.txn_meta_transfer)
                } else {
                    listOfNotNull(
                        stringResource(if (d.direction == TxnDirection.IN) R.string.txn_meta_income else R.string.txn_meta_expense),
                        d.bucket?.name,
                        d.why,
                    ).joinToString(" · ")
                },
                style = PennyTheme.type.s11.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
        }
    }
    RowDivider(color = c.dividerSoft)
    val fields = buildList {
        if (!transfer) {
            add(stringResource(R.string.txn_account) to (d.accountName ?: none))
            add(stringResource(R.string.txn_merchant) to (d.merchant ?: none))
        }
        add(stringResource(R.string.txn_note) to (d.note ?: none))
        add(stringResource(R.string.txn_logged_on) to DateLabels.weekdayDayMonth(d.createdOn))
        if (transfer) add(stringResource(R.string.txn_linked_pair) to stringResource(R.string.txn_linked_pair_value))
        add(stringResource(R.string.txn_source) to d.source)
        add(stringResource(R.string.txn_version) to stringResource(R.string.txn_version_value, d.version))
    }
    fields.forEach { (k, v) ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s20, vertical = PennyTheme.spacing.s11).semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(k, style = PennyTheme.type.s125.colored(c.mutedDim))
            BasicText(
                v,
                style = PennyTheme.type.s125,
                modifier = Modifier.padding(start = PennyTheme.spacing.s12),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        RowDivider(color = c.fillSubtle)
    }
    Row(
        Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s20, end = PennyTheme.spacing.s20, top = PennyTheme.spacing.s16),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
    ) {
        val shape = RoundedCornerShape(PennyTheme.radii.r10)
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).background(c.ink, shape).clickable(enabled = !busy, role = Role.Button, onClick = actions.onEdit)
                .padding(PennyTheme.spacing.s12),
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TablerIcon("pencil", size = 15.dp, tint = c.inkOnFill)
            BasicText(stringResource(R.string.txn_edit), style = PennyTheme.type.s135.medium().colored(c.inkOnFill))
        }
        // S-RE-9 / C-24: a transfer is never duplicated, so the control is not offered.
        if (d.canDuplicate) OutlinedIcon("copy", stringResource(R.string.txn_duplicate), !busy, actions.onDuplicate)
        OutlinedIcon("trash", stringResource(R.string.txn_delete), !busy, actions.onDelete)
    }
    BasicText(
        stringResource(if (transfer) R.string.txn_footnote_transfer else R.string.txn_footnote),
        style = PennyTheme.type.s11.colored(c.mutedDim).leading(1.5f),
        modifier = Modifier.padding(start = PennyTheme.spacing.s20, end = PennyTheme.spacing.s20, top = PennyTheme.spacing.s10),
    )
}

@Composable
private fun OutlinedIcon(glyph: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Box(
        Modifier.width(48.dp).heightIn(min = 48.dp).pennyBorder(PennyTheme.colors.hairlineStrong, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { TablerIcon(glyph, size = 16.dp, contentDescription = description) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TxnEditForm(d: TxnDetail, f: EditForm, today: LocalDate, zone: ZoneId, actions: RecordsActions) {
    val c = PennyTheme.colors
    val context = LocalContext.current
    val transfer = d.direction == TxnDirection.TRANSFER
    Column(
        Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s20, end = PennyTheme.spacing.s20, top = PennyTheme.spacing.s14),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s13),
    ) {
        Column {
            FieldLabel(stringResource(R.string.txn_amount))
            PennyTextField(
                f.amount,
                actions.onAmount,
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                contentDescription = stringResource(R.string.txn_amount),
                horizontalPadding = PennyTheme.spacing.s12,
                verticalPadding = PennyTheme.spacing.s11,
                textStyle = PennyTheme.type.s15,
            )
            if (f.amountError) {
                BasicText(
                    stringResource(R.string.txn_amount_error),
                    style = PennyTheme.type.s11.colored(c.ink),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s5),
                )
            }
        }
        if (!transfer) {
            Column {
                FieldLabel(stringResource(R.string.txn_category))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                    verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                ) {
                    f.choices.categories.forEach { ChoiceChip(it, it.id == f.categoryId) { actions.onCategory(it.id) } }
                }
            }
        }
        Column {
            FieldLabel(stringResource(R.string.txn_date))
            val shape = RoundedCornerShape(PennyTheme.radii.r10)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.surface, shape).pennyBorder(c.hairlineMedium, shape)
                    .clickable(role = Role.Button) {
                        DatePickerDialog(context, { _, y, m, day ->
                            actions.onDate(LocalDate.of(y, m + 1, day))
                        }, f.date.year, f.date.monthValue - 1, f.date.dayOfMonth)
                            .apply { datePicker.maxDate = today.atTime(23, 59).atZone(zone).toInstant().toEpochMilli() }
                            .show()
                    }
                    .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
            ) {
                TablerIcon("calendar", size = 15.dp, tint = c.mutedDim)
                BasicText(DateLabels.weekdayDayMonth(f.date) + " " + f.date.year, style = PennyTheme.type.s14)
            }
        }
        if (!transfer) {
            Column {
                FieldLabel(stringResource(R.string.txn_merchant))
                PennyTextField(
                    f.merchant,
                    actions.onMerchant,
                    placeholder = stringResource(R.string.txn_optional),
                    contentDescription = stringResource(R.string.txn_merchant),
                    horizontalPadding = PennyTheme.spacing.s12,
                    verticalPadding = PennyTheme.spacing.s11,
                )
            }
        }
        Column {
            FieldLabel(stringResource(R.string.txn_note))
            PennyTextField(
                f.note,
                actions.onNote,
                placeholder = stringResource(R.string.txn_optional),
                contentDescription = stringResource(R.string.txn_note),
                horizontalPadding = PennyTheme.spacing.s12,
                verticalPadding = PennyTheme.spacing.s11,
            )
        }
        if (!transfer) {
            Column {
                FieldLabel(stringResource(R.string.txn_account))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                    verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                ) {
                    ChoiceChip(EditChoice("", stringResource(R.string.txn_no_account), ""), f.accountId == null) { actions.onAccount(null) }
                    f.choices.accounts.forEach { ChoiceChip(it, it.id == f.accountId) { actions.onAccount(it.id) } }
                }
            }
        }
        if (d.direction == TxnDirection.OUT) {
            Column {
                FieldLabel(stringResource(R.string.txn_bucket))
                Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                    Bucket.userSelectable.forEach { b -> PennyChip(b.name, f.bucket == b, { actions.onBucket(b) }) }
                }
            }
        }
        Row(Modifier.padding(top = PennyTheme.spacing.s2), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            val shape = RoundedCornerShape(PennyTheme.radii.r10)
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).pennyBorder(c.hairlineStrong, shape).clickable(role = Role.Button, onClick = actions.onCancelEdit),
                contentAlignment = Alignment.Center,
            ) { BasicText(stringResource(R.string.txn_cancel), style = PennyTheme.type.s135.colored(c.mutedBright)) }
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).background(c.ink, shape).clickable(role = Role.Button, onClick = actions.onSave),
                contentAlignment = Alignment.Center,
            ) { BasicText(stringResource(R.string.txn_save), style = PennyTheme.type.s135.medium().colored(c.inkOnFill)) }
        }
        BasicText(stringResource(R.string.txn_edit_footnote), style = PennyTheme.type.s11.colored(c.mutedDim).leading(1.5f))
    }
}

@Composable
private fun ChoiceChip(choice: EditChoice, selected: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r9)
    Row(
        Modifier.heightIn(min = 36.dp).background(if (selected) c.ink else c.surface, shape).pennyBorder(c.hairline, shape)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { this.selected = selected }
            .padding(horizontal = PennyTheme.spacing.s10, vertical = PennyTheme.spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
    ) {
        val tint = if (selected) c.inkOnFill else c.muted
        if (choice.icon.isNotEmpty()) TokenIcon(choice.icon, size = 14.dp, tint = tint)
        BasicText(choice.name, style = PennyTheme.type.s115.medium().colored(tint), softWrap = false)
    }
}
