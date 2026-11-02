package app.pennypulse.feature.add

import android.app.DatePickerDialog
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.data.budget.SaveSummary
import app.pennypulse.core.ui.components.AddRow
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.PennySheetScope
import app.pennypulse.core.ui.components.RowDivider
import app.pennypulse.core.ui.components.Segmented
import app.pennypulse.core.ui.components.SheetStyle
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.BorderSpace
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
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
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
)

/**
 * The logger (P7 §0.2): one full-height sheet over the current screen, for adding and for editing. It draws nothing while closed.
 * [onNewCategory] / [onNewAccount] open the Categories and Accounts forms; the id they create comes back through
 * [AddViewModel.categoryCreated] / [AddViewModel.accountCreated] (S-AD-4, S-AC-7). After a save the sheet closes where it was opened.
 */
@Composable
fun LoggerHost(viewModel: AddViewModel, onNewCategory: (AddMode) -> Unit, onNewAccount: (AddSheet) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is AddEffect.Saved -> {
                    val (title, sub) = toastText(e.summary) { id, args -> res.getString(id, *args) }
                    toast.show(title, sub)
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
        ),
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

/** The comp's `#ov-logger`: grab (handle + top bar), the body, then the note row, keypad and save button pinned above the bottom. */
@Composable
fun AddContent(state: AddUiState, actions: AddActions) {
    Box(Modifier.fillMaxSize()) {
        PennySheet(onDismiss = actions.onClose, style = SheetStyle.Full, header = { CapFontScale { TopBar(state, actions) } }) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                AmountBlock(state)
                if (state.mode == AddMode.TRANSFER) TransferAccounts(state, actions) else AccountAndGrid(state, actions)
                if (state.error != null) {
                    BasicText(
                        state.error,
                        style = PennyTheme.type.s115.colored(PennyTheme.colors.bad),
                        modifier = Modifier.padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s8),
                    )
                }
            }
            NoteRow(state, actions)
            Keypad(actions.onKey)
            SaveButton(state, actions.onSave)
        }
        when (state.sheet) {
            AddSheet.Categories -> CategorySheet(state, actions)
            AddSheet.AccountPaid, AddSheet.AccountFrom, AddSheet.AccountTo -> AccountSheet(state, requireNotNull(state.sheet), actions)
            null -> Unit
        }
    }
}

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
        BasicText(
            "₹" + Keypad.display(state.expression),
            style = PennyTheme.type.s44.medium().copy(textAlign = TextAlign.Center, letterSpacing = AMOUNT_TRACKING.em),
            modifier = Modifier.fillMaxWidth().tightLine(PennyTheme.type.s44, 1f).semantics {
                contentDescription = amountDescription
            },
            maxLines = 1,
            softWrap = false,
        )
        // The comp's `renderAmt` clears the sub-line's inline colour, so it renders in `ink`.
        BasicText(
            whenLine(state),
            style = PennyTheme.type.s115.colored(c.ink).copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s7),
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
        ) { actions.onOpenSheet(AddSheet.AccountPaid) }
        CategoryGrid(state, actions)
    }
}

/** `.acctbtn`: icon tile, the uppercase side label over the account (or "Pick an account"), its balance and a chevron. */
@Composable
private fun AccountButton(label: String, account: AccountWithBalance?, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.surface, shape).pennyBorder(c.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s10),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
    ) {
        IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = { AccountGlyph(account?.account?.icon, 16.dp) })
        Column(Modifier.weight(1f)) {
            BasicText(label.uppercase(Locale.ROOT), style = PennyTheme.type.s95.copy(letterSpacing = CAPS_TRACKING.em).colored(c.muted))
            BasicText(
                account?.account?.name ?: stringResource(R.string.add_pick_account),
                style = PennyTheme.type.s13.colored(if (account == null) c.muted else c.ink),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                maxLines = 1,
            )
        }
        if (account != null) BasicText(MoneyFormatter.formatRounded(Money(account.balanceMinor)), style = PennyTheme.type.s115.colored(c.muted))
        TablerIcon("chevron-down", size = 15.dp, tint = c.mutedDim)
    }
}

