package app.pennypulse.feature.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.BarFill
import app.pennypulse.core.ui.components.HeaderStat
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.PaceProgressBar
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyStatHeader
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.AccentBorderWidth
import app.pennypulse.core.ui.theme.CapFontScale
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.core.ui.theme.semibold
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.analysis.AnalysisView
import app.pennypulse.domain.analysis.BudgetUse
import app.pennypulse.domain.analysis.CategoryShare
import app.pennypulse.domain.analysis.DayValue
import app.pennypulse.domain.analysis.Rollup
import app.pennypulse.domain.analysis.UsageTone
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.time.Clock
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.delay

data class AnalysisActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPane: (AnalysisPane) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAdd: () -> Unit = {},
)

@Composable
fun AnalysisRoute(
    onAddTransaction: () -> Unit,
    viewModel: AnalysisViewModel = hiltViewModel(),
    clock: Clock = Clock.systemDefaultZone(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AnalysisContent(
        state,
        LocalDate.now(clock),
        AnalysisActions(viewModel::previous, viewModel::next, viewModel::setPane, viewModel::retry, onAddTransaction),
    )
}

@Composable
fun AnalysisContent(
    state: AnalysisUiState,
    today: LocalDate,
    actions: AnalysisActions,
) {
    val c = PennyTheme.colors
    val ready = (state.load as? AnalysisLoad.Ready)?.data
    Column(Modifier.fillMaxSize().background(c.bg)) {
        CapFontScale { Header(ready, actions) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(PennyTheme.spacing.s14),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
        ) {
            Box(Modifier.padding(bottom = PennyTheme.spacing.s2)) { PanePicker(state.pane, actions.onPane) }
            when (val load = state.load) {
                AnalysisLoad.Loading -> Skeleton()
                AnalysisLoad.Failed -> Failed(actions.onRetry)
                is AnalysisLoad.Ready ->
                    if (load.data.snapshot.isEmpty) Empty(actions.onAdd) else Pane(state, load.data, today)
            }
        }
    }
}

@Composable
private fun Header(
    data: AnalysisView?,
    actions: AnalysisActions,
) {
    val c = PennyTheme.colors
    val snap = data?.snapshot
    val total = snap?.total ?: Money.ZERO
    PennyStatHeader(
        periodLabel = data?.let { DateLabels.range(it.span.startsOn, it.span.endsOn) } ?: "—",
        hasPrevious = data?.hasPrevious == true,
        hasNext = data?.hasNext == true,
        onPrevious = actions.onPrevious,
        onNext = actions.onNext,
        previousDescription = stringResource(R.string.analysis_prev_period),
        nextDescription = stringResource(R.string.analysis_next_period),
        stats = listOf(
            HeaderStat(stringResource(R.string.analysis_expense), MoneyFormatter.formatExact(snap?.expense ?: Money.ZERO), c.neg),
            HeaderStat(stringResource(R.string.analysis_income), MoneyFormatter.formatExact(snap?.income ?: Money.ZERO), c.pos),
            HeaderStat(stringResource(R.string.analysis_total), MoneyFormatter.formatExact(total), if (total.isNegative) c.neg else c.pos),
        ),
    )
}

@Composable
private fun paneLabel(pane: AnalysisPane): String =
    stringResource(
        when (pane) {
            AnalysisPane.ACCOUNT -> R.string.analysis_pane_account
            AnalysisPane.EXPENSE_OVERVIEW -> R.string.analysis_pane_expense_overview
            AnalysisPane.EXPENSE_FLOW -> R.string.analysis_pane_expense_flow
            AnalysisPane.INCOME_FLOW -> R.string.analysis_pane_income_flow
            AnalysisPane.INCOME_OVERVIEW -> R.string.analysis_pane_income_overview
        },
    )

@Composable
private fun PanePicker(
    pane: AnalysisPane,
    onPane: (AnalysisPane) -> Unit,
) {
    val c = PennyTheme.colors
    var open by rememberSaveable { mutableStateOf(false) }
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    val label = paneLabel(pane)
    val description = stringResource(R.string.analysis_pane_picker, label)
    Column {
        Row(
            Modifier.fillMaxWidth().background(c.surface, shape).border(AccentBorderWidth, c.accent, shape).padding(AccentBorderWidth)
                .clickable(role = Role.DropdownList) { open = !open }
                .padding(horizontal = PennyTheme.spacing.s18, vertical = PennyTheme.spacing.s13)
                .semantics(mergeDescendants = true) { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TablerIcon("chevron-down", size = 15.dp, tint = c.ink)
            BasicText(
                label.uppercase(Locale.ROOT),
                style = PennyTheme.type.s125.medium().copy(letterSpacing = PICKER_TRACKING.em),
            )
        }
        if (open) {
            val menuShape = RoundedCornerShape(PennyTheme.radii.r12)
            Column(
                Modifier.padding(top = PennyTheme.spacing.s8).fillMaxWidth().background(c.surface, menuShape).pennyBorder(c.hairline, menuShape),
            ) {
                AnalysisPane.entries.forEachIndexed { i, p ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.divider))
                    val on = p == pane
                    BasicText(
                        paneLabel(p),
                        style = PennyTheme.type.s125.colored(if (on) c.accent else c.ink),
                        modifier = Modifier.fillMaxWidth().background(if (on) c.track else Color.Transparent)
                            .clickable(role = Role.RadioButton) {
                                open = false
                                onPane(p)
                            }
                            .padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s12),
                    )
                }
            }
        }
    }
}

