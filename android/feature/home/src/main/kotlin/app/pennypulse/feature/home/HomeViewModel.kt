package app.pennypulse.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.HomeData
import app.pennypulse.core.data.budget.HomeRepository
import app.pennypulse.core.data.budget.StreakService
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeSheet { Bell, Menu }

data class HomeUiState(val data: HomeData? = null, val sheet: HomeSheet? = null)

@HiltViewModel
class HomeViewModel @Inject constructor(
    home: HomeRepository,
    private val budget: BudgetRepository,
    private val streaks: StreakService,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val sheet = MutableStateFlow(saved.get<String>("sheet")?.let(HomeSheet::valueOf))

    val state = combine(home.observe(), sheet) { d, s -> HomeUiState(d, s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        refresh()
    }

    /**
     * Runs on every launch and resume (S-HO-11): the clock may have moved into a new period, and the streak rolls over through every
     * day since the last run. Both are idempotent, so being called often costs nothing.
     */
    fun refresh() {
        viewModelScope.launch {
            runCatching { budget.prepareCurrent() }
            runCatching { streaks.rollover() }
        }
    }

    fun open(s: HomeSheet) {
        sheet.value = s
        saved["sheet"] = s.name
    }

    fun close() {
        sheet.value = null
        saved["sheet"] = null
    }
}