private const val CAPS_TRACKING = 0.07f

@Composable
private fun AccountGlyph(icon: String?, size: Dp) {
    TokenIcon(icon ?: "tabler:wallet", size = size)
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
    Column(Modifier.padding(top = PennyTheme.spacing.s12), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
        tiles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
                row.forEach { tile -> tile(Modifier.weight(1f)) }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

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
        AccountButton(stringResource(R.string.add_from), state.from) { actions.onOpenSheet(AddSheet.AccountFrom) }
        Box(Modifier.fillMaxWidth().height(SWAP_GAP), contentAlignment = Alignment.Center) {
            Box(Modifier.requiredSize(48.dp).clickable(role = Role.Button, onClick = actions.onSwap), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(30.dp).background(c.surfaceRaised, RoundedCornerShape(PennyTheme.radii.pill))
                        .pennyBorder(c.hairline, RoundedCornerShape(PennyTheme.radii.pill)),
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("arrows-down-up", size = 15.dp, tint = c.muted, contentDescription = stringResource(R.string.add_swap)) }
            }
        }
        AccountButton(stringResource(R.string.add_to), state.to) { actions.onOpenSheet(AddSheet.AccountTo) }
    }
}

/** The 30dp swap circle with `margin:-7px 0` leaves 16dp between the two account buttons. */
private val SWAP_GAP = 16.dp

/** `.noterow`: the note field and the date chip, directly above the keypad (P7 §0.2.3). */
@Composable
private fun NoteRow(state: AddUiState, actions: AddActions) {
    val c = PennyTheme.colors
    val context = LocalContext.current
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val noteDescription = stringResource(R.string.add_note_desc)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s12),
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

@Composable
private fun SaveButton(state: AddUiState, onSave: () -> Unit) {
    val c = PennyTheme.colors
    val ready = state.save is AddRules.SaveState.Ready && !state.busy
    val label = when (val s = state.save) {
        is AddRules.SaveState.Ready -> if (state.editing) {
            stringResource(R.string.save_changes)
        } else {
            stringResource(
                when (s.mode) {
                    AddMode.INCOME -> R.string.save_income
                    AddMode.TRANSFER -> R.string.save_transfer
                    AddMode.EXPENSE -> R.string.save_expense
                },
                MoneyFormatter.format(s.amount),
            )
        }
        is AddRules.SaveState.Blocked -> stringResource(
            when (s.reason) {
                AddRules.BlockReason.PickCategory -> R.string.save_pick_category
                AddRules.BlockReason.EnterAmount -> R.string.save_enter_amount
                AddRules.BlockReason.PickTwoAccounts -> R.string.save_pick_accounts
            },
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
                .background(if (ready) c.accent else c.track, shape)
                .clickable(enabled = ready, role = Role.Button, onClick = onSave)
                .padding(PennyTheme.spacing.s14),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = PennyTheme.type.s15.medium().colored(if (ready) c.onAccent else c.mutedDim), maxLines = 1)
        }
    }
}

/** S-AD-4: everything the grid left out, pinned first, ending in "Add a new category". */
@Composable
private fun CategorySheet(state: AddUiState, actions: AddActions) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = { actions.onOpenSheet(null) }) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = PennyTheme.spacing.s12)) {
            BasicText(
                stringResource(if (state.mode == AddMode.INCOME) R.string.catpick_title_income else R.string.catpick_title_expense),
                style = PennyTheme.type.s15.medium(),
            )
            BasicText(
                stringResource(R.string.catpick_blurb),
                style = PennyTheme.type.s115.colored(c.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s3),
            )
        }
        RowDivider(color = c.dividerSoft)
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s26)) {
            PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r13) {
                Column {
                    state.picker.forEachIndexed { i, cat ->
                        if (i > 0) RowDivider()
                        val on = cat.id == state.category?.id
                        Row(
                            Modifier.fillMaxWidth().background(if (on) c.fillSelected else Color.Transparent).heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { actions.onCategory(cat.id) }
                                .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s11),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
                        ) {
                            IconTile(glyph = "", size = 32.dp, radius = PennyTheme.radii.r10, content = { TokenIcon(cat.icon, size = 16.dp) })
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                                    BasicText(cat.name, style = PennyTheme.type.s135.medium())
                                    if (cat.pinned) {
                                        TablerIcon(
                                            "pinned",
                                            size = 12.dp,
                                            tint = c.mutedDim,
                                            contentDescription = stringResource(R.string.add_pinned),
                                        )
                                    }
                                }
                                BasicText(
                                    listOfNotNull(
                                        cat.bucket?.name ?: stringResource(R.string.catpick_meta_income),
                                        cat.flexibility?.let {
                                            "flex $it"
                                        },
                                    ).joinToString(" · "),
                                    style = PennyTheme.type.s105.colored(c.mutedDim),
                                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                                )
                            }
                        }
                    }
                }
            }
            AddRow(stringResource(R.string.catpick_add), { actions.onNewCategory(state.mode) }, Modifier.padding(top = PennyTheme.spacing.s8))
        }
    }
}

