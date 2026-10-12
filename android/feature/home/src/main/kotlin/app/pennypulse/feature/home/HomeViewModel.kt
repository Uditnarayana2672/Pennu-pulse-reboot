package app.pennypulse.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.home.HomeRepository
import app.pennypulse.core.data.home.Reminder
import app.pennypulse.core.data.streak.StreakService
import app.pennypulse.domain.home.HomeModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeSheet { Notifications, Menu }

data class HomeUiState(
    val model: HomeModel? = null,
    val reminder: Reminder = Reminder(null, null),
    val sheet: HomeSheet? = null,
    val today: LocalDate = LocalDate.EPOCH,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val home: HomeRepository,
    private val budget: BudgetRepository,
    private val streaks: StreakService,
    private val clock: Clock,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val sheet = MutableStateFlow(saved.get<String>("sheet")?.let { s -> HomeSheet.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } })

    val state = combine(home.observe(), home.observeReminder(), sheet) { m, r, s -> HomeUiState(m, r, s, LocalDate.now(clock)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** On every resume: materialise the period the clock is now in, and run the streak rollover (S-HO-11, C-13). */
    fun refresh() {
        viewModelScope.launch {
            runCatching { budget.prepareCurrent() }
            runCatching { streaks.rollover() }
        }
    }

    fun openSheet(s: HomeSheet) {
        sheet.value = s
        saved["sheet"] = s.name
    }

    fun closeSheet() {
        sheet.value = null
        saved.remove<String>("sheet")
    }
}
