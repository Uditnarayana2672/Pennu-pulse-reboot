package app.pennypulse.feature.add

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.data.budget.SaveSummary
import app.pennypulse.core.ui.components.AddRow
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.LocalToast
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyChip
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
import app.pennypulse.core.ui.theme.tightLine
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.Instrument
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.model.Bucket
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
    val onToggleDetails: () -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onMerchant: (String) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onBucket: (Bucket) -> Unit = {},
    val onWhy: (Why) -> Unit = {},
    val onInstrument: (Instrument) -> Unit = {},
    val onNewCategory: (AddMode) -> Unit = {},
    val onNewAccount: (AddSheet) -> Unit = {},
    val onSave: () -> Unit = {},
)

/**
 * Stateful entry. [newCategoryId] / [newAccountId] come back from the Categories and Accounts pages after "Add a new category" /
 * "Add an account" (S-AD-4, S-AC-7); they are selected on return. [onSaved] navigates Home after the toast has been raised (S-AD-14).
 */
@Composable
fun AddRoute(
    onClose: () -> Unit,
    onSaved: () -> Unit,
    onNewCategory: (AddMode) -> Unit,
    onNewAccount: (AddSheet) -> Unit,
    newCategoryId: String?,
    newAccountId: String?,
    onHandoverConsumed: () -> Unit,
    viewModel: AddViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val res = LocalContext.current.resources
    LaunchedEffect(newCategoryId, newAccountId) {
        newCategoryId?.let(viewModel::categoryCreated)
        newAccountId?.let(viewModel::accountCreated)
        if (newCategoryId != null || newAccountId != null) onHandoverConsumed()
    }
    LaunchedEffect(viewModel) {
        viewModel.effectFlow.collect { e ->
            when (e) {
                is AddEffect.Saved -> {
                    val (title, sub) = toastText(e.summary) { id, args -> res.getString(id, *args) }
                    toast.show(title, sub)
                    onSaved()
                }
            }
        }
    }
    AddContent(
        state,
        AddActions(
            onClose, viewModel::setMode, viewModel::key, viewModel::openSheet, viewModel::pickCategory, viewModel::pickAccount, viewModel::swapAccounts,
            viewModel::toggleDetails, viewModel::setDate, viewModel::setMerchant, viewModel::setNote, viewModel::setBucket, viewModel::setWhy,
            viewModel::setInstrument, onNewCategory, onNewAccount, viewModel::save,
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

@Composable
fun AddContent(state: AddUiState, actions: AddActions) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            CapFontScale { Header(state.mode, actions) }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                AmountBlock(state)
                if (state.mode == AddMode.TRANSFER) TransferCards(state, actions) else AccountAndGrid(state, actions)
                DetailsToggle(state, actions)
                if (state.detailsOpen) DetailsPanel(state, actions)
                if (state.error != null) {
                    BasicText(
                        state.error,
                        style = PennyTheme.type.s115.colored(c.ink),
                        modifier = Modifier.padding(horizontal = PennyTheme.spacing.screen, vertical = PennyTheme.spacing.s10),
                    )
                }
                Box(Modifier.height(PennyTheme.spacing.s14))
            }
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

@Composable
private fun Header(mode: AddMode, actions: AddActions) {
    val c = PennyTheme.colors
    // The comp's header is as tall as its tab pill; the 48dp touch targets overflow the row instead of stretching the page.
    Row(
        Modifier.fillMaxWidth().padding(
            start = PennyTheme.spacing.screen,
            end = PennyTheme.spacing.screen,
            top = PennyTheme.spacing.s10,
            bottom = PennyTheme.spacing.s12,
        )
            .height(27.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.requiredSize(48.dp).clickable(role = Role.Button, onClick = actions.onClose), contentAlignment = Alignment.CenterStart) {
            TablerIcon("x", size = 19.dp, contentDescription = stringResource(R.string.add_close))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s2)) {
            Tab(stringResource(R.string.add_tab_expense), mode == AddMode.EXPENSE) { actions.onMode(AddMode.EXPENSE) }
            Tab(stringResource(R.string.add_tab_income), mode == AddMode.INCOME) { actions.onMode(AddMode.INCOME) }
            Tab(stringResource(R.string.add_tab_transfer), mode == AddMode.TRANSFER) { actions.onMode(AddMode.TRANSFER) }
        }
        Box(Modifier.width(19.dp))
    }
    RowDivider(color = c.dividerSoft)
}

@Composable
private fun Tab(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    Box(
        Modifier.requiredHeight(48.dp).clickable(role = Role.Tab, onClick = onClick).semantics { this.contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.background(if (selected) c.surfaceRaised else Color.Transparent, RoundedCornerShape(PennyTheme.radii.r9))
                .padding(horizontal = PennyTheme.spacing.s10, vertical = PennyTheme.spacing.s5),
        ) {
            BasicText(text, style = PennyTheme.type.s12.colored(if (selected) c.ink else c.mutedDim))
        }
    }
}

@Composable
private fun AmountBlock(state: AddUiState) {
    val c = PennyTheme.colors
    val amountDescription = stringResource(R.string.add_amount_desc, Keypad.display(state.expression))
    Column(Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.screen, end = PennyTheme.spacing.screen, top = PennyTheme.spacing.s16)) {
        BasicText(
            "₹" + Keypad.display(state.expression),
            style = PennyTheme.type.s42.copy(textAlign = TextAlign.End),
            modifier = Modifier.fillMaxWidth().tightLine(PennyTheme.type.s42, 1.05f).semantics {
                contentDescription = amountDescription
            },
            maxLines = 1,
            softWrap = false,
        )
        BasicText(
            whenLine(state),
            style = PennyTheme.type.s12.colored(c.mutedDim).copy(textAlign = TextAlign.End),
            modifier = Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s4),
        )
        if (state.capHit) {
            BasicText(
                stringResource(R.string.add_amount_limit),
                style = PennyTheme.type.s115.colored(c.ink).copy(textAlign = TextAlign.End),
                modifier = Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s4),
            )
        }
    }
}