private const val PICKER_TRACKING = 0.08f

@Composable
private fun Pane(
    state: AnalysisUiState,
    data: AnalysisView,
    today: LocalDate,
) {
    val snap = data.snapshot
    when (state.pane) {
        AnalysisPane.ACCOUNT -> AccountPane(snap)
        AnalysisPane.EXPENSE_OVERVIEW -> {
            state.forecast?.let { ForecastCard(it, state.waiting) }
            state.speed?.let { SpeedCard(it) }
            OverviewPane(snap.expenseRollup, isIncome = false, state.budgetUse)
        }
        AnalysisPane.INCOME_OVERVIEW -> OverviewPane(snap.incomeRollup, isIncome = true)
        AnalysisPane.EXPENSE_FLOW -> FlowPane(snap, snap.expenseDaily, isIncome = false, today)
        AnalysisPane.INCOME_FLOW -> FlowPane(snap, snap.incomeDaily, isIncome = true, today)
    }
}

@Composable
private fun shareName(share: CategoryShare): String = share.name.ifBlank { stringResource(R.string.analysis_no_category) }

@Composable
private fun OverviewPane(
    rollup: Rollup,
    isIncome: Boolean,
    budgetUse: List<BudgetUse> = emptyList(),
) {
    val c = PennyTheme.colors
    var selected by rememberSaveable(isIncome) { mutableStateOf<Int?>(null) }
    val title = stringResource(if (isIncome) R.string.analysis_pane_income_overview else R.string.analysis_pane_expense_overview)
    val noCategory = stringResource(R.string.analysis_no_category)
    val sliceNames = rollup.slices.map { if (it.isOther) stringResource(R.string.analysis_other, it.otherCount) else it.label.ifBlank { noCategory } }
    val description = stringResource(
        R.string.analysis_cd_donut,
        title,
        rollup.slices.mapIndexed { i, s ->
            stringResource(R.string.analysis_cd_slice, sliceNames[i], percent(s.hundredths), MoneyFormatter.formatExact(s.amount))
        }.joinToString("; "),
    )
    if (rollup.isEmpty) {
        PennyCard(Modifier.fillMaxWidth()) {
            BasicText(
                stringResource(R.string.analysis_empty_title),
                style = PennyTheme.type.s125.colored(c.mutedDim).copy(textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().padding(PennyTheme.spacing.s26),
            )
        }
        return
    }
    PennyCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(PennyTheme.spacing.s14),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14),
        ) {
            DonutChart(
                rollup.slices,
                stringResource(if (isIncome) R.string.analysis_incomes_centre else R.string.analysis_expenses_centre),
                AnalysisMath.abbreviate(rollup.total).let { "₹$it" },
                selected,
                { selected = it },
                description,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5)) {
                rollup.slices.forEachIndexed { i, s ->
                    Row(
                        Modifier.clickable { selected = if (selected == i) null else i },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7),
                    ) {
                        Swatch(c.donut[s.colorIndex.coerceIn(0, c.donut.lastIndex)])
                        BasicText(
                            sliceNames[i],
                            style = PennyTheme.type.s105.colored(if (selected == i) c.ink else c.muted).leading(1.25f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
    if (budgetUse.isNotEmpty()) BudgetUsedCard(budgetUse)
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = PennyTheme.spacing.s14)) {
            rollup.shares.forEachIndexed { i, share ->
                val sliceIndex = if (i < AnalysisMath.DONUT_SLICES) i else rollup.slices.lastIndex
                CategoryRow(share, c.donut[rollup.slices[sliceIndex].colorIndex.coerceIn(0, c.donut.lastIndex)], isIncome, i > 0, selected == sliceIndex) {
                    selected = if (selected == sliceIndex) null else sliceIndex
                }
            }
        }
    }
}

