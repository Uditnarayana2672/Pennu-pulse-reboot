package app.pennypulse.feature.budget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.data.budget.BoardData
import app.pennypulse.core.ui.components.AddRow
import app.pennypulse.core.ui.components.BarFill
import app.pennypulse.core.ui.components.FieldLabel
import app.pennypulse.core.ui.components.FlexibilityRow
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PaceProgressBar
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyChip
import app.pennypulse.core.ui.components.PennyHeaderBar
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennyTag
import app.pennypulse.core.ui.components.PennyTextField
import app.pennypulse.core.ui.components.PeriodNavigator
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.SectionTitle
import app.pennypulse.core.ui.components.StatCell
import app.pennypulse.core.ui.components.StatDivider
import app.pennypulse.core.ui.components.StatusPill
import app.pennypulse.core.ui.components.StatusTone
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.components.TourStep
import app.pennypulse.core.ui.components.tourTarget
import app.pennypulse.core.ui.theme.CapFontScale
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.budget.BoardUnbudgeted
import app.pennypulse.domain.budget.BucketRow
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.BudgetedRow
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.MoneyFormatter

data class BudgetActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onOpenLimit: (String) -> Unit = {},
    val onNewCategory: () -> Unit = {},
    val onOpenIncome: () -> Unit = {},
    val onCloseLimit: () -> Unit = {},
    val onLimitAmount: (String) -> Unit = {},
    val onRollover: (RolloverMode) -> Unit = {},
    val onFlexibility: (Int) -> Unit = {},
    val onSaveLimit: () -> Unit = {},
    val onRemoveLimit: () -> Unit = {},
    val onCloseIncome: () -> Unit = {},
    val onIncomeAmount: (String) -> Unit = {},
    val onBump: (Bucket, Int) -> Unit = { _, _ -> },
    val onSaveIncome: () -> Unit = {},
)

/**
 * Stateful entry. [newCategoryId] is the category the Categories page just created for the "New category" entry (S-BU-14):
 * the limit sheet for it opens straight away, then [onNewCategoryHandled] clears the hand-over.
 */
@Composable
fun BudgetRoute(
    newCategoryId: String?,
    onNewCategory: () -> Unit,
    onNewCategoryHandled: () -> Unit,
    viewModel: BudgetViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(newCategoryId) {
        if (newCategoryId != null) {
            viewModel.openLimit(newCategoryId)
            onNewCategoryHandled()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is BudgetEffect.LimitSaved ->
                    toast.show(
                        res.getString(R.string.limit_saved_title, e.name),
                        res.getString(R.string.limit_saved_sub, MoneyFormatter.formatRounded(e.amount)),
                    )
                is BudgetEffect.LimitRemoved -> toast.show(res.getString(R.string.limit_removed_title), res.getString(R.string.limit_removed_sub, e.name))
                BudgetEffect.IncomeSaved -> toast.show(res.getString(R.string.income_saved_title), res.getString(R.string.income_saved_sub))
                is BudgetEffect.Failed -> toast.show(res.getString(R.string.action_failed), e.message)
            }
        }
    }
    BudgetContent(
        state,
        BudgetActions(
            viewModel::previous, viewModel::next, viewModel::openLimit, onNewCategory, viewModel::openIncome, viewModel::closeLimit,
            viewModel::setLimitAmount, viewModel::setRollover, viewModel::setFlexibility, viewModel::saveLimit, viewModel::removeLimit,
            viewModel::closeIncome, viewModel::setIncomeAmount, viewModel::bump, viewModel::saveIncome,
        ),
    )
}

@Composable
fun BudgetContent(state: BudgetUiState, actions: BudgetActions) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            val board = state.board
            CapFontScale { Header(board, actions) }
            if (board != null) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState())
                        .padding(PennyTheme.spacing.s14),
                ) {
                    if (board.closed) Banner(stringResource(R.string.budget_closed_banner))
                    if (!board.closed && !board.isCurrent) Banner(stringResource(R.string.budget_future_banner))
                    CapFontScale { SummaryCard(board, onClick = if (board.closed) null else actions.onOpenIncome) }
                    BucketCard(board.model.buckets)
                    SectionHeader(board.model.header.carriedFromPrevious)
                    if (board.model.rows.isEmpty()) EmptyRows()
                    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s21)) {
                        board.model.rows.forEachIndexed { i, row ->
                            Box(if (i == 0) Modifier.tourTarget(TourStep.BUDGET, priority = 2) else Modifier) {
                                BudgetRowCard(row, board.model.header.pace.tenths, enabled = !board.closed) { actions.onOpenLimit(row.limit.categoryId) }
                            }
                        }
                    }
                    if (board.model.unbudgeted.isNotEmpty() || !board.closed) {
                        Unbudgeted(board.model.unbudgeted, board.closed, actions)
                    }
                }
            } else {
                Box(Modifier.weight(1f))
            }
        }
        state.limit?.let { LimitSheet(it, actions) }
        state.income?.let { IncomeSheet(it, actions) }
    }
}

