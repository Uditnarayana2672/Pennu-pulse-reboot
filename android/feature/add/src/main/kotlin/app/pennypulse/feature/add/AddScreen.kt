package app.pennypulse.feature.add

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.DashedRow
import app.pennypulse.core.ui.components.DialogHeader
import app.pennypulse.core.ui.components.EntryTimeLine
import app.pennypulse.core.ui.components.EntryTimeSheet
import app.pennypulse.core.ui.components.ErrorLine
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalLockSafe
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.MicChip
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyDialog
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennySheetScope
import app.pennypulse.core.ui.components.PickRow
import app.pennypulse.core.ui.components.Segmented
import app.pennypulse.core.ui.components.SheetStyle
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.components.fillFlash
import app.pennypulse.core.ui.components.rememberMicPermission
import app.pennypulse.core.ui.components.shake
import app.pennypulse.core.ui.components.timeLineText
import app.pennypulse.core.ui.theme.BorderSpace
import app.pennypulse.core.ui.theme.CapFontScale
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.SelectedBorderWidth
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.core.ui.theme.tightLine
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.behaviour.StoredTime
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionProblem
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.voice.SpeechUi
import app.pennypulse.domain.voice.VoiceEntryUi
import app.pennypulse.rules.InsightKind
import app.pennypulse.rules.PostLogCard
import app.pennypulse.rules.PostLogWhy
import java.time.LocalDate
import java.util.Locale

class AddActions(
    val onClose: () -> Unit = {},
    val onMode: (AddMode) -> Unit = {},
    val onKey: (String) -> Unit = {},
    val onOpenSheet: (AddSheet?) -> Unit = {},
    val onCategory: (String) -> Unit = {},
    val onAccount: (AddSheet, String?) -> Unit = { _, _ -> },
    val onSwap: () -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onNewCategory: (AddMode) -> Unit = {},
    val onNewAccount: (AddSheet) -> Unit = {},
    val onSave: () -> Unit = {},
    val onPickCheck: (Boolean) -> Unit = {},
    val onDismissCheck: () -> Unit = {},
    val onSaveCheck: () -> Unit = {},
    /** Edit mode's time sheet: a picked time, or null for "Time unknown" (LLD 23 §4.1). */
    val onTime: (java.time.LocalTime?) -> Unit = {},
)

/**
 * The logger (P7 §0.2): one full-height sheet over the current screen, for adding and for editing. It draws nothing while closed.
 * [onNewCategory] / [onNewAccount] open the Categories and Accounts forms; the id they create comes back through
 * [AddViewModel.categoryCreated] / [AddViewModel.accountCreated] (S-AD-4, S-AC-7). After a save the sheet closes where it was opened.
 */
@Composable
fun LoggerHost(
    viewModel: AddViewModel,
    onNewCategory: (AddMode) -> Unit,
    onNewAccount: (AddSheet) -> Unit,
    onVoiceModel: () -> Unit = {},
    voiceModel: LoggerVoiceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val entry by voiceModel.entry.collectAsStateWithLifecycle()
    val micShown by voiceModel.micShown.collectAsStateWithLifecycle()
    val askMic = rememberMicPermission(voiceModel::permissionResult)
    // The microphone is asked the first time the mic is tapped, never at app start (S8-C10).
    LaunchedEffect((entry as? VoiceEntryUi.Speech)?.ui is SpeechUi.NeedsPermission) {
        if ((entry as? VoiceEntryUi.Speech)?.ui is SpeechUi.NeedsPermission) askMic()
    }
    LaunchedEffect(state.open) {
        if (state.open) voiceModel.refresh() else voiceModel.cancel()
    }
    val fillFlash by viewModel.fillFlash.collectAsStateWithLifecycle()
    val lockSafe = LocalLockSafe.current
    LaunchedEffect(lockSafe) { viewModel.lockSafe = lockSafe }
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LaunchedEffect(voiceModel) {
        voiceModel.effectFlow.collect { e ->
            when (e) {
                LoggerVoiceEffect.CloseLogger -> viewModel.close()
                LoggerVoiceEffect.OpenVoiceModel -> {
                    viewModel.close()
                    toast.show(res.getString(R.string.add_voice_download))
                    onVoiceModel()
                }
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is AddEffect.Saved -> {
                    val (title, sub) = toastText(e.summary) { id, args -> res.getString(id, *args) }
                    // A rule's line replaces the second line only; the title stays (P10 Part 0 answer 2).
                    val line = e.card?.let { postLogLine(it) { id, args -> res.getString(id, *args) } }
                    // Lock-safe quick add: what was saved and where, never what is left (PP-D21).
                    if (lockSafe) toast.show(title, e.summary.accountName.orEmpty()) else toast.show(title, line?.text ?: sub, why = line?.why, pulse = e.pulse)
                }
                AddEffect.Updated -> toast.show(res.getString(R.string.updated_title), res.getString(R.string.updated_sub))
            }
        }
    }
    if (!state.open) return
    AddContent(
        state,
        AddActions(
            viewModel::close, viewModel::setMode, viewModel::key, viewModel::openSheet, viewModel::pickCategory, viewModel::pickAccount,
            viewModel::swapAccounts, viewModel::setDate, viewModel::setNote, onNewCategory, onNewAccount, viewModel::save,
            viewModel::pickCheck, viewModel::dismissCheck, viewModel::saveCheck, viewModel::setTime,
        ),
        fillFlash,
        LoggerVoice(micShown, entry),
        LoggerVoiceActions(onMic = voiceModel::onMic, onTryAgain = voiceModel::onMic, onSend = voiceModel::send),
    )
}

