package app.pennypulse.feature.home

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.data.budget.HomeData
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.PaceProgressBar
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyLogo
import app.pennypulse.core.ui.components.PennySheet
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
import app.pennypulse.core.ui.theme.tightLine
import app.pennypulse.domain.budget.AtRiskRow
import app.pennypulse.domain.budget.ForecastResult
import app.pennypulse.domain.budget.ForecastStatus
import app.pennypulse.domain.budget.HomeModel
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.MoneyFormatter
import java.util.Locale

class HomeActions(
    val onSetBudget: () -> Unit = {},
    val onLog: () -> Unit = {},
    val onLogYesterday: () -> Unit = {},
    val onBudget: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onCategories: () -> Unit = {},
    val onAccounts: () -> Unit = {},
    val onOpenSheet: (HomeSheet) -> Unit = {},
    val onCloseSheet: () -> Unit = {},
)

@Composable
fun HomeRoute(actions: HomeActions, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // S-NF-1: "cold start to interactive Home" is measured from this signal (logcat "Fully drawn ... +Nms").
    val activity = LocalContext.current.findActivity()
    LaunchedEffect(state.data != null) { if (state.data != null) activity?.reportFullyDrawn() }
    HomeContent(
        state,
        HomeActions(
            actions.onSetBudget, actions.onLog, actions.onLogYesterday, actions.onBudget, actions.onSettings, actions.onCategories, actions.onAccounts,
            viewModel::open, viewModel::close,
        ),
    )
}

@Composable
fun HomeContent(state: HomeUiState, actions: HomeActions) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            val data = state.data
            CapFontScale { Header(data, actions) }
            val model = data?.model
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(start = PennyTheme.spacing.screen, end = PennyTheme.spacing.screen, bottom = PennyTheme.spacing.s20),
            ) {
                when {
                    data == null -> Unit
                    model == null || model.state == HomeState.NoBudget -> NoBudget(actions.onSetBudget)
                    else -> Body(model, actions)
                }
            }
        }
        when (state.sheet) {
            HomeSheet.Bell -> state.data?.let { BellSheet(it, actions) }
            HomeSheet.Menu -> MenuSheet(actions)
            null -> Unit
        }
    }
}

@Composable
private fun Header(data: HomeData?, actions: HomeActions) {
    val c = PennyTheme.colors
    val model = data?.model
    Row(
        Modifier.fillMaxWidth().padding(
            horizontal = PennyTheme.spacing.screen,
        ).padding(top = PennyTheme.spacing.s10, bottom = PennyTheme.spacing.s12).height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyLogo(size = 22.dp)
            BasicText(stringResource(R.string.home_app_name), style = PennyTheme.type.s15.semibold())
            if (model != null) BasicText(DateLabels.range(model.span.startsOn, model.span.endsOn), style = PennyTheme.type.s11.colored(c.mutedDim))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
            val streak = model?.streak
            if (streak != null && streak.current > 0) StreakChip(streak.current)
            HeaderButton("bell", stringResource(R.string.home_bell), dot = data?.loggedToday == false) { actions.onOpenSheet(HomeSheet.Bell) }
            HeaderButton("dots-vertical", stringResource(R.string.home_menu)) { actions.onOpenSheet(HomeSheet.Menu) }
        }
    }
}

@Composable
private fun StreakChip(days: Int) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.pill)
    val description = stringResource(R.string.home_streak_chip, days)
    Row(
        Modifier.pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s9, vertical = PennyTheme.spacing.s5).semantics {
            contentDescription =
                description
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4),
    ) {
        TablerIcon("flame", size = 13.dp)
        BasicText(days.toString(), style = PennyTheme.type.s12.colored(c.mutedBright))
    }
}

@Composable
private fun HeaderButton(glyph: String, description: String, dot: Boolean = false, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Box(Modifier.requiredSize(48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(32.dp).pennyBorder(c.hairline, shape), contentAlignment = Alignment.Center) {
            TablerIcon(glyph, size = 16.dp, contentDescription = description)
            if (dot) {
                Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 7.dp).size(5.dp).background(c.ink, RoundedCornerShape(PennyTheme.radii.pill)))
            }
        }
    }
}

