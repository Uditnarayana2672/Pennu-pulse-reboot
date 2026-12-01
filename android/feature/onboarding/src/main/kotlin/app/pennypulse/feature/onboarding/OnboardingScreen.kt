package app.pennypulse.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.ChoiceTile
import app.pennypulse.core.ui.components.FieldLabel
import app.pennypulse.core.ui.components.OutlineAction
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennyTextField
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.SalaryDayGrid
import app.pennypulse.core.ui.components.SegmentedTabs
import app.pennypulse.core.ui.components.SheetHeader
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.budget.AllocationRow
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.onboarding.CustomNameError
import app.pennypulse.domain.period.PeriodPlanner

/** The catalogue key of the "EMI & Loans" tile, which opens the debt mini-form instead of toggling. */
private const val DEBT_TILE_KEY = "emi_loans"

/** Every callback the onboarding screen raises. Defaults are no-ops so tests and previews pass only what they need. */
class OnboardingActions(
    val onBack: () -> Unit = {},
    val onIncome: (String) -> Unit = {},
    val onSalaryDay: (Int) -> Unit = {},
    val onToggle: (String) -> Unit = {},
    val onContinue: () -> Unit = {},
    val onOpenMore: () -> Unit = {},
    val onCloseMore: () -> Unit = {},
    val onAddFromCatalogue: (String) -> Unit = {},
    val onNewName: (String) -> Unit = {},
    val onNewBucket: (Bucket) -> Unit = {},
    val onCreateCustom: () -> Unit = {},
    val onLimit: (key: String, text: String) -> Unit = { _, _ -> },
    val onUseSuggested: () -> Unit = {},
    val onSkip: () -> Unit = {},
    /** P18: the "EMI & Loans" tile's mini-form. */
    val onOpenDebt: () -> Unit = {},
    val onCloseDebt: () -> Unit = {},
    val onDebtName: (String) -> Unit = {},
    val onDebtChange: (DebtDraft) -> Unit = {},
    val onAddDebt: (another: Boolean) -> Unit = {},
    val onRemoveDebt: (String) -> Unit = {},
)

/** Stateful entry: wires the ViewModel and routes its one-shot events. */
@Composable
fun OnboardingRoute(onCreated: (firstCategoryId: String) -> Unit, onExit: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { e ->
            when (e) {
                is OnboardingEvent.Created -> onCreated(e.firstCategoryId)
                OnboardingEvent.Exit -> onExit()
            }
        }
    }
    OnboardingContent(
        state,
        OnboardingActions(
            onBack = viewModel::back,
            onIncome = viewModel::setIncome,
            onSalaryDay = viewModel::setSalaryDay,
            onToggle = viewModel::toggle,
            onContinue = viewModel::next,
            onOpenMore = viewModel::openMore,
            onCloseMore = viewModel::closeMore,
            onAddFromCatalogue = viewModel::addFromCatalogue,
            onNewName = viewModel::setNewName,
            onNewBucket = viewModel::setNewBucket,
            onCreateCustom = viewModel::createCustom,
            onLimit = viewModel::setLimit,
            onUseSuggested = viewModel::useSuggested,
            onSkip = viewModel::skip,
            onOpenDebt = viewModel::openDebt,
            onCloseDebt = viewModel::closeDebt,
            onDebtName = viewModel::setDebtName,
            onDebtChange = viewModel::changeDebt,
            onAddDebt = viewModel::addDebt,
            onRemoveDebt = viewModel::removeDebt,
        ),
    )
}