@Composable
private fun AccountAndGrid(state: AddUiState, actions: AddActions) {
    val c = PennyTheme.colors
    val a = state.account
    Column(Modifier.padding(horizontal = PennyTheme.spacing.screen)) {
        Row(
            Modifier.padding(top = PennyTheme.spacing.s14).fillMaxWidth()
                .background(c.surface, RoundedCornerShape(PennyTheme.radii.r12)).pennyBorder(c.hairline, RoundedCornerShape(PennyTheme.radii.r12))
                .clickable(role = Role.Button) { actions.onOpenSheet(AddSheet.AccountPaid) }
                .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
        ) {
            AccountGlyph(a?.account?.icon, 18.dp)
            Column(Modifier.weight(1f)) {
                BasicText(
                    stringResource(if (state.mode == AddMode.INCOME) R.string.add_into else R.string.add_paid_from).uppercase(Locale.ROOT),
                    style = PennyTheme.type.s10.copy(letterSpacing = PennyTheme.type.label.letterSpacing).colored(c.mutedDim),
                )
                BasicText(
                    a?.account?.name ?: stringResource(R.string.add_pick_account),
                    style = PennyTheme.type.s14,
                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                )
            }
            if (a != null) BasicText(MoneyFormatter.formatRounded(Money(a.balanceMinor)), style = PennyTheme.type.s125.colored(c.muted))
            TablerIcon("chevron-down", size = 15.dp, tint = c.mutedDim)
        }
        CategoryGrid(state, actions)
    }
}

@Composable
private fun AccountGlyph(icon: String?, size: androidx.compose.ui.unit.Dp) {
    TokenIcon(icon ?: "tabler:wallet", size = size)
}