@Composable
private fun Header(board: BoardData?, actions: BudgetActions) {
    PennyHeaderBar {
        BasicText(
            stringResource(R.string.budget_title),
            style = PennyTheme.type.s17.medium().heading(PennyTheme.type.headingFamily).copy(letterSpacing = (-0.01).em),
        )
        PeriodNavigator(
            label = board?.let { DateLabels.range(it.span.startsOn, it.span.endsOn) } ?: "—",
            hasPrevious = board?.hasPrevious == true,
            hasNext = board?.hasNext == true,
            onPrevious = actions.onPrevious,
            onNext = actions.onNext,
            previousDescription = stringResource(R.string.budget_prev_period),
            nextDescription = stringResource(R.string.budget_next_period),
        )
    }
}

@Composable
private fun Banner(text: String) {
    BasicText(
        text,
        style = PennyTheme.type.s115.colored(PennyTheme.colors.muted).leading(1.4f),
        modifier = Modifier.padding(bottom = PennyTheme.spacing.s10),
    )
}

@Composable
private fun SummaryCard(board: BoardData, onClick: (() -> Unit)?) {
    val c = PennyTheme.colors
    val h = board.model.header
    val over = h.unallocated.isNegative
    PennyCard(Modifier.fillMaxWidth()) {
        Column(
            (if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(PennyTheme.spacing.s14),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
                StatCell(stringResource(R.string.budget_expected_income), MoneyFormatter.formatRounded(h.expectedIncome), Modifier.weight(1f))
                StatDivider()
                StatCell(stringResource(R.string.budget_allocated), MoneyFormatter.formatRounded(h.allocated), Modifier.weight(1f))
                StatDivider()
                StatCell(
                    stringResource(if (over) R.string.budget_over_allocated else R.string.budget_unallocated),
                    MoneyFormatter.formatRounded(h.unallocated.abs()),
                    Modifier.weight(1f),
                    valueColor = if (over) c.bad else c.ink,
                )
            }
            RowDivider(Modifier.padding(top = PennyTheme.spacing.s12))
            Row(
                Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s11),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    stringResource(R.string.budget_totals, MoneyFormatter.formatRounded(h.spent), MoneyFormatter.formatRounded(h.effective), h.pace.label),
                    style = PennyTheme.type.s105.colored(c.muted),
                )
                if (onClick != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
                        TablerIcon("pencil", size = 13.dp, tint = c.accent)
                        BasicText(stringResource(R.string.budget_edit), style = PennyTheme.type.s11.colored(c.accent))
                    }
                }
            }
        }
    }
}

/**
 * S-BU-4. The comp computes bucket rows but never draws them, so this card is designed from its tokens. It starts collapsed to one
 * line so the comp's first screen (summary, then the budgeted rows) stays where the reference puts it.
 */
@Composable
private fun BucketCard(rows: List<BucketRow>) {
    val c = PennyTheme.colors
    var open by rememberSaveable { mutableStateOf(false) }
    PennyCard(Modifier.padding(top = PennyTheme.spacing.s12).fillMaxWidth()) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { open = !open }
                    .padding(horizontal = PennyTheme.spacing.s13),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
            ) {
                BasicText(stringResource(R.string.budget_buckets), style = PennyTheme.type.s13, modifier = Modifier.weight(1f))
                BasicText(rows.joinToString(" · ") { it.pct.toString() }, style = PennyTheme.type.s115.colored(c.mutedDim))
                TablerIcon(if (open) "chevron-up" else "chevron-down", size = 14.dp, tint = c.mutedDim)
            }
            if (open) {
                rows.forEach { row ->
                    RowDivider()
                    BucketLine(row)
                }
            }
        }
    }
}