@Composable
private fun NoBudget(onSet: () -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 80.dp, start = 8.dp, end = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14),
    ) {
        IconTile(glyph = "target-arrow", size = 52.dp, radius = PennyTheme.radii.r16, glyphSize = 22.dp, background = c.surface)
        BasicText(stringResource(R.string.home_no_budget_title), style = PennyTheme.type.s17.medium())
        BasicText(
            stringResource(R.string.home_no_budget_body),
            style = PennyTheme.type.s13.colored(c.mutedDim).leading(1.5f).copy(textAlign = TextAlign.Center),
        )
        PennyButton(stringResource(R.string.home_no_budget_action), onSet)
    }
}

@Composable
private fun Body(model: HomeModel, actions: HomeActions) {
    Hero(model)
    PeriodCard(model)
    when (model.state) {
        HomeState.NoTransactions -> NoTransactions()
        else -> {
            model.nudge?.let { nudge ->
                Nudge(nudge.streakDays, nudge.freezeAvailable, actions.onLog)
                if (nudge.freezeAvailable) CatchUp(actions.onLogYesterday)
            }
            if (model.state == HomeState.Ready) model.forecast?.let { Forecast(it) }
            if (model.state == HomeState.InsufficientData) model.forecast?.let { Insufficient(it.daysUntilReady) }
            if (model.atRisk.isNotEmpty()) AtRisk(model, actions.onBudget)
        }
    }
}

@Composable
private fun Hero(model: HomeModel) {
    val c = PennyTheme.colors
    val safe = requireNotNull(model.safe)
    val safeDescription = stringResource(R.string.home_safe_desc, MoneyFormatter.formatRounded(safe.displayed))
    Column(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s18)) {
        BasicText(stringResource(R.string.home_safe_label).uppercase(Locale.ROOT), style = PennyTheme.type.label)
        BasicText(
            MoneyFormatter.formatRounded(safe.displayed),
            style = PennyTheme.type.s52.medium(),
            modifier = Modifier.padding(top = PennyTheme.spacing.s6).tightLine(PennyTheme.type.s52, 1.05f).semantics { contentDescription = safeDescription },
        )
        Row(Modifier.padding(top = PennyTheme.spacing.s7), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            BasicText(stringResource(R.string.home_baseline, MoneyFormatter.formatRounded(safe.baseline)), style = PennyTheme.type.s12.colored(c.mutedBright))
            BasicText("·", style = PennyTheme.type.s12.colored(c.dot))
            val ahead = safe.ahead
            BasicText(
                if (model.behindPace) {
                    stringResource(R.string.home_behind, MoneyFormatter.formatRounded(ahead.abs()))
                } else {
                    stringResource(R.string.home_ahead, MoneyFormatter.formatRounded(ahead))
                },
                style = PennyTheme.type.s12.colored(c.mutedBright),
            )
        }
        if (safe.capApplied) {
            Row(
                Modifier.padding(top = PennyTheme.spacing.s9),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
            ) {
                TablerIcon("shield-check", size = 13.dp, tint = c.mutedDim)
                BasicText(
                    stringResource(R.string.home_capped, MoneyFormatter.formatRounded(safe.uncapped - safe.displayed)),
                    style = PennyTheme.type.s115.colored(c.mutedDim),
                )
            }
        }
    }
}

