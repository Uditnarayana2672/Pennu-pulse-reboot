package app.pennypulse.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.domain.budget.AllocationPlan
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.CustomNameError
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.repo.OnboardingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The "Others" sheet on step 2: the rest of the catalogue plus a "create your own" form. */
data class MoreSheetState(val name: String = "", val bucket: Bucket = Bucket.NEEDS, val nameError: CustomNameError? = null)

data class OnboardingUiState(
    val step: Int = 1,
    val incomeText: String = "",
    val salaryDay: Int = OnboardingRules.DEFAULT_SALARY_DAY,
    val selected: Set<String> = emptySet(),
    val added: Set<String> = emptySet(),
    val custom: List<CategoryTemplate> = emptyList(),
    /** Step 3's amount fields, as typed, by category key. */
    val limitTexts: Map<String, String> = emptyMap(),
    val templates: List<CategoryTemplate> = emptyList(),
    val more: MoreSheetState? = null,
    /** The debts added from the "EMI & Loans" tile, by the key of the custom Debt category each became (P18). */
    val debts: Map<String, DebtInput> = emptyMap(),
    /** The mini-form is open (P18). */
    val debtForm: DebtMiniForm? = null,
    val today: LocalDate = LocalDate.EPOCH,
    val creating: Boolean = false,
    val error: String? = null,
) {
    val draft: OnboardingDraft
        get() = OnboardingDraft(
            incomeMinor = OnboardingRules.parseIncome(incomeText),
            salaryDay = salaryDay,
            selectedKeys = selected,
            addedKeys = added,
            custom = custom,
            limits = limitTexts.mapNotNull { (k, v) -> OnboardingRules.parseIncome(v)?.let { k to it } }.toMap(),
            debts = debts,
        )
    val choices: List<CategoryTemplate> get() = OnboardingRules.choices(templates, draft)
    val moreChoices: List<CategoryTemplate> get() = OnboardingRules.moreChoices(templates, draft)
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

    /** The suggested amount per category: the grey placeholder of each field on step 3. */
    val suggestion: Map<String, Money>
        get() = if (preview == null) emptyMap() else OnboardingRules.suggested(draft, templates).rows.associate { it.key to it.limit }

    companion object {
        /** The comp counts four steps; step 4 (log one expense) has no screen of its own (S-ON-6). */
        const val STEP_COUNT_VISIBLE = 3
        const val STEP_COUNT_TOTAL = 4
    }
}

