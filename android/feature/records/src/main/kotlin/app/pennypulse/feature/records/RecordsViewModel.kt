package app.pennypulse.feature.records

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.domain.budget.RecordFilter
import app.pennypulse.domain.budget.RecordRow
import app.pennypulse.domain.budget.RecordsView
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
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

/** Before the clock is read. Not `LocalDate.EPOCH`: that field needs API 34 and minSdk is 26. */
private val UNSET_DATE: LocalDate = LocalDate.ofEpochDay(0)

data class RecordsUiState(
    val data: RecordsView? = null,
    val selected: RecordRow? = null,
    val confirmDelete: Boolean = false,
    val today: LocalDate = UNSET_DATE,
    val busy: Boolean = false,
    /** The All / Expense / Income / To review chips; kept across periods and process death. */
    val filter: RecordFilter = RecordFilter.ALL,
    /** Saved rows that still deserve a look (LLD 07 §6), by transaction id: the To review chip, its count and each row's tag. */
    val toReview: Map<String, ReviewReason> = emptyMap(),
    /** The entries a chat answer pointed at; only they are listed while this isn't empty. */
    val evidence: Set<String> = emptySet(),
)

sealed interface RecordsEffect {
    data class Deleted(val transfer: Boolean) : RecordsEffect

    data class Failed(val error: PennyError) : RecordsEffect
}

/** Records and the transaction sheet (S-RE-1..S-RE-11, P7 §0.1). Editing happens in the logger, which the screen opens. */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class RecordsViewModel @Inject constructor(
    private val periods: PeriodNavigator,
    records: RecordsReader,
    marks: ReviewMarks,
    private val actions: ActionExecutor,
    private val clock: java.time.Clock,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val periodId = MutableStateFlow<String?>(saved["period"])
    private val selectedId = MutableStateFlow<String?>(saved["selected"])
    private val confirmDelete = MutableStateFlow(false)
    private val busy = MutableStateFlow(false)
    private val filter = MutableStateFlow(saved.get<String>("filter")?.let(RecordFilter::valueOf) ?: RecordFilter.ALL)
    private val evidence = MutableStateFlow(saved.get<Array<String>>("evidence")?.toSet().orEmpty())
    private val effects = Channel<RecordsEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private val data = periodId.filterNotNull().flatMapLatest { records.observe(it) }

    private data class Flags(val confirm: Boolean, val busy: Boolean, val filter: RecordFilter, val toReview: Map<String, ReviewReason>)

    private val flags = combine(confirmDelete, busy, filter, marks.observe()) { confirm, isBusy, f, r -> Flags(confirm, isBusy, f, r) }

    val state = combine(data, selectedId, flags, evidence) { d, sel, fl, shownOnly ->
        RecordsUiState(
            data = d,
            selected = sel?.let { id -> d?.model?.days?.firstNotNullOfOrNull { day -> day.rows.firstOrNull { it.txn.id == id } } },
            confirmDelete = fl.confirm && sel != null,
            today = LocalDate.now(clock),
            busy = fl.busy,
            filter = fl.filter,
            toReview = fl.toReview,
            evidence = shownOnly,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordsUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { runCatching { periods.prepareCurrent() }.onSuccess { if (periodId.value == null) select(it) } }
    }

    private fun select(id: String) {
        periodId.value = id
        saved["period"] = id
    }

    /** A chat evidence chip: its period (the current one when null) with only those entries. */
    fun showEvidence(period: String?, ids: Set<String>) {
        period?.let(::select)
        filter.value = RecordFilter.ALL
        saved["filter"] = RecordFilter.ALL.name
        keepEvidence(ids)
    }

    fun clearEvidence() = keepEvidence(emptySet())

    private fun keepEvidence(ids: Set<String>) {
        evidence.value = ids
        saved["evidence"] = ids.toTypedArray()
    }

    fun previous() {
        clearEvidence()
        val id = periodId.value ?: return
        viewModelScope.launch { periods.previousPeriodId(id)?.let(::select) }
    }

    fun next() {
        clearEvidence()
        val id = periodId.value ?: return
        viewModelScope.launch { periods.nextPeriodId(id)?.let(::select) }
    }

    fun setFilter(f: RecordFilter) {
        clearEvidence()
        filter.value = f
        saved["filter"] = f.name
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
            // The delete dialog the user just answered is the confirmation (P8 part A).
            val confirmed = ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)
            when (val result = actions.run<Unit>(DeleteTransactionAction.NAME, row.txn.id, confirmed)) {
                is PennyResult.Ok -> {
                    close()
                    effects.send(RecordsEffect.Deleted(row.isTransfer))
                }
                is PennyResult.Err -> effects.send(RecordsEffect.Failed(result.error))
            }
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
                effects.send(RecordsEffect.Failed(PennyError.Unexpected(e::class.simpleName ?: "unknown")))
            } finally {
                busy.value = false
            }
        }
    }
}