/** S-AD-14: the toast after saving states the category, amount, account, what is left, and the streak. */
internal fun toastText(s: SaveSummary, string: (Int, Array<Any>) -> String): Pair<String, String> {
    val amount = MoneyFormatter.format(s.amount)
    if (s.mode == AddMode.TRANSFER) {
        return string(R.string.transferred_title, arrayOf(amount)) to string(R.string.transferred_sub, arrayOf(s.accountName ?: "—", s.toAccountName ?: "—"))
    }
    val title = string(if (s.mode == AddMode.INCOME) R.string.saved_income_title else R.string.saved_title, arrayOf(s.categoryName.orEmpty(), amount))
    val remaining = s.remaining
    val left = when {
        s.mode == AddMode.INCOME -> null
        remaining == null -> string(R.string.saved_no_limit, emptyArray())
        remaining.isNegative -> string(R.string.saved_over, arrayOf(MoneyFormatter.formatRounded(remaining.abs())))
        else -> string(R.string.saved_left, arrayOf(MoneyFormatter.formatRounded(remaining)))
    }
    return title to listOfNotNull(s.accountName, left, string(R.string.saved_streak, arrayOf(s.streak))).joinToString(" · ")
}

/** The post-log line for the toast's second line, and the one sentence behind it that a tap shows ("Why this?"). */
internal data class PostLogLine(val text: String, val why: String?)

internal fun postLogLine(card: PostLogCard, string: (Int, Array<Any>) -> String): PostLogLine = when (card) {
    is PostLogCard.Warning ->
        PostLogLine(
            string(R.string.postlog_warning, arrayOf(card.categoryName, card.percent)),
            string(R.string.postlog_warning_why, arrayOf(card.threshold, card.categoryName)),
        )
    is PostLogCard.Quote ->
        PostLogLine(
            card.source?.let { string(R.string.postlog_quote, arrayOf(card.text, it)) } ?: string(R.string.postlog_quote_plain, arrayOf(card.text)),
            whySentence(card.why, string),
        )
    is PostLogCard.Insight -> PostLogLine(card.text, whySentence(card.why, string))
}

/** C4: the rule that chose the line, in one sentence, with the figures it used. */
internal fun whySentence(why: PostLogWhy, string: (Int, Array<Any>) -> String): String = when (why) {
    is PostLogWhy.EssentialSpend -> string(R.string.why_essential, arrayOf(why.categoryName))
    is PostLogWhy.BudgetState -> string(R.string.why_budget_state, arrayOf(why.categoryName, why.percent))
    is PostLogWhy.BigPurchase -> string(R.string.why_big_purchase, arrayOf(why.categoryName, why.times))
    is PostLogWhy.RepeatedSmall -> string(R.string.why_repeated_small, arrayOf(why.categoryName, why.count, why.days))
    PostLogWhy.Income -> string(R.string.why_income, emptyArray())
    is PostLogWhy.StreakMilestone -> string(R.string.why_streak_milestone, arrayOf(why.days))
    is PostLogWhy.Insight -> string(
        when (why.kind) {
            InsightKind.PACE -> R.string.why_insight_pace
            InsightKind.VS_LAST_MONTH -> R.string.why_insight_last_month
            InsightKind.REPETITION -> R.string.why_insight_repetition
            InsightKind.STREAK -> R.string.why_insight_streak
            InsightKind.FIRST -> R.string.why_insight_first
            InsightKind.NO_SPEND -> R.string.why_insight_no_spend
        },
        emptyArray(),
    )
}

