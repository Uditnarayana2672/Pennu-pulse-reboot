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
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.DashedRow
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PaceProgressBar
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyHeaderBar
import app.pennypulse.core.ui.components.PennyMark
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.ToastAction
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
import app.pennypulse.core.ui.theme.tightLine
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.HomeModel
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.budget.HomeView
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.note.NoteQuestionKind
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
    /** Ask Penny (step 5): the chat, from the menu until the CFO dock arrives. */
    val onAskPenny: () -> Unit = {},
    /** A picker's "New category" / "Add an account": the shell's dialogs; what they create comes back through [HomeRoute]. */
    val onNewCategory: (CategoryKind) -> Unit = {},
    val onNewAccount: () -> Unit = {},
    /** The "To review" card: Records, showing what waits. */
    val onReview: () -> Unit = {},
)

@Composable
fun HomeRoute(
    actions: HomeActions,
    createdCategory: String? = null,
    createdAccount: String? = null,
    onCreatedHandled: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // S-NF-1: "cold start to interactive Home" is measured from this signal (logcat "Fully drawn ... +Nms").
    val activity = LocalContext.current.findActivity()
    LaunchedEffect(state.data != null) { if (state.data != null) activity?.reportFullyDrawn() }
    LaunchedEffect(createdCategory, createdAccount) {
        createdCategory?.let(viewModel::categoryCreated)
        createdAccount?.let(viewModel::accountCreated)
        if (createdCategory != null || createdAccount != null) onCreatedHandled()
    }
    HomeEffects(viewModel)
    // The note is logged on the way out as well, without waiting for the typing pause.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.note.leave() }
    val note = viewModel.note
    HomeContent(
        state,
        HomeActions(
            actions.onSetBudget, actions.onLog, actions.onLogYesterday, actions.onBudget, actions.onSettings, actions.onCategories, actions.onAccounts,
            viewModel::open, viewModel::close, actions.onAskPenny, onReview = actions.onReview,
        ),
        LogActions(
            onNote = note::setText, onMode = viewModel::setMode, onMic = viewModel::onMic,
            onMicPermission = viewModel::micPermission, onDownloadText = viewModel::downloadText, onDownloadVoice = viewModel::downloadVoice,
            onTextOnMobileData = viewModel::downloadTextOnMobileData,
            onAdd = actions.onLog, onSignIn = actions.onSettings, onNoticeLog = note::setNoticeLog, onNoticeAccept = note::acceptNotice,
            onNoticeDecline = note::declineNotice, onChooseDay = note::chooseDay, onDay = note::show, onAsk = note::ask,
            onAnswer = note::answer, onRewrite = note::rewrite,
            onNewForQuestion = { q ->
                viewModel.newForQuestion(q)
                if (q.question.kind == NoteQuestionKind.ACCOUNT) {
                    actions.onNewAccount()
                } else {
                    actions.onNewCategory(if (q.question.mode == AddMode.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE)
                }
            },
            onReview = viewModel::openReview, onCloseReview = viewModel::closeReview, onConfirmReview = viewModel::confirmReview,
            onPicker = viewModel::openPicker, onDescription = viewModel::setDescription,
            onAmount = viewModel::setAmount, onCategory = viewModel::pickCategory,
            onAccount = viewModel::pickAccount, onWhen = viewModel::pickWhen, onDelete = viewModel::delete,
            onNewCategory = { p ->
                viewModel.newFrom(p)
                actions.onNewCategory(p.kind)
            },
            onNewAccount = { p ->
                viewModel.newFrom(p)
                actions.onNewAccount()
            },
        ),
    )
}

/** What was erased, with Undo, and a save that failed. */
@Composable
private fun HomeEffects(viewModel: HomeViewModel) {
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is HomeEffect.Erased -> toast.show(
                    res.getQuantityString(R.plurals.note_removed, e.count, e.count),
                    e.lines.joinToString(", "),
                    action = ToastAction(res.getString(R.string.note_undo)) { viewModel.note.restore(e.day, e.lines) },
                )
                HomeEffect.NoteFailed, is HomeEffect.Failed -> toast.show(res.getString(R.string.note_failed))
            }
        }
    }
}

@Composable
fun HomeContent(state: HomeUiState, actions: HomeActions, log: LogActions = LogActions(onAdd = actions.onLog)) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            val data = state.data
            CapFontScale { Header(data, actions) }
            val model = data?.model
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(PennyTheme.spacing.s14),
                verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
            ) {
                when {
                    data == null -> Unit
                    model == null || model.state == HomeState.NoBudget -> {
                        NoBudget(actions.onSetBudget)
                        Log(state, actions, log)
                    }
                    else -> Body(model, state, actions, log)
                }
                // Room under the last card for Penny's buddy in the corner.
                Box(Modifier.height(BUDDY_ROOM))
            }
        }
        if (state.note.choosingDay) DayDialog(state.note, log)
        val review = state.review
        if (review != null) {
            ReviewDialog(state, review, log)
        } else {
            state.note.open?.let { QuestionDialog(state, it, log) }
        }
        HomePickers(state, log)
        when (state.sheet) {
            HomeSheet.Bell -> state.data?.let { BellSheet(it, actions) }
            HomeSheet.Menu -> MenuSheet(actions)
            null -> Unit
        }
    }
}

