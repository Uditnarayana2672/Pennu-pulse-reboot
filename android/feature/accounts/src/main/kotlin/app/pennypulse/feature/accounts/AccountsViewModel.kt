package app.pennypulse.feature.accounts

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.accounts.ArchiveAccountAction
import app.pennypulse.core.actions.accounts.CreateAccountAction
import app.pennypulse.core.actions.accounts.DeleteAccountAction
import app.pennypulse.core.actions.accounts.RestoreAccountAction
import app.pennypulse.core.actions.accounts.UpdateAccountAction
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.accounts.AccountProblem
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.result.KeyedProblem
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountForm(
    val id: String? = null,
    val name: String = "",
    val icon: String = "tabler:building-bank",
    val type: String = "bank",
    val balance: String = "",
    val originalBalance: Long? = null,
    val archived: Boolean = false,
    val query: String = "",
    val error: String? = null,
    val errorResource: Int? = null,
    /** Fills [errorResource]'s placeholders (an account rule's arguments, e.g. how many transactions point at it). */
    val errorArgs: List<String> = emptyList(),
    /** "Delete this account?" is showing; [AccountsViewModel.delete] only runs while it is. */
    val confirmDelete: Boolean = false,
    /** Where entries go when they don't say an account (Charan's home item 12). */
    val primary: Boolean = false,
)

data class AccountsUiState(
    val items: List<AccountWithBalance> = emptyList(),
    val form: AccountForm? = null,
    val choices: List<IconChoice> = emptyList(),
    val catalog: List<IconChoice> = emptyList(),
    val busy: Boolean = false,
    val loadError: String? = null,
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accounts: AccountReader,
    private val actions: ActionExecutor,
    private val icons: IconCatalogRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val items = MutableStateFlow<List<AccountWithBalance>>(emptyList())
    private val form = MutableStateFlow(restoreForm())
    private val choices = MutableStateFlow<List<IconChoice>>(emptyList())
    private val catalog = MutableStateFlow<List<IconChoice>>(emptyList())
    private val busy = MutableStateFlow(false)
    private val loadError = MutableStateFlow<String?>(null)
    private val created = Channel<String>(Channel.BUFFERED)
    val createdEvents = created.receiveAsFlow()
    val state = combine(
        combine(items, form, choices, catalog) { i, f, c, all -> AccountsUiState(i, f, c, all) },
        busy,
        loadError,
    ) { s, b, e -> s.copy(busy = b, loadError = e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState(form = form.value))

    init {
        viewModelScope.launch {
            try {
                accounts.observeAccountsWithBalances().collect { items.value = it }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                loadError.value = e.message
            }
        }
        searchIcons(form.value?.query.orEmpty())
        viewModelScope.launch {
            try {
                catalog.value = icons.all()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                loadError.value = e.message ?: ""
            }
        }
    }

    private fun restoreForm(): AccountForm? {
        if (saved.get<Boolean>("open") != true) return null
        return AccountForm(
            saved["id"], saved["name"] ?: "", saved["icon"] ?: "tabler:building-bank",
            saved["type"] ?: "bank", saved["balance"] ?: "", saved["original"],
            saved["archived"] ?: false, saved["query"] ?: "", saved["error"], saved["errorResource"],
            saved.get<ArrayList<String>>("errorArgs").orEmpty(), saved["confirmDelete"] ?: false, saved["primary"] ?: false,
        )
    }

    private fun put(f: AccountForm?) {
        form.value = f
        saved["open"] = f != null
        saved["id"] = f?.id
        saved["name"] = f?.name
        saved["icon"] = f?.icon
        saved["type"] = f?.type
        saved["balance"] = f?.balance
        saved["original"] = f?.originalBalance
        saved["archived"] = f?.archived
        saved["query"] = f?.query
        saved["error"] = f?.error
        saved["errorResource"] = f?.errorResource
        saved["errorArgs"] = f?.errorArgs?.let(::ArrayList)
        saved["confirmDelete"] = f?.confirmDelete
        saved["primary"] = f?.primary
    }

    fun openNew() {
        if (!busy.value) {
            // The first account becomes primary unless the person says otherwise: entries always have somewhere to go.
            put(AccountForm(primary = items.value.none { it.account.isPrimary }))
            searchIcons("")
        }
    }

    fun openEdit(item: AccountWithBalance) {
        if (busy.value) return
        val a = item.account
        put(
            AccountForm(
                a.id,
                a.name,
                a.icon ?: "tabler:dots",
                a.type,
                MoneyInput.rupees(item.balanceMinor),
                item.balanceMinor,
                a.isArchived,
                primary = a.isPrimary,
            ),
        )
        searchIcons("")
    }

    fun close() {
        if (!busy.value) put(null)
    }

    private fun edit(change: (AccountForm) -> AccountForm) {
        if (!busy.value) form.value?.let { put(change(it)) }
    }

    fun name(v: String) = edit { it.copy(name = v) }
    fun balance(v: String) = edit { it.copy(balance = v) }
    fun type(v: String) = edit { it.copy(type = v) }
    fun icon(v: String) = edit { it.copy(icon = v) }
    fun primary(v: Boolean) = edit { it.copy(primary = v) }

    fun searchIcons(query: String) {
        edit { it.copy(query = query) }
        viewModelScope.launch {
            try {
                val result = icons.search(query, null)
                if (query == form.value?.query.orEmpty()) choices.value = result
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                form.value?.let {
                    put(it.copy(error = e.message, errorResource = if (e.message == null) R.string.accounts_action_failed else null))
                }
            }
        }
    }

    fun save() {
        val f = form.value ?: return
        if (busy.value) return
        if (f.name.isBlank()) {
            put(f.copy(errorResource = R.string.name_required))
            return
        }
        val amount = try {
            MoneyInput.correction(f.balance, f.originalBalance)
        } catch (_: IllegalArgumentException) {
            put(f.copy(errorResource = R.string.balance_invalid))
            return
        } catch (_: ArithmeticException) {
            put(f.copy(errorResource = R.string.balance_invalid))
            return
        }
        val draft = AccountDraft(f.id, f.name, f.icon, f.type, amount, primary = f.primary.takeUnless { f.archived })
        perform<String>(if (f.id == null) CreateAccountAction.NAME else UpdateAccountAction.NAME, draft) { id ->
            put(null)
            if (f.id == null) created.send(id)
        }
    }

    fun archiveOrRestore() {
        val f = form.value ?: return
        val id = f.id ?: return
        perform<Unit>(if (f.archived) RestoreAccountAction.NAME else ArchiveAccountAction.NAME, id) { put(null) }
    }

    /** The "Delete account" button asks first: it only opens "Delete this account?" (the same question entries get). */
    fun askDelete() {
        val f = form.value ?: return
        if (f.id != null && !busy.value) put(f.copy(confirmDelete = true))
    }

    /** "No": back to the form, nothing deleted. */
    fun keep() {
        if (!busy.value) form.value?.let { put(it.copy(confirmDelete = false)) }
    }

    /** "Yes". Runs only while the question is showing; that dialog is the confirmation the executor needs. */
    fun delete() {
        val f = form.value?.takeIf { it.confirmDelete } ?: return
        val id = f.id ?: return
        perform<Unit>(DeleteAccountAction.NAME, id, ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)) { put(null) }
    }

    /** Every write goes through the executor (S1-C2). A refusal keeps the form and its fields, so the user can fix and retry. */
    private fun <O> perform(
        name: ActionName,
        input: Any,
        ctx: ActionContext = ActionContext.MANUAL,
        onOk: suspend (O) -> Unit,
    ) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                when (val result = actions.run<O>(name, input, ctx)) {
                    is PennyResult.Ok -> onOk(result.value)
                    is PennyResult.Err -> form.value?.let { put(it.withProblem(result.error)) }
                }
            } finally {
                busy.value = false
            }
        }
    }
}