/** The words for a refused save: a broken rule says which, anything else says try again (S1-C5). */
internal fun errorText(error: PennyError): Int {
    val problem = (error as? PennyError.Validation)?.fields?.get(TransactionProblem.FIELD)?.let(TransactionProblem::fromKey)
    return when (problem) {
        TransactionProblem.AMOUNT_RANGE -> R.string.txn_amount_range
        TransactionProblem.FUTURE_DATE -> R.string.txn_future_date
        TransactionProblem.TOO_OLD -> R.string.txn_too_old
        TransactionProblem.NOT_FOUND -> R.string.txn_not_found
        TransactionProblem.TWO_ACCOUNTS -> R.string.txn_two_accounts
        TransactionProblem.PICK_CATEGORY -> R.string.txn_pick_category
        TransactionProblem.CATEGORY_GONE -> R.string.txn_category_gone
        TransactionProblem.CATEGORY_ARCHIVED -> R.string.txn_category_archived
        TransactionProblem.PICK_INCOME_CATEGORY -> R.string.txn_pick_income_category
        TransactionProblem.PICK_EXPENSE_CATEGORY -> R.string.txn_pick_expense_category
        TransactionProblem.ACCOUNT_UNAVAILABLE -> R.string.txn_account_unavailable
        null -> R.string.add_error_save
    }
}

/** The comp's `#ov-logger`: grab (handle + top bar), the body, then the note row, keypad and save button pinned above the bottom. */
@Composable
fun AddContent(
    state: AddUiState,
    actions: AddActions,
    fillFlash: Int = 0,
    voice: LoggerVoice = LoggerVoice(),
    voiceActions: LoggerVoiceActions = LoggerVoiceActions(),
) {
    Box(Modifier.fillMaxSize()) {
        PennySheet(onDismiss = actions.onClose, style = SheetStyle.Full, header = { CapFontScale { TopBar(state, actions) } }) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Box(Modifier.fillFlash(fillFlash)) { AmountBlock(state) }
                Box(Modifier.fillFlash(fillFlash)) {
                    if (state.mode == AddMode.TRANSFER) TransferAccounts(state, actions) else AccountAndGrid(state, actions)
                }
                if (state.error != null) {
                    BasicText(
                        stringResource(errorText(state.error)),
                        style = PennyTheme.type.s115.colored(PennyTheme.colors.bad),
                        modifier = Modifier.padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s8),
                    )
                }
            }
            Box(Modifier.fillFlash(fillFlash)) { NoteRow(state, actions, voice, voiceActions) }
            state.time?.let { time -> TimeLineRow(time, actions) }
            LoggerVoiceArea(voice, voiceActions)
            Keypad(actions.onKey)
            SaveButton(state, actions.onSave)
        }
        when (state.sheet) {
            AddSheet.Categories -> CategoryPicker(state, actions)
            AddSheet.AccountPaid, AddSheet.AccountFrom, AddSheet.AccountTo -> AccountPicker(state, requireNotNull(state.sheet), actions)
            null -> Unit
        }
        state.check?.let { CheckDialog(it, actions) }
    }
}

/**
 * THEME.md §5 "Check before saving" (the comp's `needsCheck`): a dialog in the Set limit pattern. Category icon, title and subtitle,
 * one sentence, two pick rows (the fix, chosen first, and "It's right · save as it is"), Save, and where to turn it off.
 */
@Composable
private fun CheckDialog(d: MistakeDialog, actions: AddActions) {
    val c = PennyTheme.colors
    val title = stringResource(R.string.check_title)
    PennyDialog(title, actions.onDismissCheck) {
        DialogHeader(
            title,
            actions.onDismissCheck,
            subtitle = stringResource(R.string.check_sub),
            leading = {
                IconTile(glyph = "", size = 34.dp, radius = PennyTheme.radii.r10, content = { TokenIcon(d.category.icon, size = 17.dp, tint = c.muted) })
            },
        )
        BasicText(
            checkSentence(d),
            style = PennyTheme.type.s13.leading(CHECK_LEADING),
            modifier = Modifier.padding(bottom = PennyTheme.spacing.s14),
        )
        val amountChanged = d.fixAmount != d.amount
        val categoryChanged = d.fixCategory.id != d.category.id
        val fixLabel = when {
            amountChanged && categoryChanged -> stringResource(R.string.check_fix_both, d.fixCategory.name)
            amountChanged -> stringResource(R.string.check_fix_zero)
            else -> stringResource(R.string.check_fix_category, d.fixCategory.name)
        }
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
            CheckRow(d.fixAmount, fixLabel, d.fixPicked) { actions.onPickCheck(true) }
            CheckRow(d.amount, stringResource(R.string.check_as_is), !d.fixPicked) { actions.onPickCheck(false) }
        }
        PennyButton(
            stringResource(R.string.check_save),
            actions.onSaveCheck,
            Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s16),
            size = ButtonSize.Compact,
            radius = PennyTheme.radii.r11,
        )
        BasicText(
            stringResource(R.string.check_off_hint),
            style = PennyTheme.type.s105.colored(c.mutedDim).copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s10),
        )
    }
}