/** Charan's home: what waits to be reviewed, the day's note, and "+" for an entry by hand. */
@Composable
private fun Log(state: HomeUiState, actions: HomeActions, log: LogActions) {
    if (state.toReview > 0) ToReview(state.toReview, actions.onReview)
    NoteBox(state.note, state.time, log)
    // Without a way to read notes, the "+" moves to the corner where the buddy was.
    if (!state.note.locked) DashedRow(stringResource(R.string.add_entry), log.onAdd)
    if (state.today.isNotEmpty()) {
        PennyButton(stringResource(R.string.review_day), log.onReview, Modifier.fillMaxWidth(), style = ButtonStyle.Outline, size = ButtonSize.Compact)
    }
}

@Composable
private fun ToReview(count: Int, onOpen: () -> Unit) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(PennyTheme.spacing.s14),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
        ) {
            TablerIcon("alert-triangle", size = 16.dp, tint = c.warn)
            BasicText(stringResource(R.string.to_review), style = PennyTheme.type.s125.medium(), modifier = Modifier.weight(1f))
            BasicText(count.toString(), style = PennyTheme.type.s125.colored(c.muted))
            TablerIcon("chevron-right", size = 14.dp, tint = c.muted)
        }
    }
}

private val BUDDY_ROOM = 72.dp

@Composable
private fun Header(data: HomeView?, actions: HomeActions) {
    val c = PennyTheme.colors
    val model = data?.model
    PennyHeaderBar {
        Column {
            BasicText(
                stringResource(R.string.home_app_name),
                style = PennyTheme.type.s17.medium().heading(PennyTheme.type.headingFamily).copy(letterSpacing = (-0.01).em),
            )
            if (model != null) {
                BasicText(
                    DateLabels.range(model.span.startsOn, model.span.endsOn),
                    style = PennyTheme.type.s10.colored(c.muted),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s1),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
            val streak = model?.streak
            if (streak != null && streak.current > 0) StreakChip(streak.current)
            HeaderButton("bell", stringResource(R.string.home_bell), dot = data?.loggedToday == false) { actions.onOpenSheet(HomeSheet.Bell) }
            HeaderButton("settings", stringResource(R.string.menu_settings), Modifier.tourTarget(TourStep.SETTINGS), onClick = actions.onSettings)
            HeaderButton("dots-vertical", stringResource(R.string.home_menu), Modifier.tourTarget(TourStep.MENU)) {
                actions.onOpenSheet(HomeSheet.Menu)
            }
        }
    }
}

@Composable
private fun StreakChip(days: Int) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.pill)
    val description = stringResource(R.string.home_streak_chip, days)
    Row(
        Modifier.pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s9, vertical = PennyTheme.spacing.s5)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4),
    ) {
        TablerIcon("flame", size = 12.dp, tint = c.c2)
        BasicText(days.toString(), style = PennyTheme.type.s115.medium())
    }
}

