package app.pennypulse.feature.budget

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.budget.CopyBudgetsFromLastMonthAction
import app.pennypulse.core.actions.budget.RemoveLimitAction
import app.pennypulse.core.actions.budget.SetBudgetAction
import app.pennypulse.core.actions.budget.SetIncomeSplitAction
import app.pennypulse.core.actions.categories.ArchiveCategoryAction
import app.pennypulse.core.actions.categories.RenameCategoryAction
import app.pennypulse.core.actions.categories.UpdateCategoryInput
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.CLOSED_PERIOD
import app.pennypulse.domain.budget.IncomeSplit
import app.pennypulse.domain.budget.IncomeSplitChange
import app.pennypulse.domain.budget.LimitChange
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtStore
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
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

data class LimitForm(
    val categoryId: String,
    val name: String,
    val icon: String,
    val bucket: Bucket,
    val exists: Boolean,
    val amount: String,
    val rollover: RolloverMode,
    /** True once a rollover chip was tapped: an untouched sheet never rewrites a `carry_capped` limit (ADR-04). */
    val rolloverTouched: Boolean,
    val flexibility: Int,
    val categoryFlexibility: Int,
    /** The period this limit belongs to ("<start> – <end>"), shown under the name. */
    val periodLabel: String = "",
    val error: Boolean = false,
)

data class IncomeForm(val income: String, val pct: BucketPercentages, val needIncome: Boolean = false) {
    val sum: Int get() = pct.total
    val valid: Boolean get() = IncomeSplit.isValid(pct)
}

/** The debt sheet (P18): the same fields as the category form, for a Debt row. [problems] show once [tried]. */
data class DebtForm(
    val categoryId: String,
    val name: String,
    val icon: String,
    val draft: DebtDraft,
    val lastEmi: YearMonth? = null,
    val problems: List<DebtProblem> = emptyList(),
    val tried: Boolean = false,
    val today: LocalDate = LocalDate.EPOCH,
    /** The category's own rejection (for example the details no longer valid), shown under the fields. */
    val error: String? = null,
)

data class BudgetUiState(
    val board: BoardView? = null,
    val limit: LimitForm? = null,
    val income: IncomeForm? = null,
    val busy: Boolean = false,
    val debt: DebtForm? = null,
)

sealed interface BudgetEffect {
    data class LimitSaved(val name: String, val amount: Money) : BudgetEffect

    data class LimitRemoved(val name: String) : BudgetEffect

    data object IncomeSaved : BudgetEffect

    data class DebtSaved(val name: String) : BudgetEffect

    data class DebtArchived(val name: String) : BudgetEffect

    data class Copied(val count: Int) : BudgetEffect

