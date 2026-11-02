package app.pennypulse.feature.budget

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.budget.BoardData
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.ClosedPeriodException
import app.pennypulse.core.database.dao.RuleViolationException
import app.pennypulse.domain.budget.IncomeSplit
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingRules
import dagger.hilt.android.lifecycle.HiltViewModel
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

data class BudgetUiState(val board: BoardData? = null, val limit: LimitForm? = null, val income: IncomeForm? = null, val busy: Boolean = false)

sealed interface BudgetEffect {
    data class LimitSaved(val name: String, val amount: Money) : BudgetEffect

    data class LimitRemoved(val name: String) : BudgetEffect

    data object IncomeSaved : BudgetEffect

    data class Copied(val count: Int) : BudgetEffect

    data class Failed(val message: String?) : BudgetEffect
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModel @Inject constructor(private val repo: BudgetRepository, private val saved: SavedStateHandle) : ViewModel() {
    private val periodId = MutableStateFlow<String?>(saved["period"])
    private val limit = MutableStateFlow<LimitForm?>(null)
    private val income = MutableStateFlow<IncomeForm?>(null)
    private val busy = MutableStateFlow(false)
    private val effects = Channel<BudgetEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private val board = periodId.filterNotNull().flatMapLatest { repo.observeBoard(it) }

    val state = combine(board, limit, income, busy) { b, l, i, w -> BudgetUiState(b, l, i, w) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetUiState())

    init {
        refresh()
    }

    /** Called on first show and whenever the page is resumed: the clock may have moved into a new period (S-AD-12). */
    fun refresh() {
        viewModelScope.launch {
            runCatching { repo.prepareCurrent() }.onSuccess { current ->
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
        viewModelScope.launch { repo.previousPeriodId(id)?.let(::select) }
    }

    fun next() {
        val id = periodId.value ?: return
        viewModelScope.launch { repo.nextPeriodId(id)?.let(::select) }
    }

    fun openLimit(categoryId: String) {
        val id = periodId.value ?: return
        viewModelScope.launch {
            val seed = repo.limitSeed(id, categoryId)
            val span = state.value.board?.span
            limit.value = LimitForm(
                seed.categoryId, seed.name, seed.icon, seed.bucket, seed.exists, seed.limit?.let { plain(it) }.orEmpty(), seed.rollover,
                rolloverTouched = false, flexibility = seed.flexibility, categoryFlexibility = seed.categoryFlexibility,
                periodLabel = span?.let { app.pennypulse.domain.format.DateLabels.range(it.startsOn, it.endsOn) }.orEmpty(),
            )
        }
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
        perform {
            repo.saveLimit(id, f.categoryId, amount, f.rollover.takeIf { f.rolloverTouched }, f.flexibility)
            limit.value = null
            effects.send(BudgetEffect.LimitSaved(f.name, amount))
        }
    }

    fun removeLimit() {
        val f = limit.value ?: return
        val id = periodId.value ?: return
        perform {
            repo.removeLimit(id, f.categoryId)
            limit.value = null
            effects.send(BudgetEffect.LimitRemoved(f.name))
        }
    }

    /** "Set budget from last month" (P7 §0.5.2). */
    fun copyFromPrevious() {
        val id = periodId.value ?: return
        perform { effects.send(BudgetEffect.Copied(repo.copyFromPrevious(id))) }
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
        perform {
            repo.saveIncomeSplit(id, amount, f.pct)
            income.value = null
            effects.send(BudgetEffect.IncomeSaved)
        }
    }

    private fun parse(text: String): Money? = (ExpressionEvaluator.evaluate(text) as? ExpressionResult.Ok)?.amount

    private fun plain(m: Money) = app.pennypulse.domain.money.Keypad.minorToPlain(m.minor)

    private fun perform(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: ClosedPeriodException) {
                limit.value = null
                income.value = null
                effects.send(BudgetEffect.Failed(null))
            } catch (e: RuleViolationException) {
                effects.send(BudgetEffect.Failed(e.code.name))
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                effects.send(BudgetEffect.Failed(e.message))
            } finally {
                busy.value = false
            }
        }
    }
}
