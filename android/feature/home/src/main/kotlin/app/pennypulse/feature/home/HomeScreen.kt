package app.pennypulse.feature.home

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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.data.home.Reminder
import app.pennypulse.core.ui.components.PaceProgressBar
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyLogo
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennyTag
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
import app.pennypulse.domain.budget.ForecastResult
import app.pennypulse.domain.budget.ForecastStatus
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.home.HomeModel
import app.pennypulse.domain.home.HomeRisk
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.time.LocalDate
import java.util.Locale

data class HomeActions(
    val onBudget: () -> Unit = {},
    /** Opens the + page; a date pre-fills it (the never-miss-twice catch-up, S-HO-12). */
    val onLog: (LocalDate?) -> Unit = {},
    val onSettings: () -> Unit = {},
    val onCategories: () -> Unit = {},
    val onAccounts: () -> Unit = {},
    val onOpenSheet: (HomeSheet) -> Unit = {},
    val onCloseSheet: () -> Unit = {},
)

@Composable
fun HomeRoute(
    onBudget: () -> Unit,
    onLog: (LocalDate?) -> Unit,
    onSettings: () -> Unit,
    onCategories: () -> Unit,
    onAccounts: () -> Unit,
    requestedSheet: HomeSheet? = null,
    onSheetRequestHandled: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(requestedSheet) {
        if (requestedSheet != null) {
            viewModel.openSheet(requestedSheet)
            onSheetRequestHandled()
        }
    }
    // A sheet's action leaves Home, so it closes first: coming back shows Home, not a stale sheet.
    fun leaving(go: () -> Unit) = {
        viewModel.closeSheet()
        go()
    }
    HomeContent(
        state,
        HomeActions(
            onBudget = leaving(onBudget),
            onLog = { date ->
                viewModel.closeSheet()
                onLog(date)
            },
            onSettings = leaving(onSettings),
            onCategories = leaving(onCategories),
            onAccounts = leaving(onAccounts),
            onOpenSheet = viewModel::openSheet,
            onCloseSheet = viewModel::closeSheet,
        ),
    )
}

@Composable
fun HomeContent(state: HomeUiState, actions: HomeActions) {
    val m = state.model
    Box(Modifier.fillMaxSize().background(PennyTheme.colors.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Header(m, actions)
            if (m != null) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState())
                        .padding(start = PennyTheme.spacing.screen, end = PennyTheme.spacing.screen, bottom = PennyTheme.spacing.s20),
                ) {
                    if (m.state == HomeState.NoBudget) NoBudget(actions.onBudget) else Budgeted(m, state.today, actions)
                }
            } else {
                Box(Modifier.weight(1f))
            }
        }
        when (state.sheet) {
            HomeSheet.Notifications -> if (m != null) NotificationSheet(m, state.reminder, actions)
            HomeSheet.Menu -> MenuSheet(actions)
            null -> Unit
        }
    }
}

@Composable
private fun Header(m: HomeModel?, actions: HomeActions) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(
            start = PennyTheme.spacing.screen,
            end = PennyTheme.spacing.s6,
        ).padding(top = PennyTheme.spacing.s10, bottom = PennyTheme.spacing.s12)
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyLogo()
            BasicText(stringResource(R.string.home_app_name), style = PennyTheme.type.s15.semibold(), modifier = Modifier.semantics { heading() })
            BasicText(
                m?.span?.let { DateLabels.range(it.startsOn, it.endsOn) } ?: stringResource(R.string.home_no_period),
                style = PennyTheme.type.s11.colored(c.mutedDim),
                maxLines = 1,
                softWrap = false,
            )
        }
        if (m != null) {
            val shape = RoundedCornerShape(PennyTheme.radii.pill)
            val a11y = stringResource(R.string.home_streak_a11y, m.streak.current)
            Row(
                Modifier.pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s9, vertical = PennyTheme.spacing.s5)
                    .clearAndSetSemantics { contentDescription = a11y },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5),
            ) {
                TablerIcon("flame", size = 13.dp)
                BasicText(m.streak.current.toString(), style = PennyTheme.type.s12.colored(c.mutedBright))
            }
        }
        // 48dp targets around the comp's 32px boxes; the touch areas overlap the 6px gap rather than widening the header.
        SquareIconButton(
            "bell",
            stringResource(R.string.home_notifications),
            { actions.onOpenSheet(HomeSheet.Notifications) },
            dot = m?.streak?.loggedToday == false,
        )
        SquareIconButton("dots-vertical", stringResource(R.string.home_menu), { actions.onOpenSheet(HomeSheet.Menu) })
    }
}