/** `.pickrow` with the amount first (`num`, 15sp medium), then the choice in `muted`. */
@Composable
private fun CheckRow(amount: Money, label: String, selected: Boolean, onClick: () -> Unit) {
    PickRow(label, selected = selected, onClick = onClick) {
        BasicText(MoneyFormatter.format(amount), style = PennyTheme.type.s15.medium(), modifier = Modifier.widthIn(min = 70.dp))
    }
}

/** One sentence: how far off the amount is (when the fix changes it), then where the note's word usually goes (when that changes). */
@Composable
private fun checkSentence(d: MistakeDialog): String {
    val parts = mutableListOf<String>()
    val usual = d.usual
    if (d.fixAmount != d.amount && usual != null && usual.minor > 0) {
        val times = ((d.amount.minor + usual.minor / 2) / usual.minor).toInt()
        val amount = MoneyFormatter.format(d.amount)
        val usualText = MoneyFormatter.format(usual)
        parts += if (d.keyword != null) {
            stringResource(R.string.check_amount_keyword, amount, d.keyword, times, usualText)
        } else {
            stringResource(R.string.check_amount_category, amount, d.category.name, times, usualText)
        }
    }
    if (d.fixCategory.id != d.category.id && d.keyword != null) parts += stringResource(R.string.check_category, d.keyword, d.fixCategory.name)
    return parts.joinToString(" ")
}

private const val CHECK_LEADING = 1.5f

/** `.lgtop`: close, then the type tabs (add) or "Edit expense" (edit: the type can't change). The sheet's header, so part of its grab area. */
@Composable
private fun PennySheetScope.TopBar(state: AddUiState, actions: AddActions) {
    val modes = listOf(AddMode.EXPENSE, AddMode.INCOME, AddMode.TRANSFER)
    Row(
        Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s10, end = PennyTheme.spacing.s10, bottom = PennyTheme.spacing.s6),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // The 38dp icon button of the comp; its 48dp touch target overflows.
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.requiredSize(48.dp).clickable(role = Role.Button, onClick = this@TopBar::dismiss), contentAlignment = Alignment.Center) {
                TablerIcon("x", size = 19.dp, tint = PennyTheme.colors.muted, contentDescription = stringResource(R.string.add_close))
            }
        }
        if (state.editing) {
            BasicText(
                stringResource(
                    when (state.mode) {
                        AddMode.EXPENSE -> R.string.add_edit_expense
                        AddMode.INCOME -> R.string.add_edit_income
                        AddMode.TRANSFER -> R.string.add_edit_transfer
                    },
                ),
                // `.title`: the theme's heading family (Fraunces in Parchment and Royal).
                style = PennyTheme.type.s15.medium().heading(PennyTheme.type.headingFamily),
            )
        } else {
            Segmented(
                listOf(stringResource(R.string.add_tab_expense), stringResource(R.string.add_tab_income), stringResource(R.string.add_tab_transfer)),
                modes.indexOf(state.mode),
                { actions.onMode(modes[it]) },
                track = PennyTheme.colors.surface,
            )
        }
        Box(Modifier.width(38.dp))
    }
}

@Composable
private fun AmountBlock(state: AddUiState) {
    val c = PennyTheme.colors
    val amountDescription = stringResource(R.string.add_amount_desc, Keypad.display(state.expression))
    Column(
        Modifier.fillMaxWidth().padding(
            start = PennyTheme.spacing.s16,
            end = PennyTheme.spacing.s16,
            top = PennyTheme.spacing.s10,
            bottom = PennyTheme.spacing.s14,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val amountError = AddRules.Missing.AMOUNT in state.errors
        BasicText(
            "₹" + Keypad.display(state.expression),
            style = PennyTheme.type.s44.medium().colored(if (amountError) c.bad else c.ink)
                .copy(textAlign = TextAlign.Center, letterSpacing = AMOUNT_TRACKING.em),
            modifier = Modifier.fillMaxWidth().tightLine(PennyTheme.type.s44, 1f).semantics {
                contentDescription = amountDescription
            },
            maxLines = 1,
            softWrap = false,
        )
        // The comp's `renderAmt` clears the sub-line's inline colour, so it renders in `ink`; with no amount on Save it asks for one.
        BasicText(
            if (amountError) stringResource(R.string.save_enter_amount) else whenLine(state),
            style = PennyTheme.type.s115.colored(if (amountError) c.bad else c.ink).copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s7).semantics { if (amountError) liveRegion = LiveRegionMode.Polite },
        )
        if (state.capHit) {
            BasicText(
                stringResource(R.string.add_amount_limit),
                style = PennyTheme.type.s115.colored(c.ink).copy(textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s4),
            )
        }
    }
}