@Composable
private fun BucketLine(row: BucketRow) {
    val c = PennyTheme.colors
    Column(Modifier.padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(row.bucket.name, style = PennyTheme.type.s125.copy(letterSpacing = PennyTheme.type.chip.letterSpacing), modifier = Modifier.weight(1f))
            BasicText("${row.pct}%", style = PennyTheme.type.s11.colored(c.mutedDim), modifier = Modifier.padding(end = PennyTheme.spacing.s10))
            BasicText(
                MoneyFormatter.formatRounded(row.allocated) + " " + stringResource(R.string.budget_bucket_target, MoneyFormatter.formatRounded(row.target)),
                style = PennyTheme.type.s115.colored(c.mutedBright),
            )
        }
        PaceProgressBar(row.filled.tenths, Modifier.padding(vertical = PennyTheme.spacing.s2), fill = BarFill.Ramp, description = row.bucket.name)
        BasicText(
            when (val n = BudgetBoardBuilder.note(row)) {
                is BudgetBoardBuilder.BucketNote.Over -> stringResource(R.string.budget_bucket_over, MoneyFormatter.formatRounded(n.by))
                BudgetBoardBuilder.BucketNote.NothingAllocated -> stringResource(R.string.budget_bucket_nothing)
                is BudgetBoardBuilder.BucketNote.Spent -> stringResource(R.string.budget_bucket_spent, MoneyFormatter.formatRounded(n.amount))
            },
            style = PennyTheme.type.s105.colored(c.mutedDim),
        )
    }
}

@Composable
private fun SectionHeader(carried: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(
            start = PennyTheme.spacing.s3,
            end = PennyTheme.spacing.s3,
            top = PennyTheme.spacing.s16,
            bottom = PennyTheme.spacing.s9,
        ),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
        verticalAlignment = Alignment.Top,
    ) {
        SectionTitle(stringResource(R.string.budget_categories), Modifier.weight(1f))
        BasicText(
            stringResource(if (carried) R.string.budget_carried else R.string.budget_first_period),
            style = PennyTheme.type.s10.colored(PennyTheme.colors.mutedDim),
        )
    }
}

@Composable
private fun EmptyRows() {
    Column(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
        BasicText(stringResource(R.string.budget_empty_title), style = PennyTheme.type.s14.medium())
        BasicText(stringResource(R.string.budget_empty_body), style = PennyTheme.type.s125.colored(PennyTheme.colors.mutedDim))
    }
}

@Composable
private fun BudgetRowCard(row: BudgetedRow, paceTenths: Int, enabled: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val f = row.figures
    val spentTenths = f.spentPct?.tenths ?: 0
    val statusLabel = stringResource(
        when (f.status) {
            BudgetStatus.Breached -> R.string.status_breached
            BudgetStatus.OverPace -> R.string.status_over_pace
            BudgetStatus.UnderPace -> R.string.status_under_pace
            BudgetStatus.OnPace -> R.string.status_on_pace
            BudgetStatus.NoLimit -> R.string.status_no_limit
        },
    )
    val over = f.remaining.isNegative
    val tone = when {
        f.status == BudgetStatus.Breached -> StatusTone.Bad
        f.status == BudgetStatus.OverPace -> if (spentTenths >= BAD_FROM_TENTHS) StatusTone.Bad else StatusTone.Warn
        else -> StatusTone.Ok
    }
    PennyCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(start = PennyTheme.spacing.s13, end = PennyTheme.spacing.s13, top = PennyTheme.spacing.s13, bottom = PennyTheme.spacing.s11),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
                IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = { TokenIcon(row.limit.icon, size = 15.dp) })
                Column(Modifier.weight(1f)) {
                    BasicText(
                        row.limit.name,
                        style = PennyTheme.type.s13.medium(),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    BasicText(
                        (
                            row.limit.bucket.name + " · " +
                                if (row.committed && row.limit.flexibility == 1) {
                                    stringResource(R.string.budget_committed)
                                } else {
                                    stringResource(R.string.budget_flex, row.limit.flexibility)
                                }
                            ).uppercase(java.util.Locale.ROOT),
                        style = PennyTheme.type.s9.copy(letterSpacing = CAPS_TRACKING.em).colored(c.mutedDim),
                        modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                    )
                }
                if (f.status == BudgetStatus.NoLimit) PennyTag(statusLabel) else StatusPill(statusLabel, tone)
            }
            PaceProgressBar(
                spentTenths,
                Modifier.padding(top = PennyTheme.spacing.s11),
                paceTenths = paceTenths,
                fill = BarFill.Ramp,
                description = stringResource(
                    R.string.budget_row_desc,
                    statusLabel,
                    MoneyFormatter.formatRounded(f.spent),
                    MoneyFormatter.formatRounded(f.effective),
                ),
            )
            Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s7), horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText(
                    stringResource(R.string.budget_spent_of, MoneyFormatter.formatRounded(f.spent), MoneyFormatter.formatRounded(f.effective)),
                    style = PennyTheme.type.s105.colored(c.muted),
                )
                BasicText(
                    if (over) {
                        stringResource(R.string.budget_over, MoneyFormatter.formatRounded(f.remaining.abs()))
                    } else {
                        stringResource(R.string.budget_left, MoneyFormatter.formatRounded(f.remaining))
                    },
                    style = PennyTheme.type.s105.colored(if (over) c.bad else c.muted),
                )
            }
        }
    }
}