@Composable
private fun NoBudget(onBudget: () -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 80.dp, start = PennyTheme.spacing.s24, end = PennyTheme.spacing.s24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14),
    ) {
        val shape = RoundedCornerShape(PennyTheme.radii.r16)
        Box(Modifier.size(52.dp).background(c.surface, shape).pennyBorder(c.hairline, shape), contentAlignment = Alignment.Center) {
            TablerIcon("target-arrow", size = 22.dp)
        }
        BasicText(stringResource(R.string.home_no_budget_title), style = PennyTheme.type.s17.medium())
        BasicText(
            stringResource(R.string.home_no_budget_body),
            style = PennyTheme.type.s13.colored(c.mutedDim).leading(1.5f).copy(textAlign = TextAlign.Center),
        )
        InkButton(stringResource(R.string.home_no_budget_action), onBudget, Modifier.padding(top = PennyTheme.spacing.s4))
    }
}

@Composable
private fun InkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Box(
        modifier.heightIn(min = 48.dp).background(c.ink, shape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s22, vertical = PennyTheme.spacing.s13),
        contentAlignment = Alignment.Center,
    ) { BasicText(text, style = PennyTheme.type.s14.medium().colored(c.inkOnFill)) }
}

private fun rupees(m: Money) = MoneyFormatter.formatRounded(m)

@Composable
private fun Budgeted(m: HomeModel, today: LocalDate, actions: HomeActions) {
    val c = PennyTheme.colors
    val sts = m.safeToSpend ?: return
    val clock = m.clock ?: return
    // Hero.
    Column(Modifier.padding(top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s18)) {
        BasicText(stringResource(R.string.home_safe_label).uppercase(Locale.ROOT), style = PennyTheme.type.label)
        BasicText(rupees(sts.displayed), style = PennyTheme.type.hero, modifier = Modifier.padding(top = PennyTheme.spacing.s6))
        Row(Modifier.padding(top = PennyTheme.spacing.s7), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            BasicText(stringResource(R.string.home_baseline, rupees(sts.baseline)), style = PennyTheme.type.s12.colored(c.mutedBright))
            BasicText("·", style = PennyTheme.type.s12.colored(c.dot))
            BasicText(
                if (sts.ahead.isNegative) {
                    stringResource(R.string.home_behind, rupees(sts.ahead.abs()))
                } else {
                    stringResource(R.string.home_ahead, rupees(sts.ahead))
                },
                style = PennyTheme.type.s12.colored(c.mutedBright),
            )
        }
        if (sts.capApplied) {
            Row(
                Modifier.padding(top = PennyTheme.spacing.s9),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
            ) {
                TablerIcon("shield-check", size = 13.dp, tint = c.mutedDim)
                BasicText(stringResource(R.string.home_capped, rupees(sts.uncapped - sts.displayed)), style = PennyTheme.type.s115.colored(c.mutedDim))
            }
        }
    }
    // Pace card.
    PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r16) {
        Column(Modifier.padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s13)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText(
                    stringResource(R.string.home_day_line, clock.elapsed, clock.daysInPeriod, clock.remaining),
                    style = PennyTheme.type.s12.colored(c.mutedBright),
                )
                BasicText(stringResource(R.string.home_flex_left, rupees(sts.flexibleRemaining)), style = PennyTheme.type.s12.colored(c.mutedBright))
            }
            PaceProgressBar(
                fillTenths = clock.completed * 1000 / clock.daysInPeriod,
                modifier = Modifier.padding(top = PennyTheme.spacing.s7),
                description = stringResource(R.string.home_period_progress_a11y, clock.elapsed, clock.daysInPeriod),
            )
        }
    }
    m.nudge?.let { n ->
        Callout(
            glyph = "flame",
            title = stringResource(R.string.home_nudge_title),
            sub = stringResource(
                R.string.home_nudge_sub,
                n.streak,
                stringResource(if (n.freezeAvailable) R.string.home_nudge_freeze else R.string.home_nudge_never_miss),
            ),
            strong = true,
            onClick = { actions.onLog(null) },
        )
    }
    if (m.catchUp) CatchUp(today, actions.onLog)
    if (m.state == HomeState.NoTransactions) {
        Callout("pencil-plus", stringResource(R.string.home_no_txn_title), stringResource(R.string.home_no_txn_sub), strong = false, onClick = null)
    }
    m.forecast?.let { ForecastCard(it) }
    if (m.state == HomeState.InsufficientData) Insufficient(m.forecastDaysToGo)
    if (m.atRisk.isNotEmpty()) AtRiskList(m.atRisk, clock.pace.label, actions.onBudget)
}