private fun percent(hundredths: Int): String = "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}%"

/**
 * "Budget used": each limited category as the share of its OWN limit spent, so a large category (rent) never crowds out a small one
 * that is nearly used up. The bar is the Budget page's green-to-red ramp; the figure takes the tone's colour.
 */
@Composable
private fun BudgetUsedCard(rows: List<BudgetUse>) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PennyTheme.spacing.s14)) {
            BasicText(stringResource(R.string.analysis_budget_used), style = PennyTheme.type.s125.medium().heading(PennyTheme.type.headingFamily))
            BasicText(
                stringResource(R.string.analysis_budget_used_sub),
                style = PennyTheme.type.s105.colored(c.muted),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2, bottom = PennyTheme.spacing.s4),
            )
            rows.forEach { row ->
                val tone = when (row.tone) {
                    UsageTone.OK -> c.ok
                    UsageTone.NEAR -> c.warn
                    UsageTone.OVER -> c.bad
                }
                val pct = stringResource(R.string.analysis_budget_used_pct, row.used.tenths / TENTHS)
                val over = row.spent - row.limit
                val detail = if (over.minor > 0) {
                    stringResource(R.string.analysis_budget_used_over, MoneyFormatter.formatRounded(over))
                } else {
                    stringResource(R.string.analysis_budget_used_of, MoneyFormatter.formatRounded(row.spent), MoneyFormatter.formatRounded(row.limit))
                }
                Column(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s10)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
                        IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = { TokenIcon(row.icon, size = 15.dp) })
                        BasicText(
                            row.name,
                            style = PennyTheme.type.s12.semibold(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        BasicText(pct, style = PennyTheme.type.s12.semibold().colored(tone), maxLines = 1)
                    }
                    PaceProgressBar(
                        row.used.tenths.coerceAtMost(FULL_TENTHS),
                        Modifier.padding(top = PennyTheme.spacing.s7),
                        fill = BarFill.Ramp,
                        height = 6.dp,
                        description = stringResource(R.string.analysis_cd_budget_used, row.name, pct, detail),
                    )
                    BasicText(
                        detail,
                        style = PennyTheme.type.s105.colored(if (over.minor > 0) c.bad else c.muted),
                        modifier = Modifier.padding(top = PennyTheme.spacing.s5),
                    )
                }
            }
        }
    }
}

private const val TENTHS = 10
private const val FULL_TENTHS = 1000