/** Stateless, so the screenshot tests can render every step. */
@Composable
fun OnboardingContent(state: OnboardingUiState, actions: OnboardingActions = OnboardingActions()) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().imePadding()) {
            // The comp's header is 12 + (arrow row ~19) + 11 + 2 (progress) + 10 = 54dp tall with the progress bar at y=40. The back
            // target is 48dp, so it overlaps the progress bar's row: the bar is placed absolutely and the block keeps the comp's height.
            Box(Modifier.fillMaxWidth().height(52.dp)) {
                Row(
                    Modifier.padding(start = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-3).dp),
                ) {
                    Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = actions.onBack), contentAlignment = Alignment.Center) {
                        TablerIcon("arrow-left", size = 18.dp, contentDescription = stringResource(R.string.back))
                    }
                    BasicText(
                        stringResource(R.string.onboarding_step_of, state.step, OnboardingUiState.STEP_COUNT_TOTAL),
                        style = PennyTheme.type.s115.colored(c.mutedDim),
                    )
                }
                if (state.step >= 2 && !state.creating) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(end = PennyTheme.spacing.s4).size(width = 72.dp, height = 40.dp)
                            .clickable(role = Role.Button, onClick = actions.onSkip),
                        contentAlignment = Alignment.Center,
                    ) { BasicText(stringResource(R.string.onboarding_skip), style = PennyTheme.type.s125.colored(c.muted)) }
                }
                ProgressTrack(
                    state.step.toFloat() / OnboardingUiState.STEP_COUNT_TOTAL,
                    Modifier.align(Alignment.TopStart).padding(horizontal = PennyTheme.spacing.screen).offset(y = 40.dp),
                )
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(
                    start = PennyTheme.spacing.screen,
                    end = PennyTheme.spacing.screen,
                    top = PennyTheme.spacing.s8,
                    bottom = PennyTheme.spacing.s16,
                ),
            ) {
                when (state.step) {
                    1 -> StepIncome(state, actions.onIncome, actions.onSalaryDay)
                    2 -> StepCategories(state, actions.onToggle, actions.onOpenMore, actions.onOpenDebt)
                    else -> StepBudget(state, actions.onLimit, actions.onUseSuggested)
                }
            }
            Column(
                Modifier.padding(
                    start = PennyTheme.spacing.screen,
                    end = PennyTheme.spacing.screen,
                    top = PennyTheme.spacing.s10,
                    bottom = PennyTheme.spacing.s24,
                ).navigationBarsPadding(),
            ) {
                state.error?.let {
                    BasicText(it, style = PennyTheme.type.s12.colored(c.muted), modifier = Modifier.padding(bottom = PennyTheme.spacing.s8))
                }
                PennyButton(
                    text = if (state.step == OnboardingUiState.STEP_COUNT_VISIBLE) {
                        stringResource(R.string.onboarding_create)
                    } else {
                        stringResource(R.string.onboarding_continue)
                    },
                    onClick = actions.onContinue,
                    enabled = state.canContinue,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        state.more?.let { more ->
            Box(Modifier.fillMaxSize().imePadding()) { MoreSheet(state, more, actions) }
        }
        state.debtForm?.let { form ->
            Box(Modifier.fillMaxSize().imePadding()) { DebtSheet(state, form, actions) }
        }
    }
}

@Composable
private fun ProgressTrack(fraction: Float, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.pill)
    Box(modifier.fillMaxWidth().height(2.dp).background(c.hairline, shape)) {
        Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(c.ink, shape))
    }
}

@Composable
private fun StepTitle(title: String, body: String) {
    val c = PennyTheme.colors
    BasicText(
        title,
        style = PennyTheme.type.s20.medium().copy(letterSpacing = (-0.01).em),
        modifier = Modifier.padding(top = PennyTheme.spacing.s6),
    )
    BasicText(
        body,
        style = PennyTheme.type.s125.colored(c.mutedDim).leading(1.5f),
        modifier = Modifier.padding(top = PennyTheme.spacing.s7),
    )
}

@Composable
private fun StepIncome(state: OnboardingUiState, onIncome: (String) -> Unit, onSalaryDay: (Int) -> Unit) {
    StepTitle(stringResource(R.string.onboarding_income_title), stringResource(R.string.onboarding_income_body))
    Column(Modifier.padding(top = PennyTheme.spacing.s16)) {
        FieldLabel(stringResource(R.string.onboarding_income_label))
        PennyTextField(
            value = state.incomeText,
            onValueChange = onIncome,
            placeholder = stringResource(R.string.onboarding_income_hint),
            keyboardType = KeyboardType.Decimal,
            contentDescription = stringResource(R.string.onboarding_income_label),
        )
    }
    Column(Modifier.padding(top = PennyTheme.spacing.s20)) {
        FieldLabel(stringResource(R.string.onboarding_salary_label), bottomSpace = PennyTheme.spacing.s9)
        SalaryDayGrid(state.salaryDay, onSalaryDay)
        BasicText(
            if (state.salaryDay == PeriodPlanner.LAST_DAY) {
                stringResource(R.string.onboarding_salary_note_last_day)
            } else {
                stringResource(R.string.onboarding_salary_note, state.salaryDay)
            },
            style = PennyTheme.type.s115.colored(PennyTheme.colors.mutedDim),
            modifier = Modifier.padding(top = PennyTheme.spacing.s10),
        )
    }
}

