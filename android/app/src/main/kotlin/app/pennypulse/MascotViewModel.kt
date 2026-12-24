package app.pennypulse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.ui.components.MascotReaction
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudAccess
import app.pennypulse.domain.localmodel.TextModelController
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.RecordsReader
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The buddy's mood (Charan's wireframe, Udit 19 Dec 2026), read from the data so every way of logging counts: the note box, the add
 * sheet, chat and voice. A new entry today makes it react; it droops while today's allowance is overspent.
 */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class MascotViewModel @Inject constructor(
    home: HomeReader,
    periods: PeriodNavigator,
    records: RecordsReader,
    private val textModel: TextModelController,
    private val access: NoteCloudAccess,
) : ViewModel() {
    private val _locked = MutableStateFlow(false)

    /** No way to read a note: the corner shows "+" in place of the buddy (Udit, 25 Dec 2026). */
    val locked: StateFlow<Boolean> = _locked

    private val left = home.observe().map { it.model?.safe?.leftToday }

    /** True while today's allowance is overspent. */
    val low: StateFlow<Boolean> = left.map { it?.isNegative == true }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), false)

    private val _reactions = MutableSharedFlow<MascotReaction>(extraBufferCapacity = 1)
    val reactions: SharedFlow<MascotReaction> = _reactions

    private var watching: Job? = null

    /** Called on every page: signing in or downloading the model brings the buddy back. */
    fun checkAccess() {
        watching?.cancel()
        watching = viewModelScope.launch {
            val cloud = runCatching { access.available() }.getOrDefault(false)
            textModel.availability.collect { _locked.value = !cloud && it != ModelAvailability.Ready }
        }
    }

    init {
        val today = flow { emit(periods.prepareCurrent()) }
            .flatMapLatest { records.observe(it) }
            .filterNotNull()
            .map { v -> v.model.days.firstOrNull { it.isToday }?.rows?.map { it.txn }.orEmpty() }
        viewModelScope.launch {
            var seen: Set<String>? = null
            combine(today, left) { rows, l -> rows to l }.collect { (rows, l) ->
                val known = seen
                seen = rows.map { it.id }.toSet()
                // The first read is what was already there when the app opened: no reaction for it.
                if (known != null) reactionFor(rows.filter { it.id !in known }, l)?.let { _reactions.tryEmit(it) }
            }
        }
    }

    companion object {
        /** The wireframe's "shoes 4000" line: an expense this big sends it delulu. */
        val BIG_SPEND = Money(200_000)

        /** Overspent by this much, any further expense sends it delulu too. */
        val DEEP_OVER = Money(150_000)
        private const val STOP_MS = 5_000L

        /** Income at least as big as the expenses that came with it cheers it up; spending worries it, more as today runs over. */
        fun reactionFor(added: List<RecordTxn>, leftToday: Money?): MascotReaction? {
            val counted = added.filter { it.direction != "transfer" && !it.isExcluded }
            val income = counted.filter { it.direction == "in" }.sumOf { it.amount.minor }
            val spent = counted.filter { it.direction == "out" }.sumOf { it.amount.minor }
            val left = leftToday?.minor ?: 0L
            return when {
                income > 0 && income >= spent -> MascotReaction.HAPPY
                spent <= 0 -> null
                spent >= BIG_SPEND.minor || left < -DEEP_OVER.minor -> MascotReaction.DELULU
                left < 0 -> MascotReaction.SAD
                else -> MascotReaction.SPEND
            }
        }
    }
}