private const val BAD_FROM_TENTHS = 900
private const val CAPS_TRACKING = 0.07f

@Composable
private fun Unbudgeted(items: List<BoardUnbudgeted>, closed: Boolean, actions: BudgetActions) {
    val c = PennyTheme.colors
    Column {
        SectionTitle(
            stringResource(R.string.budget_not_budgeted),
            Modifier.padding(start = PennyTheme.spacing.s3, end = PennyTheme.spacing.s3, top = PennyTheme.spacing.s18, bottom = PennyTheme.spacing.s9),
        )
        PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r13) {
            Column {
                items.forEachIndexed { i, item ->
                    if (i > 0) RowDivider()
                    Row(
                        Modifier.fillMaxWidth().then(if (i == 0) Modifier.tourTarget(TourStep.BUDGET, priority = 1) else Modifier)
                            .clickable(enabled = !closed, role = Role.Button) { actions.onOpenLimit(item.categoryId) }
                            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
                    ) {
                        IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = { TokenIcon(item.icon, size = 15.dp) })
                        Column(Modifier.weight(1f)) {
                            BasicText(item.name, style = PennyTheme.type.s125)
                            BasicText(
                                if (item.spent.minor > 0) {
                                    stringResource(R.string.budget_spent_no_limit, MoneyFormatter.formatRounded(item.spent))
                                } else {
                                    stringResource(R.string.budget_nothing_no_limit)
                                },
                                style = PennyTheme.type.s10.colored(c.muted),
                                modifier = Modifier.padding(top = PennyTheme.spacing.s1),
                            )
                        }
                        if (!closed) BasicText(stringResource(R.string.budget_set_limit), style = PennyTheme.type.s11.colored(c.accent))
                    }
                }
            }
        }
        if (!closed) AddRow(stringResource(R.string.budget_new_category), actions.onNewCategory, Modifier.padding(top = PennyTheme.spacing.s11))
    }
}

/** S-BU-8 / S-BU-9. The flexibility control writes the per-period override, never the category. */
@Composable
fun LimitSheet(form: LimitForm, actions: BudgetActions) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onCloseLimit) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = PennyTheme.spacing.s14),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
        ) {
            app.pennypulse.core.ui.components.IconTile(glyph = "", content = { TokenIcon(form.icon, size = 18.dp) })
            Column(Modifier.weight(1f)) {
                BasicText(form.name, style = PennyTheme.type.s15.medium())
                BasicText(
                    stringResource(R.string.limit_bucket, form.bucket.name),
                    style = PennyTheme.type.s11.colored(c.mutedDim),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                )
            }
        }
        RowDivider(color = c.dividerSoft)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s26),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14),
        ) {
            Column {
                FieldLabel(stringResource(R.string.limit_for_period))
                PennyTextField(
                    form.amount,
                    actions.onLimitAmount,
                    placeholder = stringResource(R.string.limit_hint),
                    keyboardType = KeyboardType.Decimal,
                    contentDescription = stringResource(R.string.limit_for_period),
                    horizontalPadding = PennyTheme.spacing.s12,
                    verticalPadding = PennyTheme.spacing.s12,
                    textStyle = PennyTheme.type.s17,
                )
                if (form.error) {
                    BasicText(
                        stringResource(R.string.limit_invalid),
                        style = PennyTheme.type.s115.colored(c.ink),
                        modifier = Modifier.padding(top = PennyTheme.spacing.s6),
                    )
                }
            }
            Column {
                FieldLabel(stringResource(R.string.limit_leftovers))
                Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                    // A stored carry_capped limit shows as "Carry leftovers" and is only rewritten if a chip is tapped (ADR-04).
                    PennyChip(stringResource(R.string.limit_no_rollover), form.rollover == RolloverMode.NONE, { actions.onRollover(RolloverMode.NONE) })
                    PennyChip(stringResource(R.string.limit_carry), form.rollover != RolloverMode.NONE, { actions.onRollover(RolloverMode.CARRY) })
                }
            }
            Column {
                FieldLabel(stringResource(R.string.limit_flexibility))
                FlexibilityRow(form.flexibility, actions.onFlexibility)
                BasicText(
                    stringResource(if (form.flexibility == 1) R.string.limit_flex_committed else R.string.limit_flex_daily),
                    style = PennyTheme.type.s11.colored(c.mutedDim),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s7),
                )
                if (form.flexibility != form.categoryFlexibility) {
                    BasicText(
                        stringResource(R.string.limit_flex_override, form.categoryFlexibility),
                        style = PennyTheme.type.s11.colored(c.mutedDim),
                        modifier = Modifier.padding(top = PennyTheme.spacing.s3),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                if (form.exists) {
                    Box(
                        Modifier.size(48.dp).pennyBorder(c.hairlineStrong, RoundedCornerShape(PennyTheme.radii.r10))
                            .clickable(role = Role.Button, onClick = actions.onRemoveLimit),
                        contentAlignment = Alignment.Center,
                    ) { TablerIcon("trash", size = 16.dp, contentDescription = stringResource(R.string.limit_remove)) }
                }
                app.pennypulse.core.ui.components.PennyButton(stringResource(R.string.limit_save), actions.onSaveLimit, Modifier.weight(1f))
            }
        }
    }
}

