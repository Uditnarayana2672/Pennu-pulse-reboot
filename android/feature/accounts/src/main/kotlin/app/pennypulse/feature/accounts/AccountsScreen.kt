package app.pennypulse.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pennypulse.core.ui.components.*
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.tightLine
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.math.BigInteger

/**
 * "New account" opened in place from the logger's account picker (P7 §0.4.3): only the dialog shows; [onCreated] gets the new id so
 * the picker's side selects it, [onDismiss] runs when it closes unsaved.
 */
@Composable
fun NewAccountDialog(onCreated: (String) -> Unit, onDismiss: () -> Unit) {
    val vm: AccountsViewModel = hiltViewModel(key = "new-account-dialog")
    LaunchedEffect(Unit) { vm.openNew() }
    val state by vm.state.collectAsStateWithLifecycle()
    val created by rememberUpdatedState(onCreated)
    LaunchedEffect(vm) { vm.createdEvents.collect { created(it) } }
    state.form?.takeIf { it.id == null }?.let { form ->
        ProvideIcons(IconResolver(state.catalog)) {
            AccountDialog(
                form,
                state,
                AccountsActions(
                    close = {
                        vm.close()
                        onDismiss()
                    },
                    name = vm::name,
                    balance = vm::balance,
                    icon = vm::icon,
                    query = vm::searchIcons,
                    save = vm::save,
                ),
            )
        }
    }
}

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
            vm::type, vm::icon, vm::searchIcons, vm::save, vm::archiveOrRestore, vm::delete, vm::askDelete, vm::keep, vm::primary,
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
    /** "Yes" in "Delete this account?". */
    val delete: () -> Unit = {},
    /** The "Delete account" button: opens the question. */
    val askDelete: () -> Unit = {},
    /** "No" in the question. */
    val keep: () -> Unit = {},
    val primary: (Boolean) -> Unit = {},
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
                    state.loadError?.let { BasicText(it.ifBlank { stringResource(R.string.accounts_action_failed) }, style = PennyTheme.type.s125) }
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
            state.form?.let { AccountDialog(it, state, actions) }
            state.form?.takeIf { it.confirmDelete }?.let { DeleteAccountDialog(it, actions) }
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
                } else if (item.account.isPrimary) {
                    stringResource(R.string.primary_with_count, item.transactionCount)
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

/**
 * New / Edit account (P7 §0.4.3): a dialog near the top with Name (autofocused when new), Current balance (₹, decimal keyboard) and Icon
 * (search + two sideways rows), then Save account. Editing keeps archive / restore and delete. A changed balance writes a new
 * anchor (S-AC-4); the type is no longer asked (new accounts are `bank`, edits keep theirs).
 */
@Composable
private fun AccountDialog(form: AccountForm, state: AccountsUiState, actions: AccountsActions) {
    val s = PennyTheme.spacing
    val allowed = !state.busy
    val close = { if (allowed) actions.close() }
    val title = stringResource(if (form.id == null) R.string.new_account else R.string.edit_account)
    val nameFocus = remember { FocusRequester() }
    if (form.id == null) LaunchedEffect(Unit) { runCatching { nameFocus.requestFocus() } }
    PennyDialog(title, close) {
        DialogHeader(title, close, subtitle = stringResource(R.string.account_dialog_sub))
        DialogLabel(stringResource(R.string.name_label))
        DialogInput(
            form.name,
            { if (allowed) actions.name(it) },
            contentDescription = stringResource(R.string.name_label),
            placeholder = stringResource(R.string.name_placeholder),
            focusRequester = nameFocus,
        )
        if (form.name.trim().equals("debit card", ignoreCase = true)) {
            BasicText(
                stringResource(R.string.debit_warning),
                style = PennyTheme.type.s11.colored(PennyTheme.colors.mutedDim),
                modifier = Modifier.padding(top = s.s7),
            )
        }
        DialogLabel(stringResource(R.string.balance_label), Modifier.padding(top = s.s14))
        DialogInput(
            form.balance,
            { if (allowed) actions.balance(it) },
            contentDescription = stringResource(R.string.balance_label),
            placeholder = stringResource(R.string.zero),
            keyboardType = KeyboardType.Decimal,
            prefix = "₹",
        )
        DialogLabel(stringResource(R.string.icon_label), Modifier.padding(top = s.s14))
        IconPicker(
            form.query,
            { if (allowed) actions.query(it) },
            state.choices,
            form.icon,
            { if (allowed) actions.icon(it) },
            placeholder = stringResource(R.string.account_icon_hint),
        )
        if (!form.archived) PrimaryRow(form.primary) { if (allowed) actions.primary(it) }
        val error = form.errorResource?.let { stringResource(it, *form.errorArgs.toTypedArray()) } ?: form.error
        error?.let { ErrorLine(it) }
        PennyButton(
            stringResource(if (state.busy) R.string.saving else R.string.save_account),
            actions.save,
            Modifier.fillMaxWidth().padding(top = s.s16),
            enabled = allowed,
            size = ButtonSize.Compact,
            radius = PennyTheme.radii.r11,
        )
        if (form.id != null) {
            Row(Modifier.padding(top = s.s9), horizontalArrangement = Arrangement.spacedBy(s.s9)) {
                PennyButton(
                    stringResource(if (form.archived) R.string.restore_action else R.string.archive_action),
                    actions.archive,
                    Modifier.weight(1f),
                    enabled = allowed,
                    style = ButtonStyle.Quiet,
                    size = ButtonSize.Compact,
                    radius = PennyTheme.radii.r11,
                )
                PennyButton(
                    stringResource(R.string.delete_action),
                    actions.askDelete,
                    Modifier.weight(1f),
                    enabled = allowed,
                    style = ButtonStyle.Quiet,
                    size = ButtonSize.Compact,
                    radius = PennyTheme.radii.r11,
                )
            }
        }
    }
}

/** "Primary account": entries that don't say an account go here (Charan's home item 12). Only one account is primary. */
@Composable
private fun PrimaryRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    val s = PennyTheme.spacing
    val label = stringResource(R.string.primary_label)
    Row(Modifier.fillMaxWidth().padding(top = s.s14), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(label, style = PennyTheme.type.s125)
            BasicText(
                stringResource(R.string.primary_hint),
                style = PennyTheme.type.s105.colored(PennyTheme.colors.muted),
                modifier = Modifier.padding(top = s.s1),
            )
        }
        PennySwitch(checked, onChange, contentDescription = label)
    }
}

/** "Delete this account?" over the account's name; No closes only the question, Yes soft-deletes (refused while transactions point at it). */
@Composable
private fun DeleteAccountDialog(form: AccountForm, actions: AccountsActions) {
    PennyConfirmDialog(
        glyph = "trash",
        title = stringResource(R.string.account_confirm_delete_title),
        summary = form.name.trim(),
        no = stringResource(R.string.account_confirm_delete_no),
        yes = stringResource(R.string.account_confirm_delete_yes),
        onNo = actions.keep,
        onYes = actions.delete,
    )
}