@Composable
private fun Callout(glyph: String, title: String, sub: String, strong: Boolean, onClick: (() -> Unit)?) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Row(
        Modifier.padding(top = PennyTheme.spacing.s10).fillMaxWidth().heightIn(min = 48.dp).background(c.surface, shape)
            .pennyBorder(if (strong) c.hairlineStrong else c.hairline, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s13),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        TablerIcon(glyph, size = 18.dp, tint = if (strong) c.ink else c.mutedBright)
        Column(Modifier.weight(1f)) {
            BasicText(title, style = PennyTheme.type.s135.medium())
            BasicText(sub, style = PennyTheme.type.s115.colored(c.mutedDim), modifier = Modifier.padding(top = PennyTheme.spacing.s2))
        }
        if (onClick != null) TablerIcon("chevron-right", size = 16.dp, tint = c.mutedDim)
    }
}

/** S-HO-12. Not in the comp (it only mentions "never miss twice"): designed from its tokens as a callout with two actions. */
@Composable
private fun CatchUp(today: LocalDate, onLog: (LocalDate?) -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Column(
        Modifier.padding(top = PennyTheme.spacing.s10).fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape)
            .padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s13),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11)) {
            TablerIcon("calendar", size = 18.dp)
            Column(Modifier.weight(1f)) {
                BasicText(stringResource(R.string.home_catchup_title), style = PennyTheme.type.s135.medium())
                BasicText(
                    stringResource(R.string.home_catchup_sub),
                    style = PennyTheme.type.s115.colored(c.mutedDim),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                )
            }
        }
        Row(Modifier.padding(top = PennyTheme.spacing.s12), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            val button = RoundedCornerShape(PennyTheme.radii.r10)
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).background(c.ink, button).clickable(role = Role.Button) { onLog(today.minusDays(1)) },
                contentAlignment = Alignment.Center,
            ) { BasicText(stringResource(R.string.home_catchup_yesterday), style = PennyTheme.type.s135.medium().colored(c.inkOnFill)) }
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).pennyBorder(c.hairlineStrong, button).clickable(role = Role.Button) { onLog(null) },
                contentAlignment = Alignment.Center,
            ) { BasicText(stringResource(R.string.home_catchup_today), style = PennyTheme.type.s135.colored(c.mutedBright)) }
        }
    }
}

@Composable
private fun ForecastCard(f: ForecastResult) {
    val c = PennyTheme.colors
    PennyCard(Modifier.padding(top = PennyTheme.spacing.s10).fillMaxWidth(), radius = PennyTheme.radii.r16) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s12),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(stringResource(R.string.home_forecast).uppercase(Locale.ROOT), style = PennyTheme.type.label, softWrap = false)
                PennyTag(
                    stringResource(
                        when (f.status) {
                            ForecastStatus.OnTrack -> R.string.home_on_track
                            ForecastStatus.OverBudget -> R.string.home_over_budget
                            ForecastStatus.UnderBudget -> R.string.home_under_budget
                        },
                    ),
                    selected = f.status != ForecastStatus.OnTrack,
                )
            }
            RowDivider(color = c.dividerSoft)
            ForecastRow(stringResource(R.string.home_spent_so_far), rupees(f.spent))
            RowDivider(color = c.dividerSoft)
            ForecastRow(stringResource(R.string.home_projected), rupees(f.projected))
            RowDivider(color = c.dividerSoft)
            ForecastRow(stringResource(R.string.home_budgeted), rupees(f.budgeted), dim = true)
            RowDivider(color = c.dividerSoft)
            ForecastRow(stringResource(R.string.home_variance), (if (f.variance.minor > 0) "+" else "") + rupees(f.variance), bold = true)
        }
    }
}