private const val AMOUNT_TRACKING = -0.03f

@Composable
private fun AccountAndGrid(state: AddUiState, actions: AddActions) {
    Column(Modifier.padding(horizontal = PennyTheme.spacing.s14)) {
        AccountButton(
            stringResource(if (state.mode == AddMode.INCOME) R.string.add_received_into else R.string.add_paid_from),
            state.account,
            error = AddRules.Missing.ACCOUNT in state.errors,
            shake = state.shake,
        ) { actions.onOpenSheet(AddSheet.AccountPaid) }
        CategoryGrid(state, actions)
        if (AddRules.Missing.CATEGORY in state.errors) ErrorLine(stringResource(R.string.save_pick_category))
    }
}

/**
 * `.acctbtn`: icon tile, the uppercase side label over the account (or "Pick an account"), its balance and a chevron. Left empty on
 * Save (`.acctbtn.err`): a 1.5dp `bad` border on a 10% `bad` tint, "· REQUIRED" in the label, everything `bad`, one shake.
 */
@Composable
private fun AccountButton(label: String, account: AccountWithBalance?, error: Boolean = false, shake: Int = 0, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    val required = stringResource(R.string.add_required)
    Row(
        Modifier.fillMaxWidth().then(if (error) Modifier.shake(shake) else Modifier).heightIn(min = 48.dp)
            .background(if (error) c.bad.copy(alpha = ERROR_TINT).compositeOver(c.surface) else c.surface, shape)
            .then(if (error) Modifier.border(SelectedBorderWidth, c.bad, shape) else Modifier.pennyBorder(c.hairline, shape))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s10),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = {
            AccountGlyph(account?.account?.icon, 16.dp, if (error) c.bad else c.muted)
        })
        Column(Modifier.weight(1f)) {
            BasicText(
                (if (error) "$label · $required" else label).uppercase(Locale.ROOT),
                style = PennyTheme.type.s95.copy(letterSpacing = CAPS_TRACKING.em).colored(if (error) c.bad else c.muted),
            )
            BasicText(
                account?.account?.name ?: stringResource(R.string.add_pick_account),
                style = PennyTheme.type.s13.colored(
                    when {
                        error -> c.bad
                        account == null -> c.muted
                        else -> c.ink
                    },
                ),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                maxLines = 1,
            )
        }
        if (account != null && !LocalLockSafe.current) {
            BasicText(MoneyFormatter.formatRounded(Money(account.balanceMinor)), style = PennyTheme.type.s115.colored(c.muted))
        }
        TablerIcon("chevron-down", size = 15.dp, tint = c.mutedDim)
    }
}

private const val CAPS_TRACKING = 0.07f
private const val ERROR_TINT = 0.10f

@Composable
private fun AccountGlyph(icon: String?, size: Dp, tint: Color = PennyTheme.colors.muted) {
    TokenIcon(icon ?: "tabler:wallet", size = size, tint = tint)
}