@Composable
private fun CategoryRow(
    share: CategoryShare,
    color: Color,
    isIncome: Boolean,
    divider: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        if (divider) Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.divider))
        Row(
            Modifier.fillMaxWidth().background(if (highlighted) c.fillSelected else Color.Transparent).padding(vertical = PennyTheme.spacing.s11),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
        ) {
            IconTile(glyph = "", size = 34.dp, radius = PennyTheme.radii.r10, content = { TokenIcon(share.icon ?: "tabler:dots", size = 17.dp) })
            Column(Modifier.weight(1f)) {
                BasicText(shareName(share), style = PennyTheme.type.s12.semibold(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = PennyTheme.spacing.s6).fillMaxWidth().height(6.dp).background(c.track, RoundedCornerShape(PennyTheme.radii.pill))) {
                    val fraction = (share.hundredths / FULL_PERCENT).coerceIn(MIN_FILL, 1f)
                    Box(Modifier.fillMaxWidth(fraction).height(6.dp).background(color, RoundedCornerShape(PennyTheme.radii.pill)))
                }
            }
            BasicText(
                (if (isIncome) "+" else "−") + MoneyFormatter.formatExact(share.amount),
                style = PennyTheme.type.s115.colored(if (isIncome) c.pos else c.neg),
                maxLines = 1,
            )
            BasicText(
                percent(share.hundredths),
                style = PennyTheme.type.s115.colored(c.muted).copy(textAlign = TextAlign.End),
                modifier = Modifier.width(48.dp),
                maxLines = 1,
            )
        }
    }
}

private const val FULL_PERCENT = 10_000f
private const val MIN_FILL = 0.02f