@Composable
private fun ForecastRow(label: String, value: String, dim: Boolean = false, bold: Boolean = false) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s11).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, style = PennyTheme.type.s13.colored(c.mutedBright))
        val style = PennyTheme.type.s14.colored(if (dim) c.mutedBright else c.ink)
        BasicText(value, style = if (bold) style.medium() else style)
    }
}

@Composable
private fun Insufficient(daysToGo: Int) {
    val c = PennyTheme.colors
    val radius = PennyTheme.radii.r14
    val dashed = c.hairlineStrong
    Row(
        Modifier.padding(top = PennyTheme.spacing.s10).fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    dashed,
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(width = 0.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s13),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        TablerIcon("hourglass-low", size = 17.dp, tint = c.mutedDim)
        BasicText(stringResource(R.string.home_insufficient, daysToGo), style = PennyTheme.type.s12.colored(c.mutedDim).leading(1.45f))
    }
}

@Composable
private fun AtRiskList(rows: List<HomeRisk>, pace: String, onBudget: () -> Unit) {
    val c = PennyTheme.colors
    Column(Modifier.padding(top = PennyTheme.spacing.s22)) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s9),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(stringResource(R.string.home_too_fast).uppercase(Locale.ROOT), style = PennyTheme.type.label, modifier = Modifier.semantics { heading() })
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onBudget), contentAlignment = Alignment.CenterEnd) {
                BasicText(stringResource(R.string.home_all_limits), style = PennyTheme.type.s115.colored(c.mutedBright))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) { rows.forEach { RiskRow(it, pace, onBudget) } }
    }
}

@Composable
private fun RiskRow(row: HomeRisk, pace: String, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val f = row.figures
    val spentOf = stringResource(R.string.home_spent_of, rupees(f.spent), rupees(f.effective))
    val over = f.overBy
    val days = f.daysToBreach
    val note = when {
        over != null -> stringResource(R.string.home_over_limit, rupees(over))
        days == null -> stringResource(R.string.home_nothing_spent)
        else -> pluralStringResource(R.plurals.home_days_to_breach, days, days)
    }
    val paceNote = stringResource(R.string.home_used_pace, f.spentPct.label, pace)
    PennyCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}
                .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
                TokenIcon(row.icon, size = 17.dp)
                BasicText(row.name, style = PennyTheme.type.s135.medium(), modifier = Modifier.weight(1f), maxLines = 1)
                BasicText(spentOf, style = PennyTheme.type.s125.colored(c.mutedBright))
            }
            PaceProgressBar(
                fillTenths = f.spentPct.tenths,
                modifier = Modifier.padding(top = PennyTheme.spacing.s7, bottom = PennyTheme.spacing.s5),
                paceTenths = (f.spentPct - f.gap).tenths,
                breach = over != null,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText(note, style = PennyTheme.type.s11.colored(c.mutedDim))
                BasicText(paceNote, style = PennyTheme.type.s11.colored(c.mutedDim))
            }
        }
    }
}