/** The mini-form under the "EMI & Loans" tile: a name and the shared debt fields. [tried] shows what is missing. */
data class DebtMiniForm(
    val name: String = "",
    val draft: DebtDraft = DebtDraft(),
    val tried: Boolean = false,
    val nameError: CustomNameError? = null,
    val lastEmi: YearMonth? = null,
    val problems: List<DebtProblem> = emptyList(),
)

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
    private val schedule = DebtSchedule(clock)
    private val _state = MutableStateFlow(
        OnboardingUiState(
            step = saved["step"] ?: 1,
            incomeText = saved["income"] ?: "",
            salaryDay = saved["day"] ?: OnboardingRules.DEFAULT_SALARY_DAY,
            selected = saved.get<ArrayList<String>>("selected")?.toSet() ?: emptySet(),
            added = saved.get<ArrayList<String>>("added")?.toSet() ?: emptySet(),
            custom = saved.get<ArrayList<String>>("custom")?.mapNotNull(::decodeCustom) ?: emptyList(),
            limitTexts = saved.get<HashMap<String, String>>("limits") ?: emptyMap(),
            debts = saved.get<ArrayList<String>>("debts")?.mapNotNull(::decodeDebt)?.toMap() ?: emptyMap(),
            today = LocalDate.now(clock),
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
            saved["added"] = ArrayList(it.added)
            saved["custom"] = ArrayList(it.custom.map(::encodeCustom))
            saved["limits"] = HashMap(it.limitTexts)
            saved["debts"] = ArrayList(it.debts.map { (k, v) -> encodeDebt(k, v) })
        }
    }

    fun setIncome(raw: String) = mutate { it.copy(incomeText = OnboardingRules.sanitizeIncomeInput(raw), error = null) }

    fun setSalaryDay(day: Int) = mutate { it.copy(salaryDay = if (PeriodPlanner.isValidSalaryDay(day)) day else day.coerceIn(1, 28)) }

    fun toggle(key: String) = mutate { s -> s.copy(selected = if (key in s.selected) s.selected - key else s.selected + key) }

    /** The "EMI & Loans" tile opens the mini-form instead of toggling (P18, Udit's answer to Q3). */
    fun openDebt() = mutate { it.copy(debtForm = DebtMiniForm()) }

    fun closeDebt() = mutate { it.copy(debtForm = null) }

    fun setDebtName(name: String) = mutate { s -> s.copy(debtForm = s.debtForm?.copy(name = name, nameError = null)) }

    fun changeDebt(draft: DebtDraft) = mutate { s ->
        s.copy(debtForm = s.debtForm?.copy(draft = draft, lastEmi = draft.lastEmi(schedule), problems = draft.problems(schedule)))
    }

    /** Adds the typed debt as a Debt category of its own. [another] keeps the form open and empty; otherwise it closes. */
    fun addDebt(another: Boolean) = mutate { s ->
        val form = s.debtForm ?: return@mutate s
        val nameError = OnboardingRules.customNameError(form.name, s.templates, s.draft)
        val problems = form.draft.problems(schedule)
        if (nameError != null || problems.isNotEmpty()) return@mutate s.copy(debtForm = form.copy(tried = true, nameError = nameError, problems = problems))
        val key = CategoryTemplate.CUSTOM_PREFIX + ids.newId()
        val template = OnboardingRules.customTemplate(key, form.name, Bucket.DEBT, CUSTOM_SORT_BASE + s.custom.size).copy(icon = form.draft.type.defaultIcon)
        s.copy(
            custom = s.custom + template,
            selected = s.selected + key,
            debts = s.debts + (key to form.draft.toInput(schedule)),
            debtForm = if (another) DebtMiniForm() else null,
        )
    }

    fun removeDebt(key: String) = mutate { s ->
        s.copy(custom = s.custom.filter { it.key != key }, selected = s.selected - key, debts = s.debts - key)
    }

    fun openMore() = mutate { it.copy(more = MoreSheetState()) }

    fun closeMore() = mutate { it.copy(more = null) }

    /** A catalogue category from "Others": it joins the tiles, already chosen. */
    fun addFromCatalogue(key: String) = mutate { it.copy(added = it.added + key, selected = it.selected + key) }

    fun setNewName(name: String) = mutate { s -> s.copy(more = s.more?.copy(name = name, nameError = null)) }

    fun setNewBucket(bucket: Bucket) = mutate { s -> s.copy(more = s.more?.copy(bucket = bucket)) }

    fun createCustom() = mutate { s ->
        val more = s.more ?: return@mutate s
        val err = OnboardingRules.customNameError(more.name, s.templates, s.draft)
        if (err != null) return@mutate s.copy(more = more.copy(nameError = err))
        val key = CategoryTemplate.CUSTOM_PREFIX + ids.newId()
        val t = OnboardingRules.customTemplate(key, more.name, more.bucket, CUSTOM_SORT_BASE + s.custom.size)
        s.copy(custom = s.custom + t, selected = s.selected + key, more = MoreSheetState(bucket = more.bucket))
    }

    fun setLimit(key: String, raw: String) = mutate { it.copy(limitTexts = it.limitTexts + (key to OnboardingRules.sanitizeIncomeInput(raw))) }

    /** Fills every amount field with the suggested split. */
    fun useSuggested() = mutate { s ->
        s.copy(limitTexts = s.limitTexts + s.suggestion.mapValues { (_, m) -> (m.minor / PAISE_PER_RUPEE).toString() })
    }

    fun back() {
        val s = _state.value
        if (s.creating) return
        if (s.step <= 1) events.trySend(OnboardingEvent.Exit) else mutate { it.copy(step = it.step - 1, more = null) }
    }

    fun next() {
        val s = _state.value
        if (!s.canContinue) return
        if (s.step < OnboardingUiState.STEP_COUNT_VISIBLE) mutate { it.copy(step = it.step + 1, more = null) } else create()
    }

    /**
     * "Skip" on step 2 or 3: create the budget now with no limits. On step 2 with nothing picked, every starter category is
     * created so the + page has something to offer; limits can be set later from Budget.
     */
    fun skip() {
        val s = _state.value
        if (s.step < 2 || s.creating || s.templates.isEmpty() || OnboardingRules.parseIncome(s.incomeText) == null) return
        mutate {
            it.copy(
                selected = if (it.step == 2 && it.selected.isEmpty()) it.choices.map { c -> c.key }.toSet() else it.selected,
                limitTexts = emptyMap(),
                more = null,
            )
        }
        create()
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

    private companion object {
        const val CUSTOM_SORT_BASE = 1000
        const val PAISE_PER_RUPEE = 100L
        const val SEP = '\u001F'

        fun encodeDebt(key: String, d: DebtInput) = listOf(
            key,
            d.type.stored,
            d.emiAmount?.minor ?: "",
            d.lastDueMonth ?: "",
            d.dueDay ?: "",
            d.totalOwed?.minor ?: "",
            d.counterparty ?: "",
            d.dueOn ?: "",
        ).joinToString("$SEP")

        fun decodeDebt(s: String): Pair<String, DebtInput>? {
            val p = s.split(SEP)
            if (p.size != DEBT_FIELDS) return null
            val type = DebtType.parse(p[1]) ?: return null
            return p[0] to DebtInput(
                type,
                p[2].toLongOrNull()?.let(::Money),
                p[3].takeIf { it.isNotEmpty() }?.let(YearMonth::parse),
                p[4].toIntOrNull(),
                p[5].toLongOrNull()?.let(::Money),
                p[6].ifEmpty { null },
                p[7].takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
            )
        }

        const val DEBT_FIELDS = 8

        fun encodeCustom(t: CategoryTemplate) = listOf(t.key, t.name, requireNotNull(t.bucket).name, t.sortOrder).joinToString("$SEP")

        fun decodeCustom(s: String): CategoryTemplate? {
            val p = s.split(SEP)
            if (p.size != 4) return null
            val bucket = runCatching { Bucket.valueOf(p[2]) }.getOrNull() ?: return null
            return OnboardingRules.customTemplate(p[0], p[1], bucket, p[3].toIntOrNull() ?: CUSTOM_SORT_BASE)
        }
    }
}
