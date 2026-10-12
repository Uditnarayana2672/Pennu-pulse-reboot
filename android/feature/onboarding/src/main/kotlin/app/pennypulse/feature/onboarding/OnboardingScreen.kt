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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ChoiceTile
import app.pennypulse.core.ui.components.FieldLabel
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyTextField
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.SalaryDayGrid
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.budget.AllocationRow
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.MoneyFormatter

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
    OnboardingContent(state, viewModel::back, viewModel::setIncome, viewModel::setSalaryDay, viewModel::toggle, viewModel::next)
}

/** Stateless, so the screenshot tests can render every step. */
@Composable
fun OnboardingContent(
    state: OnboardingUiState,
    onBack: () -> Unit,
    onIncome: (String) -> Unit,
    onSalaryDay: (Int) -> Unit,
    onToggle: (String) -> Unit,
    onContinue: () -> Unit,
) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().imePadding()) {
        // The comp's header is 12 + (arrow row ~19) + 11 + 2 (progress) + 10 = 54dp tall with the progress bar at y=40. The back
        // target is 48dp, so it overlaps the progress bar's row: the bar is placed absolutely and the block keeps the comp's height.
        Box(Modifier.fillMaxWidth().height(52.dp)) {
            Row(
                Modifier.padding(start = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((-3).dp),
            ) {
                Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                    TablerIcon("arrow-left", size = 18.dp, contentDescription = stringResource(R.string.onboarding_back))
                }
                BasicText(
                    stringResource(R.string.onboarding_step_of, state.step, OnboardingUiState.STEP_COUNT_TOTAL),
                    style = PennyTheme.type.s115.colored(c.mutedDim),
                )
            }
            ProgressTrack(
                state.step.toFloat() / OnboardingUiState.STEP_COUNT_TOTAL,
                Modifier.align(Alignment.TopStart).padding(horizontal = PennyTheme.spacing.screen).offset(y = 40.dp),
            )
        }
        Column(
            Modifier.weight(
                1f,
            ).verticalScroll(
                rememberScrollState(),
            ).padding(
                start = PennyTheme.spacing.screen,
                end = PennyTheme.spacing.screen,
                top = PennyTheme.spacing.s8,
                bottom = PennyTheme.spacing.s16,
            ),
        ) {
            when (state.step) {
                1 -> StepIncome(state, onIncome, onSalaryDay)
                2 -> StepCategories(state, onToggle)
                else -> StepPreview(state)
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
                text = if (state.step ==
                    OnboardingUiState.STEP_COUNT_VISIBLE
                ) {
                    stringResource(R.string.onboarding_create)
                } else {
                    stringResource(R.string.onboarding_continue)
                },
                onClick = onContinue,
                enabled = state.canContinue,
                modifier = Modifier.fillMaxWidth(),
            )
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
            stringResource(R.string.onboarding_salary_note, state.salaryDay),
            style = PennyTheme.type.s115.colored(PennyTheme.colors.mutedDim),
            modifier = Modifier.padding(top = PennyTheme.spacing.s10),
        )
    }
}

@Composable
private fun StepCategories(state: OnboardingUiState, onToggle: (String) -> Unit) {
    val c = PennyTheme.colors
    StepTitle(stringResource(R.string.onboarding_categories_title), stringResource(R.string.onboarding_categories_body))
    Row(
        Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s20, bottom = PennyTheme.spacing.s9),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(stringResource(R.string.onboarding_categories_label).uppercase(), style = PennyTheme.type.label)
        BasicText(state.counter, style = PennyTheme.type.s105.colored(c.mutedDim))
    }
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
        state.choices.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
                pair.forEach { t ->
                    val on = t.key in state.selected
                    ChoiceTile(t.name, selected = on, onClick = {
                        onToggle(t.key)
                    }, modifier = Modifier.weight(1f)) { tint -> TokenIcon(t.icon, size = 16.dp, tint = tint) }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StepPreview(state: OnboardingUiState) {
    val c = PennyTheme.colors
    val plan = state.preview
    val pct = plan?.percentages
    StepTitle(
        stringResource(R.string.onboarding_preview_title),
        if (pct != null &&
            pct.debt > 0
        ) {
            stringResource(R.string.onboarding_preview_body_debt)
        } else {
            stringResource(R.string.onboarding_preview_body)
        },
    )
    if (plan == null) return
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Column(Modifier.padding(top = PennyTheme.spacing.s16).fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape)) {
        plan.rows.forEachIndexed { i, row ->
            if (i > 0) RowDivider()
            PreviewRow(row, state.choices.firstOrNull { it.key == row.key }?.icon ?: "tabler:dots")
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
private fun PreviewRow(row: AllocationRow, icon: String) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 53.5.dp).padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        TokenIcon(icon, size = 16.dp)
        Column(Modifier.weight(1f)) {
            BasicText(row.name, style = PennyTheme.type.s13)
            BasicText(
                row.bucket.name,
                style = PennyTheme.type.s10.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
        }
        BasicText(MoneyFormatter.formatRounded(row.limit), style = PennyTheme.type.s13)
    }
}

@Composable
private fun TotalsRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11)) {
        BasicText(label, style = PennyTheme.type.s12.colored(PennyTheme.colors.mutedDim), modifier = Modifier.weight(1f))
        BasicText(value, style = PennyTheme.type.s13)
    }
}