@Composable
private fun PeriodCard(model: HomeModel) {
    val c = PennyTheme.colors
    val safe = requireNotNull(model.safe)
    PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r16) {
        Column(Modifier.padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s13)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
                BasicText(
                    stringResource(R.string.home_day_of, model.clock.elapsed, model.clock.daysInPeriod, model.clock.remaining),
                    style = PennyTheme.type.s12.colored(c.mutedBright),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    stringResource(R.string.home_flexible_left, MoneyFormatter.formatRounded(safe.flexibleRemaining)),
                    style = PennyTheme.type.s12.colored(c.mutedBright).copy(textAlign = TextAlign.End),
                    modifier = Modifier.weight(1f),
                )
            }
            PaceProgressBar(
                (model.clock.completed * 1000L / model.clock.daysInPeriod).toInt(),
                Modifier.padding(top = PennyTheme.spacing.s7),
                description = stringResource(R.string.home_period_progress, model.clock.elapsed, model.clock.daysInPeriod),
            )
        }
    }
}

@Composable
private fun Nudge(streakDays: Int, freeze: Boolean, onLog: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Row(
        Modifier.padding(top = PennyTheme.spacing.s10).fillMaxWidth().pennyBorder(c.hairlineStrong, shape).clickable(role = Role.Button, onClick = onLog)
            .heightIn(min = 48.dp).padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s13),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        TablerIcon("flame", size = 18.dp, tint = c.ink)
        Column(Modifier.weight(1f)) {
            BasicText(stringResource(R.string.home_nudge_title), style = PennyTheme.type.s135.medium())
            BasicText(
                when {
                    streakDays == 0 -> stringResource(R.string.home_nudge_no_streak)
                    freeze -> stringResource(R.string.home_nudge_freeze, streakDays)
                    else -> stringResource(R.string.home_nudge_streak, streakDays)
                },
                style = PennyTheme.type.s115.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
        }
        TablerIcon("chevron-right", size = 16.dp, tint = c.mutedDim)
    }
}

/** S-HO-12: after exactly one missed day, offer the catch-up (a freeze already protected the streak). */
@Composable
private fun CatchUp(onLogYesterday: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Column(
        Modifier.padding(top = PennyTheme.spacing.s10).fillMaxWidth().pennyBorder(c.hairline, shape).padding(PennyTheme.spacing.s14),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
    ) {
        BasicText(stringResource(R.string.home_catch_up_title), style = PennyTheme.type.s135.medium())
        BasicText(stringResource(R.string.home_catch_up_body), style = PennyTheme.type.s115.colored(c.mutedDim).leading(1.45f))
        PennyButton(stringResource(R.string.home_catch_up_action), onLogYesterday, Modifier.padding(top = PennyTheme.spacing.s4))
    }
}

@Composable
private fun NoTransactions() {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Row(
        Modifier.padding(
            top = PennyTheme.spacing.s10,
        ).fillMaxWidth().pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s13),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        TablerIcon("pencil-plus", size = 18.dp)
        Column(Modifier.weight(1f)) {
            BasicText(stringResource(R.string.home_no_txn_title), style = PennyTheme.type.s135.medium())
            BasicText(
                stringResource(R.string.home_no_txn_body),
                style = PennyTheme.type.s115.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
        }
    }
}

@Composable
private fun Forecast(f: ForecastResult) {
    val c = PennyTheme.colors
    PennyCard(Modifier.padding(top = PennyTheme.spacing.s10).fillMaxWidth(), radius = PennyTheme.radii.r16) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s12),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(stringResource(R.string.home_forecast).uppercase(Locale.ROOT), style = PennyTheme.type.label, modifier = Modifier.weight(1f))
                app.pennypulse.core.ui.components.PennyTag(
                    stringResource(
                        when (f.status) {
                            ForecastStatus.OnTrack -> R.string.forecast_on_track
                            ForecastStatus.OverBudget -> R.string.forecast_over_budget
                            ForecastStatus.UnderBudget -> R.string.forecast_under_budget
                        },
                    ),
                    selected = f.status == ForecastStatus.OnTrack,
                )
            }
            RowDivider(color = c.dividerSoft)
            ForecastRow(stringResource(R.string.home_forecast_spent), MoneyFormatter.formatRounded(f.spent))
            ForecastRow(stringResource(R.string.home_forecast_projected), MoneyFormatter.formatRounded(f.projected))
            ForecastRow(stringResource(R.string.home_forecast_budgeted), MoneyFormatter.formatRounded(f.budgeted), muted = true)
            val v = f.variance
            ForecastRow(stringResource(R.string.home_forecast_variance), (if (v.minor > 0) "+" else "") + MoneyFormatter.formatRounded(v), bold = true)
        }
    }
}