@Composable
private fun StepCategories(state: OnboardingUiState, onToggle: (String) -> Unit, onOpenMore: () -> Unit, onOpenDebt: () -> Unit) {
    val c = PennyTheme.colors
    StepTitle(stringResource(R.string.onboarding_categories_title), stringResource(R.string.onboarding_categories_body))
    Row(
        Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s20, bottom = PennyTheme.spacing.s9),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(stringResource(R.string.onboarding_categories_label).uppercase(), style = PennyTheme.type.label)
        BasicText(state.counter, style = PennyTheme.type.s105.colored(c.mutedDim))
    }
    // The last tile is not a category: it opens the rest of the catalogue and the "create your own" form.
    val others = stringResource(R.string.onboarding_others)
    val tiles: List<CategoryTemplate?> = state.choices + null
    TileGrid(tiles) { t, mod ->
        if (t == null) {
            ChoiceTile(others, selected = false, onClick = onOpenMore, modifier = mod) { tint -> TablerIcon("plus", size = 16.dp, tint = tint) }
        } else {
            // The "EMI & Loans" tile opens the debt mini-form; it counts as chosen once a debt is added (P18, Q3).
            val isDebtTile = t.key == DEBT_TILE_KEY
            ChoiceTile(
                if (isDebtTile && state.debts.isNotEmpty()) "${t.name} · ${state.debts.size}" else t.name,
                selected = if (isDebtTile) state.debts.isNotEmpty() else t.key in state.selected,
                onClick = if (isDebtTile) onOpenDebt else ({ onToggle(t.key) }),
                modifier = mod,
            ) { tint ->
                TokenIcon(t.icon, size = 16.dp, tint = tint)
            }
        }
    }
}

