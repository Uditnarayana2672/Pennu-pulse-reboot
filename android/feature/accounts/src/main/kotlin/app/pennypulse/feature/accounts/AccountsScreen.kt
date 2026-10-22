package app.pennypulse.feature.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.ui.components.*
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.core.ui.theme.tightLine
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.math.BigInteger

@Composable
fun AccountsRoute(onBack: () -> Unit, onCreated: ((String) -> Unit)? = null, startNew: Boolean = false) {
    val vm: AccountsViewModel = hiltViewModel()
    var startHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startNew) {
        if (startNew && !startHandled) {
            startHandled = true
            vm.openNew()
        }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val created by rememberUpdatedState(onCreated)
    LaunchedEffect(vm) { vm.createdEvents.collect { created?.invoke(it) } }
    AccountsContent(
        state,
        AccountsActions(
            onBack, vm::openNew, vm::openEdit, vm::close, vm::name, vm::balance,
            vm::type, vm::icon, vm::searchIcons, vm::save, vm::archiveOrRestore, vm::delete,
        ),
    )
}

class AccountsActions(
    val back: () -> Unit = {},
    val new: () -> Unit = {},
    val open: (AccountWithBalance) -> Unit = {},
    val close: () -> Unit = {},
    val name: (String) -> Unit = {},
    val balance: (String) -> Unit = {},
    val type: (String) -> Unit = {},
    val icon: (String) -> Unit = {},
    val query: (String) -> Unit = {},
    val save: () -> Unit = {},
    val archive: () -> Unit = {},
    val delete: () -> Unit = {},
)

@Composable
fun AccountsContent(state: AccountsUiState, actions: AccountsActions) {
    val c = PennyTheme.colors
    val s = PennyTheme.spacing
    ProvideIcons(IconResolver(state.catalog)) {
        Box(Modifier.fillMaxSize().background(c.bg)) {
            Column(Modifier.fillMaxSize()) {
                PennyTopBar(stringResource(R.string.accounts_title), actions.back) {
                    OutlineAction(stringResource(R.string.new_action), "plus", { if (!state.busy) actions.new() })
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(s.s14),
                    verticalArrangement = Arrangement.spacedBy(s.s12),
                ) {
                    val active = state.items.filterNot { it.account.isArchived }
                    PennyCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(start = s.s16, end = s.s16, top = s.s18, bottom = s.s15)) {
                            BasicText(
                                stringResource(R.string.across_accounts).uppercase(java.util.Locale.ROOT),
                                style = PennyTheme.type.s105.copy(letterSpacing = 0.08.em).colored(c.muted),
                            )
                            val total = active.fold(BigInteger.ZERO) { sum, item -> sum + BigInteger.valueOf(item.balanceMinor) }
                            // Aggregate in an unbounded integer so multiple valid accounts cannot overflow the header.
                            BasicText(
                                formatTotal(total),
                                style = PennyTheme.type.s38.medium().copy(letterSpacing = (-0.02).em),
                                modifier = Modifier.padding(top = s.s7).tightLine(PennyTheme.type.s38, 1.05f),
                            )
                            BasicText(
                                stringResource(R.string.account_count, active.size),
                                style = PennyTheme.type.s115.colored(c.muted),
                                modifier = Modifier.padding(top = s.s6),
                            )
                        }
                    }
                    state.loadError?.let { BasicText(it.ifBlank { stringResource(R.string.action_failed) }, style = PennyTheme.type.s125) }
                    if (state.items.isEmpty()) {
                        BasicText(stringResource(R.string.empty_accounts), style = PennyTheme.type.s135, modifier = Modifier.padding(vertical = s.s12))
                        PennyButton(stringResource(R.string.add_account), actions.new, enabled = !state.busy)
                    } else {
                        PennyCard(Modifier.fillMaxWidth(), radius = PennyTheme.radii.r13) {
                            Column {
                                state.items.sortedBy { it.account.isArchived }.forEachIndexed { index, item ->
                                    if (index > 0) RowDivider()
                                    AccountRow(item) { if (!state.busy) actions.open(item) }
                                }
                            }
                        }
                    }
                    BasicText(
                        stringResource(R.string.accounts_footer),
                        style = PennyTheme.type.s115.colored(c.muted).leading(1.5f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = s.s4),
                    )
                }
            }
            state.form?.let { AccountSheet(it, state, actions) }
        }
    }
}

private fun formatTotal(minor: BigInteger): String {
    val rupees = minor.abs().add(BigInteger.valueOf(50)).divide(BigInteger.valueOf(100)).toString()
    val tail = rupees.takeLast(3)
    val head = rupees.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return (if (minor.signum() < 0) "-₹" else "₹") + if (head.isEmpty()) tail else "$head,$tail"
}