/** S-HO-14: the daily-nudge sheet ships as a read-only preview in Phase 1. */
@Composable
private fun NotificationSheet(m: HomeModel, reminder: Reminder, actions: HomeActions) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onCloseSheet) {
        Column(Modifier.padding(bottom = PennyTheme.spacing.s26)) {
            Row(
                Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s20, end = PennyTheme.spacing.s20, bottom = PennyTheme.spacing.s12),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(stringResource(R.string.notif_title), style = PennyTheme.type.s15.medium(), modifier = Modifier.semantics { heading() })
                BasicText(stringResource(R.string.notif_one_a_day).uppercase(Locale.ROOT), style = PennyTheme.type.tag.colored(c.mutedDim))
            }
            RowDivider(color = c.dividerSoft)
            Column(
                Modifier.padding(start = PennyTheme.spacing.s20, end = PennyTheme.spacing.s20, top = PennyTheme.spacing.s14),
                verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
            ) {
                val shape = RoundedCornerShape(PennyTheme.radii.r13)
                Row(
                    Modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape).padding(PennyTheme.spacing.s13),
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
                ) {
                    TablerIcon("flame", size = 18.dp, tint = c.ink)
                    Column(Modifier.weight(1f)) {
                        BasicText(stringResource(R.string.notif_reminder), style = PennyTheme.type.s13.medium())
                        BasicText(
                            reminder.time?.let { stringResource(R.string.notif_time, it) } ?: stringResource(R.string.notif_time_unset),
                            style = PennyTheme.type.s105.colored(c.mutedDim),
                        )
                        BasicText(
                            if (m.streak.loggedToday) stringResource(R.string.notif_logged) else stringResource(R.string.notif_not_logged, m.streak.current),
                            style = PennyTheme.type.s115.colored(c.muted).leading(1.5f),
                            modifier = Modifier.padding(top = PennyTheme.spacing.s5),
                        )
                    }
                }
                if (!reminder.intention.isNullOrBlank()) {
                    Column(
                        Modifier.fillMaxWidth().pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
                    ) {
                        BasicText(stringResource(R.string.notif_intention).uppercase(Locale.ROOT), style = PennyTheme.type.label)
                        BasicText(reminder.intention.orEmpty(), style = PennyTheme.type.s12, modifier = Modifier.padding(top = PennyTheme.spacing.s6))
                    }
                }
                BasicText(
                    stringResource(
                        if (m.streak.missedYesterday) R.string.notif_streak_freeze else R.string.notif_streak,
                        m.streak.current,
                        m.streak.longest,
                    ),
                    style = PennyTheme.type.s11.colored(c.mutedDim),
                )
                val rowShape = RoundedCornerShape(PennyTheme.radii.r11)
                Row(
                    Modifier.fillMaxWidth().heightIn(
                        min = 48.dp,
                    ).pennyBorder(c.hairlineStrong, rowShape).clickable(role = Role.Button, onClick = actions.onSettings)
                        .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
                ) {
                    TablerIcon("settings", size = 16.dp)
                    BasicText(stringResource(R.string.notif_change), style = PennyTheme.type.s13, modifier = Modifier.weight(1f))
                    TablerIcon("chevron-right", size = 15.dp, tint = c.mutedDim)
                }
                InkButton(stringResource(R.string.notif_log_now), { actions.onLog(null) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun MenuSheet(actions: HomeActions) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onCloseSheet) {
        Column(Modifier.padding(bottom = PennyTheme.spacing.s26)) {
            MenuRow("category", stringResource(R.string.menu_categories), actions.onCategories)
            MenuRow("settings", stringResource(R.string.menu_settings), actions.onSettings)
            MenuRow("wallet", stringResource(R.string.menu_accounts), actions.onAccounts)
            RowDivider(color = c.dividerSoft)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s20, vertical = PennyTheme.spacing.s14),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
            ) {
                TablerIcon("repeat", size = 18.dp, tint = c.mutedDim)
                BasicText(stringResource(R.string.menu_recurring), style = PennyTheme.type.s14.colored(c.mutedDim), modifier = Modifier.weight(1f))
                BasicText(stringResource(R.string.menu_phase2).uppercase(Locale.ROOT), style = PennyTheme.type.label)
            }
        }
    }
}

@Composable
private fun MenuRow(glyph: String, label: String, onClick: () -> Unit) {
    val c = PennyTheme.colors
    RowDivider(color = c.dividerSoft)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s20, vertical = PennyTheme.spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
    ) {
        TablerIcon(glyph, size = 18.dp)
        BasicText(label, style = PennyTheme.type.s14, modifier = Modifier.weight(1f))
        TablerIcon("chevron-right", size = 15.dp, tint = c.mutedDim)
    }
}
