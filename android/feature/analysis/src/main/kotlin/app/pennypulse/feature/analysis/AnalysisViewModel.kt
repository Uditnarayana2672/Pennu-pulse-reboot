package app.pennypulse.feature.analysis

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.behaviour.SpendForecastAction
import app.pennypulse.domain.analysis.AnalysisView
import app.pennypulse.domain.analysis.BudgetUsage
import app.pennypulse.domain.analysis.BudgetUse
import app.pennypulse.domain.analysis.SpeedTrack
import app.pennypulse.domain.analysis.SpendSpeed
import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.ForecastResult
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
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
    /** Where the running period is heading; null for any other period, and until it is worked out. */
    val forecast: ForecastResult? = null,
    /** Entries under Records → To review: the forecast leaves them out until they are checked (DS-09), so the card says so. */
    val waiting: Int = 0,
    /** "Moving too fast": null when nothing is, or the period isn't running. */
    val speed: SpeedTrack? = null,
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
    private val actions: ActionExecutor,
    private val clock: Clock,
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

    private data class Extras(val use: List<BudgetUse> = emptyList(), val speed: SpeedTrack? = null, val analysis: Analysis? = null)

    /** Re-read with the board, which changes with every entry and limit, so the forecast is as live as the rest. */
    private val extras =
        periodId.filterNotNull().flatMapLatest { id ->
            boards.observeBoard(id).mapLatest { board ->
                if (board == null) return@mapLatest Extras()
                val today = LocalDate.now(clock)
                Extras(BudgetUsage.rows(board.model), SpendSpeed.track(board.model, board.span, today), if (today in board.span) forecast() else null)
            }
                .onStart { emit(Extras()) }
                .catch { emit(Extras()) }
        }

    /** The same forecast Penny answers "how will this month end?" with, so the chart and the chat never disagree. */
    private suspend fun forecast(): Analysis? =
        (actions.run<Analysis>(SpendForecastAction.NAME, QuestionFrame()) as? PennyResult.Ok)?.value

    val state = combine(load, pane, extras) { l, p, x -> AnalysisUiState(l, p, x.use, x.analysis?.forecast, x.analysis?.reviewWaiting ?: 0, x.speed) }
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