@Composable
private fun AccountRow(item: AccountWithBalance, click: () -> Unit) {
    val s = PennyTheme.spacing
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 58.5.dp,
        ).alpha(if (item.account.isArchived) 0.45f else 1f).clickable(onClick = click).padding(horizontal = s.s13, vertical = s.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(s.s11),
    ) {
        IconTile(glyph = "", size = 34.dp, radius = PennyTheme.radii.r10, content = { TokenIcon(item.account.icon ?: "tabler:dots") })
        Column(Modifier.weight(1f)) {
            BasicText(item.account.name, style = PennyTheme.type.s125)
            BasicText(
                if (item.account.isArchived) {
                    stringResource(R.string.archived)
                } else if (item.transactionCount ==
                    0
                ) {
                    stringResource(R.string.nothing_logged)
                } else {
                    stringResource(R.string.transaction_count, item.transactionCount)
                },
                style = PennyTheme.type.s105.colored(c.muted),
                modifier = Modifier.padding(top = s.s1),
            )
        }
        BasicText(
            MoneyFormatter.format(Money(item.balanceMinor)),
            style = PennyTheme.type.s135.colored(if (item.balanceMinor < 0) c.neg else c.ink),
        )
    }
}

@Composable
private fun AccountSheet(form: AccountForm, state: AccountsUiState, actions: AccountsActions) {
    val s = PennyTheme.spacing
    val c = PennyTheme.colors
    val allowed = !state.busy
    BackHandler { if (allowed) actions.close() }
    PennySheet(onDismiss = { if (allowed) actions.close() }) {
        BasicText(
            stringResource(
                if (form.id ==
                    null
                ) {
                    R.string.new_account
                } else {
                    R.string.edit_account
                },
            ),
            style = PennyTheme.type.s15.medium(),
            modifier = Modifier.padding(horizontal = s.s20).padding(bottom = s.s12),
        )
        RowDivider(color = c.dividerSoft)
        Column(Modifier.padding(horizontal = s.s20).padding(top = s.s14, bottom = s.s26), verticalArrangement = Arrangement.spacedBy(s.s14)) {
            Column(verticalArrangement = Arrangement.spacedBy(s.s7)) {
                FieldLabel(stringResource(R.string.name_label), bottomSpace = 0.dp)
                AccountTextField(
                    form.name,
                    {
                        if (allowed) actions.name(it)
                    },
                    placeholder = stringResource(
                        R.string.name_placeholder,
                    ),
                    contentDescription = stringResource(R.string.name_label),
                    enabled = allowed,
                    style = PennyTheme.type.s15,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(s.s7)) {
                FieldLabel(stringResource(if (form.id == null) R.string.opening_balance else R.string.balance_label), bottomSpace = 0.dp)
                AccountTextField(
                    form.balance,
                    {
                        if (allowed) actions.balance(it)
                    },
                    placeholder = stringResource(
                        R.string.zero,
                    ),
                    keyboardType = KeyboardType.Decimal,
                    contentDescription = stringResource(
                        R.string.balance_label,
                    ),
                    enabled = allowed,
                    style = PennyTheme.type.s17,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(s.s7)) {
                FieldLabel(stringResource(R.string.type_label), bottomSpace = 0.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(s.s6)) {
                    listOf("cash" to R.string.cash, "bank" to R.string.bank, "wallet" to R.string.wallet).forEach { (type, label) ->
                        PennyChip(stringResource(label), form.type == type, { if (allowed) actions.type(type) })
                    }
                }
            }
            if (form.name.trim().equals(
                    "debit card",
                    ignoreCase = true,
                )
            ) {
                BasicText(stringResource(R.string.debit_warning), style = PennyTheme.type.s115.colored(c.mutedDim))
            }
            Column(verticalArrangement = Arrangement.spacedBy(s.s7)) {
                FieldLabel(stringResource(R.string.icon_label), bottomSpace = 0.dp)
                IconPicker(form.query, { if (allowed) actions.query(it) }, state.choices, form.icon, { if (allowed) actions.icon(it) })
            }
            val error = form.errorResource?.let { stringResource(it) } ?: form.error
            error?.let {
                BasicText(
                    it,
                    style = PennyTheme.type.s125.leading(1.45f),
                    modifier = Modifier.fillMaxWidth().pennyBorder(c.hairlineStrong, RoundedCornerShape(PennyTheme.radii.r10)).padding(s.s12),
                )
            }
            PennyButton(
                stringResource(if (state.busy) R.string.saving else R.string.save_account),
                actions.save,
                Modifier.fillMaxWidth(),
                enabled = allowed,
                size = ButtonSize.Compact,
            )
            if (form.id != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(s.s8)) {
                    PennyButton(
                        stringResource(if (form.archived) R.string.restore_action else R.string.archive_action),
                        actions.archive,
                        Modifier.weight(1f),
                        enabled = allowed,
                        style = ButtonStyle.Secondary,
                        size = ButtonSize.Compact,
                    )
                    PennyButton(
                        stringResource(R.string.delete_action),
                        actions.delete,
                        Modifier.weight(1f),
                        enabled = allowed,
                        style = ButtonStyle.Secondary,
                        size = ButtonSize.Compact,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    contentDescription: String,
    enabled: Boolean,
    style: TextStyle,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val c = PennyTheme.colors
    val s = PennyTheme.spacing
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    BasicTextField(
        value, onValueChange,
        modifier = Modifier.fillMaxWidth().semantics { this.contentDescription = contentDescription },
        enabled = enabled, singleLine = true, textStyle = style,
        cursorBrush = SolidColor(c.ink), keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairlineMedium, shape).padding(s.s12)) {
                if (value.isEmpty()) BasicText(placeholder, style = style.colored(c.mutedDim))
                inner()
            }
        },
    )
}