@Composable
private fun CategoryGrid(state: AddUiState, actions: AddActions) {
    val tiles = state.grid.map<Category, @Composable (Modifier) -> Unit> { cat ->
        { m -> Tile(cat.shortLabel ?: cat.name, cat.icon, cat.id == state.category?.id, dashed = false, modifier = m) { actions.onCategory(cat.id) } }
    } + listOf<@Composable (Modifier) -> Unit>({ m ->
        Tile(stringResource(R.string.add_others), "tabler:dots", state.categoryInOthers, dashed = true, modifier = m) {
            actions.onOpenSheet(AddSheet.Categories)
        }
    })
    Column(Modifier.padding(top = PennyTheme.spacing.s10), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        tiles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                row.forEach { tile -> tile(Modifier.weight(1f)) }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Tile(label: String, icon: String, selected: Boolean, dashed: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    val fg = if (selected) c.inkOnFill else c.ink
    Column(
        // The comp's CSS says 58px but the rendered reference tiles are 77dp tall (the grid stretches them); the reference wins.
        modifier.height(77.dp)
            .background(if (selected) c.ink else c.surface, shape)
            .pennyBorder(
                if (selected) {
                    c.ink
                } else if (dashed) {
                    c.hairlineDashed
                } else {
                    c.hairline
                },
                shape,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = label }
            .padding(horizontal = PennyTheme.spacing.s10, vertical = PennyTheme.spacing.s9),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        TokenIcon(icon, size = 18.dp, tint = fg)
        BasicText(label, style = PennyTheme.type.s11.medium().colored(if (selected) c.inkOnFill else c.muted), maxLines = 1)
    }
}

@Composable
private fun TransferCards(state: AddUiState, actions: AddActions) {
    val c = PennyTheme.colors
    Column(Modifier.padding(start = PennyTheme.spacing.screen, end = PennyTheme.spacing.screen, top = PennyTheme.spacing.s16)) {
        Box {
            Column {
                TransferCard(stringResource(R.string.add_from), state.from, state.amount, isFrom = true) { actions.onOpenSheet(AddSheet.AccountFrom) }
                Box(Modifier.height(PennyTheme.spacing.s10))
                TransferCard(stringResource(R.string.add_to), state.to, state.amount, isFrom = false) { actions.onOpenSheet(AddSheet.AccountTo) }
            }
            Box(Modifier.align(Alignment.Center).size(48.dp).clickable(role = Role.Button, onClick = actions.onSwap), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(32.dp).background(c.surface, RoundedCornerShape(PennyTheme.radii.pill))
                        .pennyBorder(c.hairlineStrong, RoundedCornerShape(PennyTheme.radii.pill)),
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("arrows-down-up", size = 15.dp, contentDescription = stringResource(R.string.add_swap)) }
            }
        }
        Row(
            Modifier.padding(start = PennyTheme.spacing.s2, top = PennyTheme.spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7),
        ) {
            TablerIcon("shield-check", size = 14.dp, tint = c.mutedDim)
            BasicText(stringResource(R.string.add_transfer_note), style = PennyTheme.type.s12.colored(c.mutedDim))
        }
    }
}

@Composable
private fun TransferCard(label: String, account: AccountWithBalance?, amount: Money?, isFrom: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    Row(
        Modifier.fillMaxWidth().pennyBorder(c.hairline, shape).clickable(role = Role.Button, onClick = onClick).padding(PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        AccountGlyph(account?.account?.icon, 19.dp)
        Column(Modifier.weight(1f)) {
            BasicText(label.uppercase(Locale.ROOT), style = PennyTheme.type.s10.copy(letterSpacing = PennyTheme.type.label.letterSpacing).colored(c.mutedDim))
            BasicText(account?.account?.name ?: "—", style = PennyTheme.type.s15, modifier = Modifier.padding(top = PennyTheme.spacing.s2))
        }
        if (account != null) {
            val balance = Money(account.balanceMinor)
            val money = amount?.takeIf { it.minor > 0 }
            Column(horizontalAlignment = Alignment.End) {
                if (money != null) {
                    BasicText(
                        MoneyFormatter.formatRounded(balance),
                        style = PennyTheme.type.s12.colored(c.mutedDim).copy(textDecoration = TextDecoration.LineThrough),
                    )
                }
                BasicText(
                    MoneyFormatter.formatRounded(if (money != null) AddRules.after(balance, money, isFrom) else balance),
                    style = PennyTheme.type.s15,
                    modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                )
            }
        }
        TablerIcon("chevron-down", size = 15.dp, tint = c.mutedDim)
    }
}

@Composable
private fun DetailsToggle(state: AddUiState, actions: AddActions) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    val label = if (state.detailsOpen) {
        stringResource(R.string.add_details)
    } else {
        state.merchant.ifEmpty { state.note }.ifEmpty { stringResource(R.string.add_details_collapsed) }
    }
    Row(
        Modifier.padding(start = PennyTheme.spacing.screen, end = PennyTheme.spacing.screen, top = PennyTheme.spacing.s14).fillMaxWidth()
            .pennyBorder(c.hairline, shape).clickable(role = Role.Button, onClick = actions.onToggleDetails)
            .heightIn(min = 48.dp).padding(horizontal = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
    ) {
        TablerIcon(if (state.detailsOpen) "minus" else "plus", size = 15.dp, tint = c.mutedDim)
        BasicText(label, style = PennyTheme.type.s13.colored(c.mutedDim), modifier = Modifier.weight(1f), maxLines = 1)
        TablerIcon("chevron-down", size = 14.dp, tint = c.mutedDim)
    }
}

@Composable
private fun DetailsPanel(state: AddUiState, actions: AddActions) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    val context = LocalContext.current
    Column(
        Modifier.padding(start = PennyTheme.spacing.screen, end = PennyTheme.spacing.screen, top = PennyTheme.spacing.s8).fillMaxWidth()
            .pennyBorder(c.hairline, shape).padding(PennyTheme.spacing.s12),
        verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Button) {
                val d = state.date
                DatePickerDialog(context, { _, y, m, day -> actions.onDate(LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth)
                    .apply { datePicker.maxDate = state.today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
                    .show()
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
        ) {
            TablerIcon("calendar", size = 15.dp, tint = c.mutedDim)
            BasicText(
                if (state.date ==
                    state.today
                ) {
                    "${stringResource(R.string.add_date)} · today"
                } else {
                    app.pennypulse.domain.format.DateLabels.weekdayDayMonth(state.date)
                },
                style = PennyTheme.type.s13,
            )
        }
        if (state.mode != AddMode.TRANSFER) {
            RowDivider(color = c.divider)
            DetailField("building-store", state.merchant, stringResource(R.string.add_merchant), actions.onMerchant)
        }
        RowDivider(color = c.divider)
        DetailField("note", state.note, stringResource(R.string.add_note), actions.onNote)
        if (state.mode == AddMode.EXPENSE && state.category != null) {
            RowDivider(color = c.divider)
            ChipGroup(stringResource(R.string.add_bucket)) {
                Bucket.userSelectable.forEach { b -> PennyChip(b.name, state.effectiveBucket == b, { actions.onBucket(b) }) }
            }
            if (state.showWhy) {
                RowDivider(color = c.divider)
                ChipGroup(stringResource(R.string.add_why)) {
                    Why.entries.forEach { w -> PennyChip(stringResource(whyLabel(w)), state.why == w, { actions.onWhy(w) }) }
                }
            }
        }
        if (state.mode != AddMode.TRANSFER) {
            RowDivider(color = c.divider)
            ChipGroup(stringResource(R.string.add_instrument)) {
                Instrument.entries.forEach { i -> PennyChip(stringResource(instrumentLabel(i)), state.instrument == i, { actions.onInstrument(i) }) }
            }
        }
    }
}

@Composable
private fun ChipGroup(heading: String, chips: @Composable () -> Unit) {
    Column {
        BasicText(heading.uppercase(Locale.ROOT), style = PennyTheme.type.label, modifier = Modifier.padding(bottom = PennyTheme.spacing.s8))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
        ) { chips() }
    }
}

@Composable
private fun DetailField(glyph: String, value: String, placeholder: String, onChange: (String) -> Unit) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9),
    ) {
        TablerIcon(glyph, size = 15.dp, tint = c.mutedDim)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = PennyTheme.type.s13,
            cursorBrush = SolidColor(c.ink),
            modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) BasicText(placeholder, style = PennyTheme.type.s13.colored(c.mutedDim))
                    inner()
                }
            },
        )
    }
}

