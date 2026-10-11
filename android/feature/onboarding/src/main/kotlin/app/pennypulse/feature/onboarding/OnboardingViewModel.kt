package app.pennypulse.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.domain.budget.AllocationPlan
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.repo.OnboardingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(
    val step: Int = 1,
    val incomeText: String = "",
    val salaryDay: Int = OnboardingRules.DEFAULT_SALARY_DAY,
    val selected: Set<String> = OnboardingRules.DEFAULT_SELECTED.toSet(),
    val templates: List<CategoryTemplate> = emptyList(),
    val creating: Boolean = false,
    val error: String? = null,
) {
    val draft: OnboardingDraft get() = OnboardingDraft(OnboardingRules.parseIncome(incomeText), salaryDay, selected)
    val choices: List<CategoryTemplate> get() = OnboardingRules.choices(templates)
    val counter: String get() = OnboardingRules.counter(draft, choices)
    val canContinue: Boolean
        get() = when (step) {
            1 -> OnboardingRules.step1Valid(draft)
            2 -> OnboardingRules.step2Valid(draft)
            else -> templates.isNotEmpty() && !creating
        }
    val preview: AllocationPlan? get() = if (step == STEP_COUNT_VISIBLE &&
        templates.isNotEmpty() &&
        draft.incomeMinor != null
    ) {
        OnboardingRules.preview(draft, templates)
    } else {
        null
    }

    companion object {
        /** The comp counts four steps; step 4 (log one expense) has no screen of its own (S-ON-6). */
        const val STEP_COUNT_VISIBLE = 3
        const val STEP_COUNT_TOTAL = 4
    }
}

sealed interface OnboardingEvent {
    /** Created: open the + page with this category selected and the toast "Log one expense now" (S-ON-6). */
    data class Created(val firstCategoryId: String) : OnboardingEvent

    /** Backed out of step 1: nothing was ever written (S-ON-5). */
    data object Exit : OnboardingEvent
}

/**
 * Holds the draft only in memory and in SavedStateHandle: nothing reaches the database until "Create my budget" (S-ON-5),
 * so backing out at any earlier point leaves no rows, and a process death mid-flow keeps what was typed.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val repo: OnboardingRepository,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(
        OnboardingUiState(
            step = saved["step"] ?: 1,
            incomeText = saved["income"] ?: "",
            salaryDay = saved["day"] ?: OnboardingRules.DEFAULT_SALARY_DAY,
            selected = saved.get<ArrayList<String>>("selected")?.toSet() ?: OnboardingRules.DEFAULT_SELECTED.toSet(),
        ),
    )
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()
    private val events = Channel<OnboardingEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    init {
        viewModelScope.launch { _state.update { it.copy(templates = repo.templates()) } }
    }

    private fun mutate(block: (OnboardingUiState) -> OnboardingUiState) {
        _state.update(block)
        _state.value.let {
            saved["step"] = it.step
            saved["income"] = it.incomeText
            saved["day"] = it.salaryDay
            saved["selected"] = ArrayList(it.selected)
        }
    }

    fun setIncome(raw: String) = mutate { it.copy(incomeText = OnboardingRules.sanitizeIncomeInput(raw), error = null) }

    fun setSalaryDay(day: Int) = mutate { it.copy(salaryDay = day.coerceIn(1, 28)) }

    fun toggle(key: String) = mutate { s -> s.copy(selected = if (key in s.selected) s.selected - key else s.selected + key) }

    fun back() {
        val s = _state.value
        if (s.creating) return
        if (s.step <= 1) events.trySend(OnboardingEvent.Exit) else mutate { it.copy(step = it.step - 1) }
    }

    fun next() {
        val s = _state.value
        if (!s.canContinue) return
        if (s.step < OnboardingUiState.STEP_COUNT_VISIBLE) mutate { it.copy(step = it.step + 1) } else create()
    }

    private fun create() {
        val s = _state.value
        if (s.creating) return // double tap
        _state.update { it.copy(creating = true, error = null) }
        viewModelScope.launch {
            try {
                val plan = OnboardingPlanner(clock, ids).plan(s.draft, s.templates)
                repo.create(plan)
                events.send(OnboardingEvent.Created(plan.firstCategoryId))
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception) {
                _state.update { it.copy(creating = false, error = "Couldn't create your budget. Nothing was saved — try again.") }
            }
        }
    }

    /** For tests and the previews. */
    fun incomeMoney(): Money? = _state.value.draft.incomeMinor
}