/** An account rule's own words (the same the repository used to throw); anything else is "Could not update this account". */
internal fun AccountForm.withProblem(error: PennyError): AccountForm {
    val fields = (error as? PennyError.Validation)?.fields.orEmpty()
    val problem = AccountProblem.fromKey(fields[AccountProblem.FIELD])
    val args = generateSequence(0) { it + 1 }.map { fields[KeyedProblem.argKey(AccountProblem.FIELD, it)] }.takeWhile { it != null }
    return copy(
        error = null,
        errorResource = problem?.let(::problemText) ?: R.string.accounts_action_failed,
        errorArgs = args.filterNotNull().toList(),
        confirmDelete = false, // a refused delete (e.g. "12 transactions still point at this account") shows its words on the form
    )
}

@StringRes
internal fun problemText(problem: AccountProblem): Int =
    when (problem) {
        AccountProblem.NAME_REQUIRED -> R.string.account_name_required
        AccountProblem.TYPE_NOT_OFFERED -> R.string.account_type_not_offered
        AccountProblem.OPENING_BALANCE_REQUIRED -> R.string.account_opening_balance_required
        AccountProblem.NAME_TAKEN -> R.string.account_name_taken
        AccountProblem.DEFAULT_TAKEN -> R.string.account_default_taken
        AccountProblem.IN_USE -> R.string.account_in_use
        AccountProblem.NOT_FOUND -> R.string.account_not_found
    }
