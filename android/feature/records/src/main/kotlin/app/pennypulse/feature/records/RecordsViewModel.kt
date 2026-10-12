package app.pennypulse.feature.records

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.records.EditChoices
import app.pennypulse.core.data.records.RecordsData
import app.pennypulse.core.data.records.RecordsRepository
import app.pennypulse.core.data.records.TxnDetail
import app.pennypulse.core.data.records.TxnEdit
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.records.TxnDirection
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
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

/** The edit form (S-RE-8). Text fields hold what the user typed; [amount] is parsed only on save. */
data class EditForm(
    val amount: String,
    val categoryId: String?,
    val date: LocalDate,
    val note: String,
    val merchant: String,
    val accountId: String?,
    val bucket: Bucket?,
    val choices: EditChoices,
    val amountError: Boolean = false,
)

data class RecordsUiState(
    val data: RecordsData? = null,
    val today: LocalDate = LocalDate.EPOCH,
    val detail: TxnDetail? = null,
    val edit: EditForm? = null,
    val busy: Boolean = false,
)

sealed interface RecordsEffect {
    data object Updated : RecordsEffect

    data class Deleted(val transfer: Boolean) : RecordsEffect

    data class Duplicated(val amount: Money, val categoryName: String?) : RecordsEffect

    data class Failed(val message: String?) : RecordsEffect
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class RecordsViewModel @Inject constructor(
    private val repo: RecordsRepository,
    private val budget: BudgetRepository,
    private val clock: Clock,
    val zone: ZoneId,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val periodId = MutableStateFlow<String?>(saved["period"])
    private val detail = MutableStateFlow<TxnDetail?>(null)
    private val edit = MutableStateFlow<EditForm?>(null)
    private val busy = MutableStateFlow(false)
    private val effects = Channel<RecordsEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private val data = periodId.filterNotNull().flatMapLatest { repo.observe(it) }

    val state = combine(data, detail, edit, busy) { d, t, e, b -> RecordsUiState(d, LocalDate.now(clock), t, e, b) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordsUiState())

    init {
        refresh()
        saved.get<String>("txn")?.let(::open)
    }

    fun refresh() {
        viewModelScope.launch {
            runCatching { budget.prepareCurrent() }.onSuccess { current -> if (periodId.value == null) select(current) }
        }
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
        saved["txn"] = id
        edit.value = null
        viewModelScope.launch { detail.value = repo.detail(id) }
    }

    fun close() {
        saved.remove<String>("txn")
        detail.value = null
        edit.value = null
    }

    fun startEdit() {
        val d = detail.value ?: return
        viewModelScope.launch {
            edit.value = EditForm(
                amount = Keypad.minorToPlain(d.amount.minor),
                categoryId = d.categoryId,
                date = d.occurredOn,
                note = d.note.orEmpty(),
                merchant = d.merchant.orEmpty(),
                accountId = d.accountId,
                bucket = d.bucket,
                choices = repo.editChoices(d.direction),
            )
        }
    }

    fun cancelEdit() {
        edit.value = null
    }

    fun setAmount(text: String) = update { it.copy(amount = text.filter { c -> c.isDigit() || c == '.' }.take(MAX_AMOUNT_CHARS), amountError = false) }

    fun setCategory(id: String) = update { it.copy(categoryId = id) }

    fun setDate(date: LocalDate) = update { it.copy(date = date) }

    fun setNote(text: String) = update { it.copy(note = text) }

    fun setMerchant(text: String) = update { it.copy(merchant = text) }

    fun setAccount(id: String?) = update { it.copy(accountId = id) }

    fun setBucket(bucket: Bucket) = update { it.copy(bucket = bucket) }

    private fun update(change: (EditForm) -> EditForm) {
        edit.value = edit.value?.let(change)
    }

    fun saveEdit() {
        val d = detail.value ?: return
        val f = edit.value ?: return
        val amount = (ExpressionEvaluator.evaluate(f.amount) as? ExpressionResult.Ok)?.amount?.takeIf { it.minor > 0 }
        if (amount == null) {
            update { it.copy(amountError = true) }
            return
        }
        val transfer = d.direction == TxnDirection.TRANSFER
        val change = TxnEdit(
            amount = amount.takeIf { it != d.amount },
            categoryId = f.categoryId.takeIf { !transfer && it != d.categoryId },
            date = f.date.takeIf { it != d.occurredOn },
            note = f.note.takeIf { it != d.note.orEmpty() },
            merchant = f.merchant.takeIf { !transfer && it != d.merchant.orEmpty() },
            bucket = f.bucket.takeIf { !transfer && d.direction == TxnDirection.OUT && it != d.bucket },
            accountId = f.accountId.takeIf { !transfer && it != d.accountId },
            clearAccount = !transfer && f.accountId == null && d.accountId != null,
        )
        perform {
            repo.update(d.id, change)
            edit.value = null
            detail.value = repo.detail(d.id)
            effects.send(RecordsEffect.Updated)
        }
    }

    fun duplicate() {
        val d = detail.value ?: return
        if (!d.canDuplicate) return
        perform {
            repo.duplicate(d.id)
            close()
            effects.send(RecordsEffect.Duplicated(d.amount, d.categoryName))
        }
    }

    fun delete() {
        val d = detail.value ?: return
        perform {
            repo.delete(d.id)
            close()
            effects.send(RecordsEffect.Deleted(d.direction == TxnDirection.TRANSFER))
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
        const val MAX_AMOUNT_CHARS = 14
    }
}