    /** [error] is shown as the toast's second line (see `failureDetail`). */
    data class Failed(val error: PennyError) : BudgetEffect
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModel @Inject constructor(
    private val periods: PeriodNavigator,
    private val boards: BudgetBoardReader,
    private val actions: ActionExecutor,
    private val saved: SavedStateHandle,
    private val debts: DebtStore,
    private val categories: CategoryReader,
    private val clock: Clock,
) : ViewModel() {
    private val schedule = DebtSchedule(clock)
    private val periodId = MutableStateFlow<String?>(saved["period"])
    private val limit = MutableStateFlow<LimitForm?>(null)
    private val income = MutableStateFlow<IncomeForm?>(null)
    private val busy = MutableStateFlow(false)
    private val debt = MutableStateFlow<DebtForm?>(null)
    private val effects = Channel<BudgetEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private val board = periodId.filterNotNull().flatMapLatest { boards.observeBoard(it) }

    val state = combine(board, limit, income, busy, debt) { b, l, i, w, d -> BudgetUiState(b, l, i, w, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetUiState())

    init {
        refresh()
    }

    /** Called on first show and whenever the page is resumed: the clock may have moved into a new period (S-AD-12). */
    fun refresh() {
        viewModelScope.launch {
            runCatching { periods.prepareCurrent() }.onSuccess { current ->
                if (periodId.value == null) select(current)
            }
        }
    }

    private fun select(id: String) {
        periodId.value = id
        saved["period"] = id
    }

    fun previous() {
        val id = periodId.value ?: return
        viewModelScope.launch { periods.previousPeriodId(id)?.let(::select) }
    }

    fun next() {
        val id = periodId.value ?: return
        viewModelScope.launch { periods.nextPeriodId(id)?.let(::select) }
    }

    fun openLimit(categoryId: String) {
        val id = periodId.value ?: return
        viewModelScope.launch {
            val seed = boards.limitSeed(LimitKey(id, categoryId)) ?: return@launch
            val span = state.value.board?.span
            limit.value = LimitForm(
                seed.categoryId, seed.name, seed.icon, seed.bucket, seed.exists, seed.limit?.let { plain(it) }.orEmpty(), seed.rollover,
                rolloverTouched = false, flexibility = seed.flexibility, categoryFlexibility = seed.categoryFlexibility,
                periodLabel = span?.let { app.pennypulse.domain.format.DateLabels.range(it.startsOn, it.endsOn) }.orEmpty(),
            )
        }
    }

    /** A Debt row was tapped (P18): its details open instead of the limit sheet. */
    fun openDebt(categoryId: String) {
        val row = state.value.board?.debts?.firstOrNull { it.categoryId == categoryId } ?: return
        viewModelScope.launch {
            val draft = debts.find(categoryId)?.let { DebtDraft.from(it.detail, schedule) } ?: DebtDraft()
            debt.value = form(DebtForm(categoryId, row.name, row.icon, draft, today = LocalDate.now(clock)))
        }
    }

    fun closeDebt() {
        debt.value = null
    }

    fun changeDebt(draft: DebtDraft) {
        debt.value = debt.value?.let { form(it.copy(draft = draft, error = null)) }
    }

    private fun form(f: DebtForm) = f.copy(lastEmi = f.draft.lastEmi(schedule), problems = f.draft.problems(schedule))

    fun saveDebt() {
        val f = debt.value ?: return
        if (f.problems.isNotEmpty()) {
            debt.value = f.copy(tried = true)
            return
        }
        viewModelScope.launch {
            val input = UpdateCategoryInput(f.categoryId, editFor(f), confirmWarning = false)
            perform<CategoryOutcome>(RenameCategoryAction.NAME, input) { outcome ->
                when (outcome) {
                    is CategoryOutcome.Saved -> {
                        debt.value = null
                        effects.send(BudgetEffect.DebtSaved(f.name))
                    }
                    is CategoryOutcome.Rejected -> debt.value = f.copy(tried = true, error = outcome.error.message)
                    is CategoryOutcome.NeedsConfirmation -> Unit
                }
            }
        }
    }

    /** Archive is there at any time, not only when finished: it covers a loan paid off early. It stops the limits from now on. */
    fun archiveDebt(categoryId: String? = null) {
        val id = categoryId ?: debt.value?.categoryId ?: return
        val name = state.value.board?.debts?.firstOrNull { it.categoryId == id }?.name ?: debt.value?.name.orEmpty()
        perform<CategoryOutcome>(ArchiveCategoryAction.NAME, id) {
            debt.value = null
            effects.send(BudgetEffect.DebtArchived(name))
        }
    }

    private suspend fun editFor(f: DebtForm): CategoryEdit {
        val c = categories.get(f.categoryId)
        return CategoryEdit(f.name, c?.icon ?: f.icon, Bucket.DEBT, null, c?.pinned ?: false, debt = f.draft.toInput(schedule))
    }

    fun closeLimit() {
        limit.value = null
    }

    fun setLimitAmount(text: String) = limit.update { it.copy(amount = OnboardingRules.sanitizeIncomeInput(text), error = false) }

    fun setRollover(mode: RolloverMode) = limit.update { it.copy(rollover = mode, rolloverTouched = true) }

    fun setFlexibility(n: Int) = limit.update { it.copy(flexibility = n) }

    private fun MutableStateFlow<LimitForm?>.update(change: (LimitForm) -> LimitForm) {
        value = value?.let(change)
    }

    fun saveLimit() {
        val f = limit.value ?: return
        val id = periodId.value ?: return
        // P7 §0.4.4: empty or zero is refused with "Enter a limit above ₹0".
        val amount = parse(f.amount)?.takeIf { it.minor > 0 }
        if (amount == null) {
            limit.update { it.copy(error = true) }
            return
        }
        val change = LimitChange(LimitKey(id, f.categoryId), amount, f.rollover.takeIf { f.rolloverTouched }, f.flexibility)
        perform<Unit>(SetBudgetAction.NAME, change) {
            limit.value = null
            effects.send(BudgetEffect.LimitSaved(f.name, amount))
        }
    }

    fun removeLimit() {
        val f = limit.value ?: return
        val id = periodId.value ?: return
        perform<Unit>(RemoveLimitAction.NAME, LimitKey(id, f.categoryId)) {
            limit.value = null
            effects.send(BudgetEffect.LimitRemoved(f.name))
        }
    }

    /** "Set budget from last month" (P7 §0.5.2). */
    fun copyFromPrevious() {
        val id = periodId.value ?: return
        perform<Int>(CopyBudgetsFromLastMonthAction.NAME, id) { effects.send(BudgetEffect.Copied(it)) }
    }

    fun openIncome() {
        val b = state.value.board ?: return
        if (b.closed) return
        income.value = IncomeForm(plain(b.model.header.expectedIncome), b.percentages)
    }

    fun closeIncome() {
        income.value = null
    }

    fun setIncomeAmount(text: String) {
        income.value = income.value?.copy(income = OnboardingRules.sanitizeIncomeInput(text), needIncome = false)
    }

    fun bump(bucket: Bucket, steps: Int) {
        income.value = income.value?.let { it.copy(pct = IncomeSplit.step(it.pct, bucket, steps)) }
    }

    fun saveIncome() {
        val f = income.value ?: return
        val id = periodId.value ?: return
        if (!f.valid) return
        val amount = parse(f.income)?.takeIf { it.minor > 0 }
        if (amount == null) {
            income.value = f.copy(needIncome = true)
            return
        }
        perform<Unit>(SetIncomeSplitAction.NAME, IncomeSplitChange(id, amount, f.pct)) {
            income.value = null
            effects.send(BudgetEffect.IncomeSaved)
        }
    }

    private fun parse(text: String): Money? = (ExpressionEvaluator.evaluate(text) as? ExpressionResult.Ok)?.amount

    private fun plain(m: Money) = app.pennypulse.domain.money.Keypad.minorToPlain(m.minor)

    /** Every write goes through the executor (S1-C2); the page is the confirmation, so the context is MANUAL. */
    private fun <O> perform(
        name: ActionName,
        input: Any,
        onOk: suspend (O) -> Unit,
    ) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                when (val result = actions.run<O>(name, input)) {
                    is PennyResult.Ok -> onOk(result.value)
                    is PennyResult.Err -> fail(result.error)
                }
            } finally {
                busy.value = false
            }
        }
    }

    private suspend fun fail(error: PennyError) {
        // A closed period never changes: the open sheet would only fail again, so it closes (as before P8).
        if (error == PennyError.Conflict(CLOSED_PERIOD)) {
            limit.value = null
            income.value = null
        }
        effects.send(BudgetEffect.Failed(error))
    }
}