@Composable
private fun AccountPane(snap: AnalysisSnapshot) {
    val c = PennyTheme.colors
    val noAccount = stringResource(R.string.analysis_no_account)
    val bars = snap.accountRows.map { AccountBar(it.name.ifBlank { noAccount }, it.expense, it.income) }
    val context = LocalContext.current
    val description = stringResource(
        R.string.analysis_cd_accounts,
        bars.joinToString("; ") {
            context.getString(R.string.analysis_cd_account, it.name, MoneyFormatter.formatExact(it.expense), MoneyFormatter.formatExact(it.income))
        },
    )
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PennyTheme.spacing.s14)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s10),
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14, Alignment.End),
            ) {
                LegendKey(c.neg, stringResource(R.string.analysis_expense))
                LegendKey(c.pos, stringResource(R.string.analysis_income))
            }
            AccountBarChart(bars, description)
        }
    }
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = PennyTheme.spacing.s14)) {
            snap.accountRows.forEachIndexed { i, row ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.divider))
                Row(
                    Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s11),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
                ) {
                    IconTile(glyph = "", size = 34.dp, radius = PennyTheme.radii.r10, content = { TokenIcon(row.icon ?: "tabler:wallet", size = 17.dp) })
                    Column(Modifier.weight(1f)) {
                        BasicText(row.name.ifBlank { noAccount }, style = PennyTheme.type.s12, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(
                            stringResource(R.string.analysis_this_period),
                            style = PennyTheme.type.s10.colored(c.mutedDim),
                            modifier = Modifier.padding(top = PennyTheme.spacing.s3),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                        AmountChip("−" + MoneyFormatter.formatExact(row.expense), c.neg)
                        AmountChip(MoneyFormatter.formatExact(row.income), c.pos)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendKey(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5)) {
        Swatch(color)
        BasicText(label, style = PennyTheme.type.s105.colored(PennyTheme.colors.muted))
    }
}

@Composable
private fun AmountChip(
    text: String,
    color: Color,
) {
    val shape = RoundedCornerShape(PennyTheme.radii.r7)
    BasicText(
        text,
        style = PennyTheme.type.s105.colored(color),
        modifier = Modifier.border(0.5.dp, color, shape).padding(horizontal = PennyTheme.spacing.s7, vertical = PennyTheme.spacing.s3),
        maxLines = 1,
    )
}

@Composable
private fun FlowPane(
    snap: AnalysisSnapshot,
    series: List<DayValue>,
    isIncome: Boolean,
    today: LocalDate,
) {
    val c = PennyTheme.colors
    val color = if (isIncome) c.pos else c.neg
    val name = stringResource(if (isIncome) R.string.analysis_series_income else R.string.analysis_series_expense)
    val peak = series.maxByOrNull { it.amount }
    val total = Money(series.sumOf { it.amount.minor })
    val description = if (peak == null || peak.amount.isZero) {
        stringResource(R.string.analysis_cd_flow_empty, name)
    } else {
        stringResource(
            R.string.analysis_cd_flow,
            name,
            MoneyFormatter.formatExact(peak.amount),
            DateLabels.dayMonth(peak.day),
            MoneyFormatter.formatExact(total),
        )
    }
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PennyTheme.spacing.s14)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s10),
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Swatch(color)
                BasicText(name, style = PennyTheme.type.s105.colored(c.muted))
            }
            FlowLineChart(
                series.map { it.amount },
                DateLabels.dayMonth(series.first().day),
                DateLabels.dayMonth(series[series.size / 2].day),
                DateLabels.dayMonth(series.last().day),
                color,
                description,
            )
        }
    }
    val cells = AnalysisMath.calendar(series)
    val context = LocalContext.current
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PennyTheme.spacing.s14)) {
            BasicText(
                DateLabels.range(snap.period.startsOn, snap.period.endsOn),
                style = PennyTheme.type.s125.medium().heading(PennyTheme.type.headingFamily),
                modifier = Modifier.padding(bottom = PennyTheme.spacing.s8),
            )
            FlowCalendar(
                cells,
                listOf(
                    stringResource(R.string.analysis_weekday_sun),
                    stringResource(R.string.analysis_weekday_mon),
                    stringResource(R.string.analysis_weekday_tue),
                    stringResource(R.string.analysis_weekday_wed),
                    stringResource(R.string.analysis_weekday_thu),
                    stringResource(R.string.analysis_weekday_fri),
                    stringResource(R.string.analysis_weekday_sat),
                ),
                monthLabel = { cell -> if (cell.showMonth) cell.day?.let { DateLabels.dayMonth(it).substringAfter(' ') }.orEmpty() else "" },
                dayDescription = { cell ->
                    cell.day?.let {
                        context.getString(R.string.analysis_cd_calendar_day, DateLabels.dayMonth(it), MoneyFormatter.formatExact(cell.amount))
                    }.orEmpty()
                },
                today = today,
                negative = !isIncome,
            )
        }
    }
}

@Composable
private fun Empty(onAdd: () -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp, start = 10.dp, end = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s13),
    ) {
        IconTile(glyph = "chart-histogram", size = 52.dp, radius = PennyTheme.radii.r16, glyphSize = 22.dp, background = c.surface)
        BasicText(stringResource(R.string.analysis_empty_title), style = PennyTheme.type.s16.medium())
        BasicText(
            stringResource(R.string.analysis_empty_body),
            style = PennyTheme.type.s125.colored(c.mutedDim).leading(1.5f).copy(textAlign = TextAlign.Center),
        )
        PennyButton(stringResource(R.string.analysis_empty_action), onAdd, Modifier.padding(top = PennyTheme.spacing.s2))
    }
}

@Composable
private fun Failed(onRetry: () -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s13),
    ) {
        BasicText(stringResource(R.string.analysis_error_title), style = PennyTheme.type.s16.medium().colored(c.ink))
        PennyButton(stringResource(R.string.analysis_error_action), onRetry)
    }
}

/** Placeholder blocks, shown only if loading outlasts 150ms so a fast query never flashes them. */
@Composable
private fun Skeleton() {
    var visible by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SKELETON_DELAY_MS)
        visible = true
    }
    if (!visible) return
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    repeat(2) { Box(Modifier.fillMaxWidth().height(if (it == 0) 178.dp else 220.dp).background(c.track, shape)) }
}

private const val SKELETON_DELAY_MS = 150L