@Composable
private fun CategoryGrid(state: AddUiState, actions: AddActions) {
    val chosenInOthers = state.category?.takeIf { state.categoryInOthers }
    val tiles = state.grid.map<Category, @Composable (Modifier) -> Unit> { cat ->
        { m -> Tile(cat.shortLabel ?: cat.name, cat.icon, cat.id == state.category?.id, modifier = m) { actions.onCategory(cat.id) } }
    } + listOf<@Composable (Modifier) -> Unit>({ m ->
        // The comp's Others tile turns into the category picked from it.
        Tile(
            chosenInOthers?.let { it.shortLabel ?: it.name } ?: stringResource(R.string.add_others),
            chosenInOthers?.icon ?: "tabler:dots",
            chosenInOthers != null,
            modifier = m,
        ) { actions.onOpenSheet(AddSheet.Categories) }
    })
    val error = AddRules.Missing.CATEGORY in state.errors
    val bad = PennyTheme.colors.bad
    val radius = PennyTheme.radii.r13
    Column(
        Modifier.padding(top = PennyTheme.spacing.s12).then(if (error) Modifier.shake(state.shake) else Modifier)
            // `.catgrid.err{outline:1.5px solid var(--bad);outline-offset:5px}`: drawn outside the grid, taking no space.
            .drawBehind {
                if (error) {
                    val out = GRID_OUTLINE_OFFSET.toPx()
                    val w = SelectedBorderWidth.toPx()
                    drawRoundRect(
                        bad,
                        topLeft = Offset(-out + w / 2, -out + w / 2),
                        size = Size(size.width + 2 * out - w, size.height + 2 * out - w),
                        cornerRadius = CornerRadius(radius.toPx() + out),
                        style = Stroke(w),
                    )
                }
            },
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7),
    ) {
        tiles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
                row.forEach { tile -> tile(Modifier.weight(1f)) }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

private val GRID_OUTLINE_OFFSET = 5.dp

@Composable
private fun Tile(label: String, icon: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    val fg = if (selected) c.onAccent else c.muted
    Column(
        modifier.height(58.dp)
            .background(if (selected) c.accent else c.surface, shape)
            .pennyBorder(if (selected) c.accent else c.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = label }
            .padding(horizontal = PennyTheme.spacing.s9, vertical = PennyTheme.spacing.s8),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        TokenIcon(icon, size = 17.dp, tint = fg)
        BasicText(label, style = PennyTheme.type.s105.medium().colored(fg), maxLines = 1)
    }
}

/** From, the swap button overlapping both (`margin:-7px 0`), To. */
@Composable
private fun TransferAccounts(state: AddUiState, actions: AddActions) {
    val c = PennyTheme.colors
    Column(Modifier.padding(start = PennyTheme.spacing.s14, end = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s12)) {
        val error = AddRules.Missing.TWO_ACCOUNTS in state.errors
        AccountButton(stringResource(R.string.add_from), state.from, error, state.shake) { actions.onOpenSheet(AddSheet.AccountFrom) }
        Box(Modifier.fillMaxWidth().height(SWAP_GAP), contentAlignment = Alignment.Center) {
            Box(Modifier.requiredSize(48.dp).clickable(role = Role.Button, onClick = actions.onSwap), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(30.dp).background(c.surfaceRaised, RoundedCornerShape(PennyTheme.radii.pill))
                        .pennyBorder(c.hairline, RoundedCornerShape(PennyTheme.radii.pill)),
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("arrows-down-up", size = 15.dp, tint = c.muted, contentDescription = stringResource(R.string.add_swap)) }
            }
        }
        AccountButton(stringResource(R.string.add_to), state.to, error, state.shake) { actions.onOpenSheet(AddSheet.AccountTo) }
        if (error) ErrorLine(stringResource(R.string.save_pick_accounts))
    }
}

/** The 30dp swap circle with `margin:-7px 0` leaves 16dp between the two account buttons. */
private val SWAP_GAP = 16.dp