@Composable
private fun ForecastRow(label: String, value: String, muted: Boolean = false, bold: Boolean = false) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s11),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, style = PennyTheme.type.s13.colored(c.mutedBright))
        BasicText(value, style = (if (bold) PennyTheme.type.s14.medium() else PennyTheme.type.s14).colored(if (muted) c.mutedBright else c.ink))
    }
}

@Composable
private fun Insufficient(daysLeft: Int) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Row(
        Modifier.padding(
            top = PennyTheme.spacing.s10,
        ).fillMaxWidth().pennyBorder(c.hairlineDashed, shape).padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s13),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        TablerIcon("hourglass-low", size = 17.dp, tint = c.mutedDim)
        BasicText(
            stringResource(R.string.home_insufficient, daysLeft),
            style = PennyTheme.type.s12.colored(c.mutedDim).leading(1.45f),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AtRisk(model: HomeModel, onBudget: () -> Unit) {
    val c = PennyTheme.colors
    Column(Modifier.padding(top = PennyTheme.spacing.s22)) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s9),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(stringResource(R.string.home_risk_title).uppercase(Locale.ROOT), style = PennyTheme.type.label)
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clickable(role = Role.Button, onClick = onBudget), contentAlignment = Alignment.CenterEnd) {
                BasicText(stringResource(R.string.home_risk_all), style = PennyTheme.type.s115.colored(c.mutedBright))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            model.atRisk.forEach { RiskRow(it, model.clock.pace.tenths, onBudget) }
        }
    }
}

@Composable
private fun RiskRow(row: AtRiskRow, paceTenths: Int, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val r = row.risk
    val over = r.overBy != null
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
                TokenIcon(row.limit.icon, size = 17.dp)
                BasicText(row.limit.name, style = PennyTheme.type.s135.medium(), modifier = Modifier.weight(1f))
                BasicText(
                    stringResource(R.string.home_risk_of, MoneyFormatter.formatRounded(r.spent), MoneyFormatter.formatRounded(r.effective)),
                    style = PennyTheme.type.s125.colored(c.mutedBright),
                )
            }
            PaceProgressBar(
                r.spentPct.tenths,
                Modifier.padding(vertical = PennyTheme.spacing.s7),
                paceTenths = paceTenths,
                breach = over,
                description = stringResource(R.string.home_risk_desc, row.limit.name, r.spentPct.label),
            )
            BasicText(
                listOf(
                    when {
                        r.overBy != null -> stringResource(R.string.home_risk_over, MoneyFormatter.formatRounded(r.overBy!!))
                        r.daysToBreach == null -> stringResource(R.string.home_risk_none)
                        r.daysToBreach == 1 -> stringResource(R.string.home_risk_day)
                        else -> stringResource(R.string.home_risk_days, r.daysToBreach!!)
                    },
                    stringResource(R.string.home_risk_used, r.spentPct.label, paceLabel(paceTenths)),
                ).joinToString(" · "),
                style = PennyTheme.type.s11.colored(c.mutedDim),
            )
        }
    }
}

private fun paceLabel(paceTenths: Int): String = "${paceTenths / 10}.${paceTenths % 10}"