private val keyRows = listOf(
    listOf("1", "2", "3", "del"),
    listOf("4", "5", "6", "-"),
    listOf("7", "8", "9", "+"),
    listOf(".", "0", "00", "="),
)

@Composable
private fun Keypad(onKey: (String) -> Unit) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().background(c.hairline).padding(top = 0.5.dp), verticalArrangement = Arrangement.spacedBy(0.5.dp)) {
        keyRows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(0.5.dp)) {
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
                        Modifier.weight(1f).height(49.dp).background(c.bg).clickable(role = Role.Button) { onKey(key) }
                            .semantics { contentDescription = description },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (key == "del") {
                            TablerIcon("backspace", size = 19.dp, tint = c.muted)
                        } else {
                            BasicText(label, style = (if (operator) PennyTheme.type.s17 else PennyTheme.type.s19).colored(if (operator) c.muted else c.ink))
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
        is AddRules.SaveState.Ready -> stringResource(
            when (s.mode) {
                AddMode.INCOME -> R.string.save_income
                AddMode.TRANSFER -> R.string.save_transfer
                AddMode.EXPENSE -> R.string.save_expense
            },
            MoneyFormatter.format(s.amount),
        )
        is AddRules.SaveState.Blocked -> stringResource(
            when (s.reason) {
                AddRules.BlockReason.PickCategory -> R.string.save_pick_category
                AddRules.BlockReason.EnterAmount -> R.string.save_enter_amount
                AddRules.BlockReason.PickTwoAccounts -> R.string.save_pick_accounts
            },
        )
    }
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    Box(
        // The comp's 22px bottom padding stands in for the home indicator: keep it, or the real inset when that is larger.
        Modifier.padding(
            start = PennyTheme.spacing.screen,
            end = PennyTheme.spacing.screen,
            top = PennyTheme.spacing.s12,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().coerceAtLeast(PennyTheme.spacing.s22),
        ),
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .background(if (ready) c.ink else c.fillSubtle, shape)
                .pennyBorder(if (ready) c.ink else c.hairline, shape)
                .clickable(enabled = ready, role = Role.Button, onClick = onSave)
                .padding(PennyTheme.spacing.s14),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = PennyTheme.type.s15.medium().colored(if (ready) c.inkOnFill else c.mutedDim))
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

@Composable
private fun whenLine(state: AddUiState): String {
    val day = if (state.date == state.today) stringResource(R.string.add_when_today) else app.pennypulse.domain.format.DateLabels.weekdayDayMonth(state.date)
    val category = state.category?.name.takeIf { state.mode != AddMode.TRANSFER }
    return if (category ==
        null
    ) {
        stringResource(R.string.add_when, day, state.timeLabel)
    } else {
        stringResource(R.string.add_when_category, day, state.timeLabel, category)
    }
}

private fun instrumentLabel(i: Instrument): Int = when (i) {
    Instrument.CASH -> R.string.instrument_cash
    Instrument.DEBIT_CARD -> R.string.instrument_debit_card
    Instrument.CREDIT_CARD -> R.string.instrument_credit_card
    Instrument.UPI -> R.string.instrument_upi
    Instrument.NETBANKING -> R.string.instrument_netbanking
    Instrument.AUTO_DEBIT -> R.string.instrument_auto_debit
}

private fun whyLabel(w: Why): Int = when (w) {
    Why.PLANNED -> R.string.why_planned
    Why.IMPULSE -> R.string.why_impulse
    Why.SOCIAL -> R.string.why_social
    Why.EMERGENCY -> R.string.why_emergency
}
