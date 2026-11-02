package app.pennypulse.feature.records

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.RecordsData
import app.pennypulse.core.data.budget.RecordsRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.domain.budget.RecordRow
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

data class RecordsUiState(
    val data: RecordsData? = null,
    val selected: RecordRow? = null,
    val confirmDelete: Boolean = false,
    val today: LocalDate = LocalDate.EPOCH,
    val busy: Boolean = false,
)

sealed interface RecordsEffect {
    data class Deleted(val transfer: Boolean) : RecordsEffect

    data class Failed(val message: String?) : RecordsEffect
}

/** Records and the transaction sheet (S-RE-1..S-RE-11, P7 §0.1). Editing happens in the logger, which the screen opens. */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class RecordsViewModel @Inject constructor(
    private val budget: BudgetRepository,
    records: RecordsRepository,
    private val transactions: TransactionRepository,
    private val clock: java.time.Clock,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val periodId = MutableStateFlow<String?>(saved["period"])
    private val selectedId = MutableStateFlow<String?>(saved["selected"])
    private val confirmDelete = MutableStateFlow(false)
    private val busy = MutableStateFlow(false)
    private val effects = Channel<RecordsEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private val data = periodId.filterNotNull().flatMapLatest { records.observe(it) }

    val state = combine(data, selectedId, confirmDelete, busy) { d, sel, confirm, isBusy ->
        RecordsUiState(
            data = d,
            selected = sel?.let { id -> d?.model?.days?.firstNotNullOfOrNull { day -> day.rows.firstOrNull { it.txn.id == id } } },
            confirmDelete = confirm && sel != null,
            today = LocalDate.now(clock),
            busy = isBusy,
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
        confirmDelete.value = false
    }

    fun close() {
        selectedId.value = null
        saved["selected"] = null
        confirmDelete.value = false
    }

    /** Edit (P7 §0.2.1): the sheet closes and the logger opens on the same row; returns the id the logger should open. */
    fun startEdit(): String? = state.value.selected?.txn?.id?.also { close() }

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
}