/** The comp's 38dp icon button (19dp glyph, `muted`), with an optional 6dp `c2` dot; the touch target is 48dp. */
@Composable
private fun HeaderButton(glyph: String, description: String, modifier: Modifier = Modifier, dot: Boolean = false, onClick: () -> Unit) {
    val c = PennyTheme.colors
    Box(modifier.size(38.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            TablerIcon(glyph, size = 19.dp, tint = c.muted, contentDescription = description)
        }
        if (dot) {
            Box(
                Modifier.align(
                    Alignment.TopEnd,
                ).padding(top = PennyTheme.spacing.s8, end = PennyTheme.spacing.s9).size(6.dp).background(c.c2, RoundedCornerShape(PennyTheme.radii.pill)),
            )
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
private fun Body(model: HomeModel, state: HomeUiState, actions: HomeActions, log: LogActions) {
    Hero(model)
    Log(state, actions, log)
    if (model.state != HomeState.NoTransactions) {
        // The streak nudge is the note box now; the one-day catch-up stays (S-HO-12).
        model.nudge?.takeIf { it.freezeAvailable }?.let { CatchUp(actions.onLogYesterday) }
        // The month-end forecast and "Moving too fast" live on Analysis (Udit, 22 Dec 2026).
    }
}

@Composable
private fun Hero(model: HomeModel) {
    val c = PennyTheme.colors
    val safe = requireNotNull(model.safe)
    val safeDescription = stringResource(R.string.home_safe_desc, MoneyFormatter.formatRounded(safe.displayed))
    PennyCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(start = PennyTheme.spacing.s16, end = PennyTheme.spacing.s16, top = PennyTheme.spacing.s18, bottom = PennyTheme.spacing.s15),
        ) {
            BasicText(
                stringResource(R.string.home_safe_label).uppercase(Locale.ROOT),
                style = PennyTheme.type.s105.copy(letterSpacing = LABEL_TRACKING.em).colored(c.muted),
            )
            BasicText(
                MoneyFormatter.formatRounded(safe.displayed),
                style = PennyTheme.type.s42.medium().copy(letterSpacing = HERO_TRACKING.em),
                modifier = Modifier.padding(top = PennyTheme.spacing.s7).tightLine(PennyTheme.type.s42, 1f).semantics { contentDescription = safeDescription },
            )
            if (!safe.spentToday.isZero) {
                val over = safe.leftToday.isNegative
                BasicText(
                    stringResource(
                        if (over) R.string.home_spent_today_over else R.string.home_spent_today,
                        MoneyFormatter.formatRounded(safe.spentToday),
                        MoneyFormatter.formatRounded(safe.displayed),
                        MoneyFormatter.formatRounded(safe.leftToday.abs()),
                    ),
                    style = PennyTheme.type.s115.colored(if (over) c.neg else c.muted),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s9),
                )
            }
            Row(
                Modifier.padding(top = PennyTheme.spacing.s9),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7),
            ) {
                BasicText(stringResource(R.string.home_baseline, MoneyFormatter.formatRounded(safe.baseline)), style = PennyTheme.type.s115.colored(c.muted))
                BasicText("·", style = PennyTheme.type.s115.colored(c.mutedDim))
                val ahead = safe.ahead
                if (model.behindPace) {
                    BasicText(stringResource(R.string.home_behind, MoneyFormatter.formatRounded(ahead.abs())), style = PennyTheme.type.s115.colored(c.neg))
                } else {
                    BasicText(stringResource(R.string.home_ahead, MoneyFormatter.formatRounded(ahead)), style = PennyTheme.type.s115.colored(c.pos))
                }
            }
            if (safe.capApplied) {
                val shape = RoundedCornerShape(PennyTheme.radii.r9)
                Row(
                    Modifier.padding(top = PennyTheme.spacing.s11).fillMaxWidth().background(c.track, shape)
                        .padding(horizontal = PennyTheme.spacing.s10, vertical = PennyTheme.spacing.s8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7),
                ) {
                    TablerIcon("shield-check", size = 13.dp, tint = c.muted)
                    BasicText(
                        stringResource(R.string.home_capped, MoneyFormatter.formatRounded(safe.uncapped - safe.displayed)),
                        style = PennyTheme.type.s105.colored(c.muted),
                    )
                }
            }
            Column(Modifier.padding(top = PennyTheme.spacing.s14)) {
                Row(Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s6), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
                    BasicText(
                        stringResource(R.string.home_day_of, model.clock.elapsed, model.clock.daysInPeriod, model.clock.remaining),
                        style = PennyTheme.type.s105.colored(c.muted),
                        modifier = Modifier.weight(1f),
                    )
                    BasicText(
                        stringResource(R.string.home_flexible_left, MoneyFormatter.formatRounded(safe.flexibleRemaining)),
                        style = PennyTheme.type.s105.colored(c.muted).copy(textAlign = TextAlign.End),
                        modifier = Modifier.weight(1f),
                    )
                }
                PaceProgressBar(
                    (model.clock.completed * 1000L / model.clock.daysInPeriod).toInt(),
                    height = 5.dp,
                    description = stringResource(R.string.home_period_progress, model.clock.elapsed, model.clock.daysInPeriod),
                )
            }
        }
    }
}

private const val LABEL_TRACKING = 0.08f
private const val HERO_TRACKING = -0.025f

@Composable
private fun CatchUp(onLogYesterday: () -> Unit) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
            BasicText(stringResource(R.string.home_catch_up_title), style = PennyTheme.type.s125.medium())
            BasicText(stringResource(R.string.home_catch_up_body), style = PennyTheme.type.s105.colored(c.muted).leading(1.45f))
            PennyButton(stringResource(R.string.home_catch_up_action), onLogYesterday, Modifier.padding(top = PennyTheme.spacing.s4))
        }
    }
}

/** S-HO-14: a read-only preview of the one daily nudge (Phase 2 owns the real thing). */
@Composable
fun BellSheet(data: HomeView, actions: HomeActions) {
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

/** The ⋮ menu: Ask Penny, Categories and Accounts, and Recurring shown as Phase 2 and not tappable. Settings has its own header button. */
@Composable
fun MenuSheet(actions: HomeActions) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onCloseSheet) {
        Column(Modifier.padding(bottom = PennyTheme.spacing.s26)) {
            MenuRow(null, stringResource(R.string.menu_ask_penny)) {
                // The chat opens over Home; close the menu so it is not waiting underneath when the chat closes.
                actions.onCloseSheet()
                actions.onAskPenny()
            }
            MenuRow("category", stringResource(R.string.menu_categories), actions.onCategories)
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

/** [glyph] null is Penny. */
@Composable
private fun MenuRow(glyph: String?, label: String, onClick: () -> Unit) {
    val c = PennyTheme.colors
    RowDivider(color = c.dividerSoft)
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 48.dp,
        ).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = PennyTheme.spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
    ) {
        if (glyph == null) PennyMark(18.dp, still = true) else TablerIcon(glyph, size = 18.dp)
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