/** Two tiles per row, 7dp apart, an odd last tile keeping half the width. */
@Composable
private fun <T> TileGrid(items: List<T>, tile: @Composable (T, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
        items.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
                pair.forEach { tile(it, Modifier.weight(1f)) }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MoreSheet(state: OnboardingUiState, more: MoreSheetState, actions: OnboardingActions) {
    val c = PennyTheme.colors
    val buckets = Bucket.userSelectable
    val bucketLabels = listOf(
        stringResource(R.string.onboarding_bucket_needs),
        stringResource(R.string.onboarding_bucket_wants),
        stringResource(R.string.onboarding_bucket_future),
        stringResource(R.string.onboarding_bucket_debt),
    )
    PennySheet(onDismiss = actions.onCloseMore) {
        SheetHeader("plus", stringResource(R.string.onboarding_more_title), stringResource(R.string.onboarding_more_sub))
        Column(
            Modifier.padding(horizontal = PennyTheme.spacing.s20, vertical = PennyTheme.spacing.s14),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
        ) {
            val rest = state.moreChoices
            if (rest.isEmpty()) {
                BasicText(stringResource(R.string.onboarding_more_none), style = PennyTheme.type.s12.colored(c.mutedDim))
            } else {
                TileGrid(rest) { t, mod ->
                    ChoiceTile(t.name, selected = false, onClick = { actions.onAddFromCatalogue(t.key) }, modifier = mod) { tint ->
                        TokenIcon(t.icon, size = 16.dp, tint = tint)
                    }
                }
            }
            Column(Modifier.padding(top = PennyTheme.spacing.s8)) {
                FieldLabel(stringResource(R.string.onboarding_new_label))
                PennyTextField(
                    value = more.name,
                    onValueChange = actions.onNewName,
                    placeholder = stringResource(R.string.onboarding_new_hint),
                    contentDescription = stringResource(R.string.onboarding_new_hint),
                )
            }
            SegmentedTabs(bucketLabels, buckets.indexOf(more.bucket).coerceAtLeast(0), { actions.onNewBucket(buckets[it]) })
            more.nameError?.let { err ->
                BasicText(
                    stringResource(if (err == CustomNameError.BLANK) R.string.onboarding_new_blank else R.string.onboarding_new_duplicate),
                    style = PennyTheme.type.s12.colored(c.muted),
                )
            }
            PennyButton(
                stringResource(R.string.onboarding_new_add),
                actions.onCreateCustom,
                Modifier.fillMaxWidth(),
                enabled = more.name.isNotBlank(),
                size = ButtonSize.Compact,
            )
            PennyButton(
                stringResource(R.string.onboarding_more_done),
                actions.onCloseMore,
                Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s16),
                style = ButtonStyle.Secondary,
                size = ButtonSize.Compact,
            )
        }
    }
}

@Composable
private fun StepBudget(state: OnboardingUiState, onLimit: (String, String) -> Unit, onUseSuggested: () -> Unit) {
    val c = PennyTheme.colors
    val plan = state.preview
    val pct = plan?.percentages
    StepTitle(stringResource(R.string.onboarding_preview_title), stringResource(R.string.onboarding_preview_body))
    if (plan == null) return
    val suggestion = state.suggestion
    if (suggestion.values.any { it.minor > 0 }) {
        OutlineAction(stringResource(R.string.onboarding_use_suggested), "sparkles", onUseSuggested, Modifier.padding(top = PennyTheme.spacing.s8))
    }
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Column(Modifier.padding(top = PennyTheme.spacing.s8).fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape)) {
        plan.rows.forEachIndexed { i, row ->
            if (i > 0) RowDivider()
            BudgetRow(
                row,
                icon = state.choices.firstOrNull { it.key == row.key }?.icon ?: "tabler:dots",
                text = state.limitTexts[row.key].orEmpty(),
                suggested = suggestion[row.key] ?: Money.ZERO,
                onText = { onLimit(row.key, it) },
            )
        }
        RowDivider(color = c.hairlineMedium.copy(alpha = 0.09f))
        TotalsRow(stringResource(R.string.onboarding_allocated), MoneyFormatter.formatRounded(plan.allocated))
        RowDivider()
        TotalsRow(stringResource(R.string.onboarding_unallocated), MoneyFormatter.formatRounded(plan.unallocated))
    }
    val empty = listOf(Bucket.NEEDS, Bucket.WANTS, Bucket.FUTURE, Bucket.DEBT).filter { b ->
        pct != null &&
            pct[b] > 0 &&
            plan.rows.none { it.bucket == b }
    }
    if (empty.isNotEmpty()) {
        val names = empty.joinToString(" and ") { it.name }
        BasicText(
            stringResource(R.string.onboarding_preview_empty_bucket, names),
            style = PennyTheme.type.s115.colored(c.mutedDim).leading(1.5f),
            modifier = Modifier.padding(top = PennyTheme.spacing.s10),
        )
    }
}

@Composable
private fun BudgetRow(row: AllocationRow, icon: String, text: String, suggested: Money, onText: (String) -> Unit) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 53.5.dp).padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        TokenIcon(icon, size = 16.dp)
        Column(Modifier.weight(1f)) {
            BasicText(row.name, style = PennyTheme.type.s13, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(
                row.bucket.name,
                style = PennyTheme.type.s10.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
        }
        PennyTextField(
            value = text,
            onValueChange = onText,
            modifier = Modifier.width(AMOUNT_FIELD_WIDTH),
            placeholder = MoneyFormatter.formatRounded(suggested),
            keyboardType = KeyboardType.Decimal,
            textAlign = TextAlign.End,
            contentDescription = stringResource(R.string.onboarding_amount_for, row.name),
            horizontalPadding = PennyTheme.spacing.s11,
            verticalPadding = PennyTheme.spacing.s8,
            textStyle = PennyTheme.type.s13,
        )
    }
}

private val AMOUNT_FIELD_WIDTH = 116.dp

@Composable
private fun TotalsRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11)) {
        BasicText(label, style = PennyTheme.type.s12.colored(PennyTheme.colors.mutedDim), modifier = Modifier.weight(1f))
        BasicText(value, style = PennyTheme.type.s13)
    }
}