/** S-HO-14: a read-only preview of the one daily nudge (Phase 2 owns the real thing). */
@Composable
fun BellSheet(data: HomeData, actions: HomeActions) {
    val c = PennyTheme.colors
    val r = data.reminder
    PennySheet(onDismiss = actions.onCloseSheet) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = PennyTheme.spacing.s12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(stringResource(R.string.notif_title), style = PennyTheme.type.s15.medium())
            BasicText(stringResource(R.string.notif_one_a_day).uppercase(Locale.ROOT), style = PennyTheme.type.label)
        }
        RowDivider(color = c.dividerSoft)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s26),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
        ) {
            PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r13) {
                Column(Modifier.padding(PennyTheme.spacing.s13)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11)) {
                        TablerIcon("flame", size = 18.dp, tint = c.ink)
                        Column {
                            BasicText(stringResource(R.string.notif_reminder), style = PennyTheme.type.s13.medium())
                            BasicText(
                                r.timeLocal?.let { stringResource(R.string.notif_time, it) } ?: stringResource(R.string.notif_no_time),
                                style = PennyTheme.type.s105.colored(c.mutedDim),
                            )
                        }
                    }
                    BasicText(
                        if (data.loggedToday) stringResource(R.string.notif_body_logged) else stringResource(R.string.notif_body, r.streakDays),
                        style = PennyTheme.type.s115.colored(c.muted).leading(1.5f),
                        modifier = Modifier.padding(top = PennyTheme.spacing.s5),
                    )
                }
            }
            val shape = RoundedCornerShape(PennyTheme.radii.r13)
            Column(Modifier.fillMaxWidth().pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12)) {
                BasicText(stringResource(R.string.notif_intention).uppercase(Locale.ROOT), style = PennyTheme.type.label)
                BasicText(
                    r.intention ?: stringResource(R.string.notif_no_intention),
                    style = PennyTheme.type.s12,
                    modifier = Modifier.padding(top = PennyTheme.spacing.s6),
                )
            }
            BasicText(
                stringResource(R.string.notif_streak, r.streakDays, r.longest) +
                    if (r.freezeCoveredYesterday) stringResource(R.string.notif_streak_freeze) else "",
                style = PennyTheme.type.s11.colored(c.mutedDim),
            )
            SheetRow("settings", stringResource(R.string.notif_settings), actions.onSettings)
            PennyButton(stringResource(R.string.notif_log_now), actions.onLog, Modifier.fillMaxWidth())
        }
    }
}

/** The comp's ⋮ menu: Categories, Settings, Accounts, and Recurring shown as Phase 2 and not tappable. */
@Composable
fun MenuSheet(actions: HomeActions) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onCloseSheet) {
        Column(Modifier.padding(bottom = PennyTheme.spacing.s26)) {
            MenuRow("category", stringResource(R.string.menu_categories), actions.onCategories)
            MenuRow("settings", stringResource(R.string.menu_settings), actions.onSettings)
            MenuRow("wallet", stringResource(R.string.menu_accounts), actions.onAccounts)
            RowDivider(color = c.dividerSoft)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = PennyTheme.spacing.s14),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
            ) {
                TablerIcon("repeat", size = 18.dp, tint = c.mutedDim)
                BasicText(stringResource(R.string.menu_recurring), style = PennyTheme.type.s14.colored(c.mutedDim), modifier = Modifier.weight(1f))
                BasicText(stringResource(R.string.menu_phase_two).uppercase(Locale.ROOT), style = PennyTheme.type.label)
            }
        }
    }
}

@Composable
private fun MenuRow(glyph: String, label: String, onClick: () -> Unit) {
    val c = PennyTheme.colors
    RowDivider(color = c.dividerSoft)
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 48.dp,
        ).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = PennyTheme.spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
    ) {
        TablerIcon(glyph, size = 18.dp)
        BasicText(label, style = PennyTheme.type.s14, modifier = Modifier.weight(1f))
        TablerIcon("chevron-right", size = 15.dp, tint = c.mutedDim)
    }
}

@Composable
private fun SheetRow(glyph: String, label: String, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Row(
        Modifier.fillMaxWidth().pennyBorder(c.hairlineStrong, shape).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp)
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        TablerIcon(glyph, size = 16.dp)
        BasicText(label, style = PennyTheme.type.s13, modifier = Modifier.weight(1f))
        TablerIcon("chevron-right", size = 15.dp, tint = c.mutedDim)
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
