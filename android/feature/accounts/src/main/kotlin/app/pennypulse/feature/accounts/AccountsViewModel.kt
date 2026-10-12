package app.pennypulse.feature.accounts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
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
class AccountsViewModel internal constructor(
    private val repository: AccountsStore,
    private val icons: IconCatalogRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    @Inject constructor(repository: AccountRepository, icons: IconCatalogRepository, saved: SavedStateHandle) :
        this(RepositoryAccountsStore(repository), icons, saved)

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
                repository.observeAccountsWithBalances().collect { items.value = it }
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
    }

    fun openNew() {
        if (!busy.value) {
            put(AccountForm())
            searchIcons("")
        }
    }

    fun openEdit(item: AccountWithBalance) {
        if (busy.value) return
        val a = item.account
        put(AccountForm(a.id, a.name, a.icon ?: "tabler:dots", a.type, MoneyInput.rupees(item.balanceMinor), item.balanceMinor, a.isArchived))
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
                    put(it.copy(error = e.message, errorResource = if (e.message == null) R.string.action_failed else null))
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
        perform {
            val id = repository.save(f.id, f.name, f.icon, f.type, amount)
            put(null)
            if (f.id == null) created.send(id)
        }
    }

    fun archiveOrRestore() {
        val f = form.value ?: return
        val id = f.id ?: return
        perform {
            if (f.archived) repository.restoreAccount(id) else repository.archiveAccount(id)
            put(null)
        }
    }

    fun delete() {
        val id = form.value?.id ?: return
        perform {
            repository.deleteAccount(id)
            put(null)
        }
    }

    private fun perform(action: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                form.value?.let { put(it.copy(error = e.message, errorResource = if (e.message == null) R.string.action_failed else null)) }
            } finally {
                busy.value = false
            }
        }
    }
}