/** `.noterow`: the note field and the date chip, directly above the keypad (P7 §0.2.3). */
@Composable
private fun NoteRow(state: AddUiState, actions: AddActions, voice: LoggerVoice, voiceActions: LoggerVoiceActions) {
    val c = PennyTheme.colors
    val context = LocalContext.current
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val noteDescription = stringResource(R.string.add_note_desc)
    // P7 §0.3.1: the keyboard draws over the keypad and nothing resizes. Only when it is taller than everything below this row does
    // the row alone rise by the overlap, so it stays visible right above the keyboard.
    val ime = WindowInsets.ime.getBottom(LocalDensity.current)
    var rowBottom by remember { mutableFloatStateOf(0f) }
    var rootHeight by remember { mutableFloatStateOf(0f) }
    val lift = if (ime > 0 && rowBottom > 0f) (rowBottom - (rootHeight - ime)).coerceAtLeast(0f) else 0f
    Row(
        Modifier.fillMaxWidth().onGloballyPositioned {
            rowBottom = it.boundsInRoot().bottom
            rootHeight = it.findRootCoordinates().size.height.toFloat()
        }.graphicsLayer { translationY = -lift }
            .padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The comp's 44dp field; the text field itself is 48dp tall (S-NF-3) and overflows it.
        Box(Modifier.weight(1f).height(NOTE_HEIGHT), contentAlignment = Alignment.Center) {
            BasicTextField(
                value = state.note,
                onValueChange = actions.onNote,
                singleLine = true,
                textStyle = PennyTheme.type.s13,
                cursorBrush = SolidColor(c.ink),
                interactionSource = interaction,
                modifier = Modifier.fillMaxWidth().requiredHeight(48.dp).semantics { contentDescription = noteDescription },
                decorationBox = { inner ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Row(
                            Modifier.fillMaxWidth().height(NOTE_HEIGHT).background(c.surface, shape).pennyBorder(if (focused) c.accent else c.hairline, shape)
                                .padding(horizontal = PennyTheme.spacing.s12),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
                        ) {
                            TablerIcon("note", size = 16.dp, tint = c.mutedDim)
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (state.note.isEmpty()) BasicText(stringResource(R.string.add_note_hint), style = PennyTheme.type.s13.colored(c.mutedDim))
                                inner()
                            }
                        }
                    }
                },
            )
        }
        val label = if (state.date == state.today) stringResource(R.string.add_date_chip_today) else DateLabels.weekdayDayMonth(state.date)
        val dateDescription = stringResource(R.string.add_change_date, label)
        Box(Modifier.height(NOTE_HEIGHT), contentAlignment = Alignment.Center) {
            Box(
                Modifier.requiredHeight(48.dp).clickable(role = Role.Button) {
                    val d = state.date
                    DatePickerDialog(context, { _, y, m, day -> actions.onDate(LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth)
                        .apply { datePicker.maxDate = state.today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
                        .show()
                }.semantics { contentDescription = dateDescription },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier.height(NOTE_HEIGHT).background(c.surface, shape).pennyBorder(c.hairline, shape).padding(horizontal = PennyTheme.spacing.s11),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                ) {
                    TablerIcon("calendar", size = 15.dp, tint = c.muted)
                    BasicText(label, style = PennyTheme.type.s12)
                }
            }
        }
        if (voice.micShown) MicChip(voice.listening, voiceActions.onMic)
    }
}

/**
 * Edit mode only: the one small line under the date chip (LLD 23 §4.1, approved sketch). Tapping it opens the shared time sheet.
 * A new entry never shows it: the add screen gets no new field.
 */