/** S-BU-3. Editing a split bumps one bucket by 5 and never auto-balances; Save stays off until the four total 100. */
@Composable
fun IncomeSheet(form: IncomeForm, actions: BudgetActions) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onCloseIncome) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = PennyTheme.spacing.s12)) {
            BasicText(stringResource(R.string.income_title), style = PennyTheme.type.s15.medium())
            BasicText(
                stringResource(R.string.income_sub),
                style = PennyTheme.type.s115.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s3),
            )
        }
        RowDivider(color = c.dividerSoft)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s26),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14),
        ) {
            Column {
                FieldLabel(stringResource(R.string.income_expected))
                PennyTextField(
                    form.income,
                    actions.onIncomeAmount,
                    keyboardType = KeyboardType.Decimal,
                    contentDescription = stringResource(R.string.income_expected),
                    horizontalPadding = PennyTheme.spacing.s12,
                    verticalPadding = PennyTheme.spacing.s12,
                    textStyle = PennyTheme.type.s17,
                )
                if (form.needIncome) {
                    BasicText(
                        stringResource(R.string.income_need_amount),
                        style = PennyTheme.type.s115.colored(c.ink),
                        modifier = Modifier.padding(top = PennyTheme.spacing.s6),
                    )
                }
            }
            PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r12) {
                Column {
                    Bucket.userSelectable.forEach { b ->
                        RowDivider()
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s4),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4),
                        ) {
                            BasicText(
                                b.name,
                                style = PennyTheme.type.s125.copy(letterSpacing = PennyTheme.type.chip.letterSpacing),
                                modifier = Modifier.weight(1f),
                            )
                            Stepper("minus", stringResource(R.string.income_decrease, b.name)) { actions.onBump(b, -1) }
                            BasicText(
                                "${form.pct[b]}%",
                                style = PennyTheme.type.s135.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                                modifier = Modifier.width(44.dp),
                            )
                            Stepper("plus", stringResource(R.string.income_increase, b.name)) { actions.onBump(b, 1) }
                        }
                    }
                }
            }
            BasicText(stringResource(R.string.income_sum, form.sum), style = PennyTheme.type.s115.colored(c.mutedDim))
            if (!form.valid) {
                Row(
                    Modifier.fillMaxWidth().pennyBorder(
                        c.hairlineStrong,
                        RoundedCornerShape(PennyTheme.radii.r10),
                    ).padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
                ) {
                    TablerIcon("alert-triangle", size = 15.dp, tint = c.ink)
                    BasicText(stringResource(R.string.income_invalid), style = PennyTheme.type.s115.colored(c.ink))
                }
            }
            app.pennypulse.core.ui.components.PennyButton(
                stringResource(R.string.income_save),
                actions.onSaveIncome,
                Modifier.fillMaxWidth(),
                enabled = form.valid,
            )
        }
    }
}

@Composable
private fun Stepper(glyph: String, description: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        TablerIcon(glyph, size = 15.dp, tint = PennyTheme.colors.muted, contentDescription = description)
    }
}