/** S-AD-5 / S-AD-9 / S-AC-7: the sheet's wording depends on which side it picks; "No account" is a real choice (C-28). */
@Composable
private fun AccountSheet(state: AddUiState, side: AddSheet, actions: AddActions) {
    val c = PennyTheme.colors
    val selected = when (side) {
        AddSheet.AccountFrom -> state.from?.account?.id
        AddSheet.AccountTo -> state.to?.account?.id
        else -> state.account?.account?.id
    }
    val title = when (side) {
        AddSheet.AccountFrom -> R.string.acct_out_of
        AddSheet.AccountTo -> R.string.acct_into
        else -> if (state.mode == AddMode.INCOME) R.string.acct_arrived else R.string.acct_paid_from
    }
    val blurb = when {
        side != AddSheet.AccountPaid -> R.string.acct_blurb_transfer
        state.mode == AddMode.INCOME -> R.string.acct_blurb_income
        else -> R.string.acct_blurb_spend
    }
    PennySheet(onDismiss = { actions.onOpenSheet(null) }) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = PennyTheme.spacing.s12)) {
            BasicText(stringResource(title), style = PennyTheme.type.s15.medium())
            BasicText(
                stringResource(blurb),
                style = PennyTheme.type.s115.colored(c.mutedDim).leading(1.4f),
                modifier = Modifier.padding(top = PennyTheme.spacing.s3),
            )
        }
        RowDivider(color = c.dividerSoft)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = PennyTheme.spacing.s14, bottom = PennyTheme.spacing.s26),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7),
        ) {
            if (side == AddSheet.AccountPaid) {
                AccountRowItem(null, stringResource(R.string.acct_none), null, selected == null) { actions.onAccount(side, null) }
            }
            state.accounts.forEach { a ->
                AccountRowItem(a.account.icon, a.account.name, MoneyFormatter.formatRounded(Money(a.balanceMinor)), a.account.id == selected) {
                    actions.onAccount(side, a.account.id)
                }
            }
            AddRow(stringResource(R.string.acct_add), { actions.onNewAccount(side) }, Modifier.padding(top = PennyTheme.spacing.s4))
        }
    }
}

@Composable
private fun AccountRowItem(icon: String?, name: String, balance: String?, selected: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Row(
        Modifier.fillMaxWidth().background(if (selected) c.fillSelected else Color.Transparent, shape)
            .pennyBorder(if (selected) c.ink else c.hairline, shape).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        AccountGlyph(icon, 18.dp)
        BasicText(name, style = PennyTheme.type.s135, modifier = Modifier.weight(1f))
        if (balance != null) BasicText(balance, style = PennyTheme.type.s13.colored(c.muted))
    }
}

/** `today · Category` or `Tue 11 Aug · Category`; only "today" is lowercase (P7 §0.2.3). */
@Composable
private fun whenLine(state: AddUiState): String {
    val day = if (state.date == state.today) stringResource(R.string.add_when_today) else DateLabels.weekdayDayMonth(state.date)
    val category = state.category?.name.takeIf { state.mode != AddMode.TRANSFER } ?: return day
    return stringResource(R.string.add_when_category, day, category)
}