@Composable
private fun TimeLineRow(time: StoredTime, actions: AddActions) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s14, end = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s6),
        horizontalArrangement = Arrangement.End,
    ) {
        EntryTimeLine(timeLineText(time), onClick = { picking = true })
    }
    if (picking) {
        EntryTimeSheet(
            initial = time.clock,
            onSave = {
                actions.onTime(it)
                picking = false
            },
            onUnknown = {
                actions.onTime(null)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

private val NOTE_HEIGHT = 44.dp

/** `.key{padding:14px 0;font-size:20px}`: 51dp in the P7 comp (measured). */
private val KEY_HEIGHT = 51.dp

private val keyRows = listOf(
    listOf("1", "2", "3", "del"),
    listOf("4", "5", "6", "-"),
    listOf("7", "8", "9", "+"),
    listOf(".", "0", "00", "="),
)

@Composable
private fun Keypad(onKey: (String) -> Unit) {
    val c = PennyTheme.colors
    Column(
        Modifier.fillMaxWidth().drawBehind { drawLine(c.hairline, Offset(0f, 0f), Offset(size.width, 0f), BorderSpace.toPx()) }.padding(top = BorderSpace),
    ) {
        keyRows.forEach { row ->
            Row {
                row.forEach { key ->
                    val operator = key in setOf("del", "-", "+", "=")
                    val label = when (key) {
                        "-" -> "−"
                        else -> key
                    }
                    val description = when (key) {
                        "del" -> stringResource(R.string.add_key_delete)
                        "-" -> stringResource(R.string.add_key_minus)
                        "+" -> stringResource(R.string.add_key_plus)
                        "=" -> stringResource(R.string.add_key_equals)
                        else -> key
                    }
                    Box(
                        Modifier.weight(1f).height(KEY_HEIGHT).clickable(role = Role.Button) { onKey(key) }
                            .semantics { contentDescription = description },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (key == "del") {
                            TablerIcon("backspace", size = 19.dp, tint = c.muted)
                        } else {
                            BasicText(label, style = (if (operator) PennyTheme.type.s17 else PennyTheme.type.s20).colored(if (operator) c.muted else c.ink))
                        }
                    }
                }
            }
        }
    }
}

/**
 * `#savebtn`: never disabled (P7 §0.2.6). "Save ₹X" / "Add income ₹X" / "Transfer ₹X" once there is an amount, "Save changes" while
 * editing, "Enter an amount" before that (on `track`, `dim`). Tapping it with something missing marks those fields instead of saving.
 */
@Composable
private fun SaveButton(state: AddUiState, onSave: () -> Unit) {
    val c = PennyTheme.colors
    val amount = state.amount?.takeIf { it.minor > 0 }
    val filled = amount != null
    val label = when {
        state.editing -> stringResource(R.string.save_changes)
        amount == null -> stringResource(R.string.save_enter_amount)
        else -> stringResource(
            when (state.mode) {
                AddMode.INCOME -> R.string.save_income
                AddMode.TRANSFER -> R.string.save_transfer
                AddMode.EXPENSE -> R.string.save_expense
            },
            MoneyFormatter.format(amount),
        )
    }
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Box(
        // The comp's 16px bottom padding stands in for the home indicator: keep it, or the real inset when that is larger.
        Modifier.padding(
            start = PennyTheme.spacing.s14,
            end = PennyTheme.spacing.s14,
            top = PennyTheme.spacing.s10,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().coerceAtLeast(PennyTheme.spacing.s16),
        ),
    ) {
        // `.btn-p` has no border; without an amount the comp paints it `track` with `dim` text.
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .background(if (filled) c.accent else c.track, shape)
                .clickable(enabled = !state.busy, role = Role.Button, onClick = onSave)
                .padding(PennyTheme.spacing.s14),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = PennyTheme.type.s15.medium().colored(if (filled) c.onAccent else c.mutedDim), maxLines = 1)
        }
    }
}

/** S-AD-4, `openCatPicker`: everything the grid left out in a dialog, the bucket on the right, ending in "New category". */
@Composable
private fun CategoryPicker(state: AddUiState, actions: AddActions) {
    val close = { actions.onOpenSheet(null) }
    val title = stringResource(if (state.mode == AddMode.INCOME) R.string.catpick_title_income else R.string.catpick_title_expense)
    PennyDialog(title, close) {
        DialogHeader(title, close, subtitle = stringResource(R.string.catpick_blurb))
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
            state.picker.forEach { cat ->
                PickRow(
                    cat.name,
                    selected = cat.id == state.category?.id,
                    onClick = { actions.onCategory(cat.id) },
                    trailing = cat.bucket?.name ?: stringResource(R.string.catpick_meta_income),
                    trailingStyle = PennyTheme.type.s95.copy(letterSpacing = CAPS_TRACKING.em).colored(PennyTheme.colors.mutedDim),
                ) {
                    IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = {
                        TokenIcon(cat.icon, size = 16.dp, tint = PennyTheme.colors.muted)
                    })
                }
            }
        }
        DashedRow(stringResource(R.string.catpick_add), { actions.onNewCategory(state.mode) }, Modifier.padding(top = PennyTheme.spacing.s9))
    }
}

/** `pickAcct`: the account list with balances and a dashed "Add an account". An account is required, so there is no "No account". */
@Composable
private fun AccountPicker(state: AddUiState, side: AddSheet, actions: AddActions) {
    val selected = when (side) {
        AddSheet.AccountFrom -> state.from?.account?.id
        AddSheet.AccountTo -> state.to?.account?.id
        else -> state.account?.account?.id
    }
    val title = stringResource(
        when (side) {
            AddSheet.AccountFrom -> R.string.acct_out_of
            AddSheet.AccountTo -> R.string.acct_into
            else -> if (state.mode == AddMode.INCOME) R.string.add_received_into else R.string.acct_paid_from
        },
    )
    val close = { actions.onOpenSheet(null) }
    PennyDialog(title, close) {
        DialogHeader(title, close, subtitle = stringResource(R.string.acct_blurb))
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
            state.accounts.forEach { a ->
                PickRow(
                    a.account.name,
                    selected = a.account.id == selected,
                    onClick = { actions.onAccount(side, a.account.id) },
                    trailing = if (LocalLockSafe.current) null else MoneyFormatter.formatRounded(Money(a.balanceMinor)),
                ) { IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = { AccountGlyph(a.account.icon, 16.dp) }) }
            }
        }
        DashedRow(stringResource(R.string.acct_add), { actions.onNewAccount(side) }, Modifier.padding(top = PennyTheme.spacing.s9))
    }
}

/** `today · Category` or `Tue 11 Aug · Category`; only "today" is lowercase (P7 §0.2.3). */
@Composable
private fun whenLine(state: AddUiState): String {
    val day = if (state.date == state.today) stringResource(R.string.add_when_today) else DateLabels.weekdayDayMonth(state.date)
    val category = state.category?.name.takeIf { state.mode != AddMode.TRANSFER } ?: return day
    return stringResource(R.string.add_when_category, day, category)
}
