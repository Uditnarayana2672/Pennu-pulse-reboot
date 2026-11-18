package app.pennypulse.feature.analysis

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.domain.analysis.AnalysisView
import app.pennypulse.domain.analysis.BudgetUsage
import app.pennypulse.domain.analysis.BudgetUse
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.PeriodNavigator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The five views of the page, in the order of the comp's dropdown. */
enum class AnalysisPane { ACCOUNT, EXPENSE_OVERVIEW, EXPENSE_FLOW, INCOME_FLOW, INCOME_OVERVIEW }

sealed interface AnalysisLoad {
    data object Loading : AnalysisLoad

    data object Failed : AnalysisLoad

    data class Ready(val data: AnalysisView) : AnalysisLoad
}

data class AnalysisUiState(
    val load: AnalysisLoad = AnalysisLoad.Loading,
    val pane: AnalysisPane = AnalysisPane.EXPENSE_OVERVIEW,
    /** The "Budget used" card on Expense overview: limited categories, most used first; empty hides the card. */
    val budgetUse: List<BudgetUse> = emptyList(),
)

/**
 * Analysis state. The period and the chosen view live in [SavedStateHandle], so process death restores both (C-29); the data flow
 * re-queries whenever a transaction, category or account changes, so numbers are live.
 */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class AnalysisViewModel @Inject constructor(
    private val budget: PeriodNavigator,
    analysis: AnalysisReader,
    boards: BudgetBoardReader,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val periodId = MutableStateFlow<String?>(saved[PERIOD])
    private val pane = MutableStateFlow(saved.get<String>(PANE)?.let { runCatching { AnalysisPane.valueOf(it) }.getOrNull() } ?: AnalysisPane.EXPENSE_OVERVIEW)
    private val attempt = MutableStateFlow(0)

    init {
        viewModelScope.launch { runCatching { budget.prepareCurrent() }.onSuccess { if (periodId.value == null) select(it) } }
    }

    private val load =
        combine(periodId.filterNotNull(), attempt) { id, _ -> id }.flatMapLatest { id ->
            analysis.observe(id).map { data -> data?.let<AnalysisView, AnalysisLoad> { AnalysisLoad.Ready(it) } ?: AnalysisLoad.Loading }
                .onStart { emit(AnalysisLoad.Loading) }
                .catch { emit(AnalysisLoad.Failed) }
        }

    private val budgetUse =
        periodId.filterNotNull().flatMapLatest { id ->
            boards.observeBoard(id).map { board -> board?.let { BudgetUsage.rows(it.model) }.orEmpty() }
                .onStart { emit(emptyList()) }
                .catch { emit(emptyList()) }
        }

    val state = combine(load, pane, budgetUse) { l, p, u -> AnalysisUiState(l, p, u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AnalysisUiState())

    private fun select(id: String) {
        periodId.value = id
        saved[PERIOD] = id
    }

    fun setPane(value: AnalysisPane) {
        pane.value = value
        saved[PANE] = value.name
    }

    fun previous() {
        val id = periodId.value ?: return
        viewModelScope.launch { budget.previousPeriodId(id)?.let(::select) }
    }

    fun next() {
        val id = periodId.value ?: return
        viewModelScope.launch { budget.nextPeriodId(id)?.let(::select) }
    }

    fun retry() {
        attempt.value += 1
    }

    private companion object {
        const val PERIOD = "period"
        const val PANE = "pane"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
