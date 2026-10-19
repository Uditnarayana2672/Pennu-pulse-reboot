package app.pennypulse.feature.records

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.RecordsData
import app.pennypulse.core.data.budget.RecordsRepository
import app.pennypulse.core.data.budget.SaveSummary
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.budget.TxnEdit
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.RecordRow
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.CategoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The sheet's edit mode (S-RE-8). [bucket] and [why] are final values; changing the category resets them to the new default. */
data class EditForm(
    val id: String,
    val isTransfer: Boolean,
    val isIncome: Boolean,
    val amount: String,
    val categoryId: String?,
    val originalCategoryId: String?,
    val date: LocalDate,
    val note: String,
    val merchant: String,
    val bucket: Bucket?,
    val why: Why?,
    val accountId: String?,
    val amountError: Boolean = false,
)

data class RecordsUiState(
    val data: RecordsData? = null,
    val selected: RecordRow? = null,
    val edit: EditForm? = null,
    val confirmDelete: Boolean = false,
    val expenseCategories: List<Category> = emptyList(),
    val incomeCategories: List<Category> = emptyList(),
    val accounts: List<AccountWithBalance> = emptyList(),
    val today: LocalDate = LocalDate.EPOCH,
    val busy: Boolean = false,
)

sealed interface RecordsEffect {
    data object Updated : RecordsEffect

    data class Deleted(val transfer: Boolean) : RecordsEffect

    data class Duplicated(val summary: SaveSummary) : RecordsEffect

    data class Failed(val message: String?) : RecordsEffect
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class RecordsViewModel @Inject constructor(
    private val budget: BudgetRepository,
    records: RecordsRepository,
    private val transactions: TransactionRepository,
    categories: CategoryRepository,
    accountsRepo: AccountRepository,
    private val clock: java.time.Clock,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val periodId = MutableStateFlow<String?>(saved["period"])
    private val selectedId = MutableStateFlow<String?>(saved["selected"])
    private val edit = MutableStateFlow<EditForm?>(null)
    private val confirmDelete = MutableStateFlow(false)
    private val busy = MutableStateFlow(false)
    private val effects = Channel<RecordsEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private val data = periodId.filterNotNull().flatMapLatest { records.observe(it) }
    private val lookups =
        combine(categories.observe(CategoryKind.EXPENSE), categories.observe(CategoryKind.INCOME), accountsRepo.observeAccountsWithBalances()) { e, i, a ->
            Triple(
                AddRules.picker(e),
                AddRules.picker(i),
                a.filter { !it.account.isArchived },
            )
        }

    val state = combine(data, selectedId, edit, combine(confirmDelete, busy) { c, b -> c to b }, lookups) { d, sel, ed, flags, look ->
        RecordsUiState(
            data = d,
            selected = sel?.let { id -> d?.model?.days?.firstNotNullOfOrNull { day -> day.rows.firstOrNull { it.txn.id == id } } },
            edit = ed, confirmDelete = flags.first, expenseCategories = look.first, incomeCategories = look.second, accounts = look.third,
            today = LocalDate.now(clock), busy = flags.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordsUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { runCatching { budget.prepareCurrent() }.onSuccess { if (periodId.value == null) select(it) } }
    }

    private fun select(id: String) {
        periodId.value = id
        saved["period"] = id
    }

    fun previous() {
        val id = periodId.value ?: return
        viewModelScope.launch { budget.previousPeriodId(id)?.let(::select) }
    }

    fun next() {
        val id = periodId.value ?: return
        viewModelScope.launch { budget.nextPeriodId(id)?.let(::select) }
    }

    fun open(id: String) {
        selectedId.value = id
        saved["selected"] = id
        edit.value = null
        confirmDelete.value = false
    }

    fun close() {
        selectedId.value = null
        saved["selected"] = null
        edit.value = null
        confirmDelete.value = false
    }

    fun startEdit() {
        val row = state.value.selected ?: return
        val t = row.txn
        edit.value = EditForm(
            id = t.id, isTransfer = row.isTransfer, isIncome = t.direction == "in", amount = Keypad.minorToPlain(t.amount.minor),
            categoryId = t.categoryId, originalCategoryId = t.categoryId, date = t.occurredOn, note = t.note.orEmpty(), merchant = t.merchant.orEmpty(),
            bucket = t.bucket?.let(Bucket::parse), why = t.why?.let { w -> Why.entries.firstOrNull { it.stored == w } }, accountId = t.accountId,
        )
    }

    fun cancelEdit() {
        edit.value = null
    }

    private fun update(change: (EditForm) -> EditForm) {
        edit.value = edit.value?.let(change)
    }

    fun setAmount(text: String) = update { it.copy(amount = OnboardingRules.sanitizeIncomeInput(text), amountError = false) }

    fun setCategory(c: Category) = update {
        // A new category brings its own default bucket (the + page does the same); "why" survives only on WANTS.
        it.copy(categoryId = c.id, bucket = c.bucket ?: it.bucket, why = it.why.takeIf { _ -> c.bucket == Bucket.WANTS })
    }

    fun setDate(d: LocalDate) = update { it.copy(date = d) }

    fun setNote(v: String) = update { it.copy(note = v.take(MAX_TEXT)) }

    fun setMerchant(v: String) = update { it.copy(merchant = v.take(MAX_TEXT)) }

    fun setBucket(b: Bucket) = update { it.copy(bucket = b, why = it.why.takeIf { _ -> b == Bucket.WANTS }) }

    fun setWhy(w: Why) = update { it.copy(why = w.takeUnless { _ -> it.why == w }) }

    fun setAccount(id: String?) = update { it.copy(accountId = id) }

    fun saveEdit() {
        val f = edit.value ?: return
        val amount = (ExpressionEvaluator.evaluate(f.amount) as? ExpressionResult.Ok)?.amount?.takeIf { it.minor > 0 }
        if (amount == null) {
            update { it.copy(amountError = true) }
            return
        }
        perform {
            transactions.edit(
                f.id,
                TxnEdit(amount, f.categoryId, f.date, f.note, f.merchant, f.bucket, f.why, f.accountId),
            )
            edit.value = null
            effects.send(RecordsEffect.Updated)
        }
    }

    fun askDelete() {
        confirmDelete.value = true
    }

    fun keep() {
        confirmDelete.value = false
    }

    fun delete() {
        val row = state.value.selected ?: return
        perform {
            transactions.delete(row.txn.id)
            close()
            effects.send(RecordsEffect.Deleted(row.isTransfer))
        }
    }

    fun duplicate() {
        val row = state.value.selected ?: return
        if (row.isTransfer) return // C-24: the button is not offered; this is the backstop
        perform {
            val summary = transactions.duplicate(row.txn.id)
            close()
            effects.send(RecordsEffect.Duplicated(summary))
        }
    }

    private fun perform(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                effects.send(RecordsEffect.Failed(e.message))
            } finally {
                busy.value = false
            }
        }
    }

    private companion object {
        const val MAX_TEXT = 120
    }
}
