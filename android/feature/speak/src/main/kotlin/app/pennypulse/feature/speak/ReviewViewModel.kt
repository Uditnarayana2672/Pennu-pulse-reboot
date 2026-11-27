package app.pennypulse.feature.speak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.actions.review.SavedBatch
import app.pennypulse.core.ui.components.ReviewRowUi
import app.pennypulse.core.ui.components.ReviewRows
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which picker is open over the form, for which row. */
sealed interface ReviewPicker {
    val rowId: String

    data class Category(override val rowId: String, val income: Boolean) : ReviewPicker

    data class Account(override val rowId: String, val income: Boolean) : ReviewPicker
}

data class ReviewUiState(
    val batchId: String? = null,
    val transcript: String? = null,
    val rows: List<ReviewRowUi> = emptyList(),
    val total: Money = Money.ZERO,
    val saveCount: Int = 0,
    val picker: ReviewPicker? = null,
    val categories: List<Category> = emptyList(),
    val accounts: List<AccountWithBalance> = emptyList(),
    val busy: Boolean = false,
    /** The last save found a row that is no longer valid; the marked rows say which. */
    val changed: Boolean = false,
) {
    val open: Boolean get() = batchId != null
}

sealed interface ReviewEffect {
    /** One spoken entry: the logger opens filled instead of the form (PP-D66). */
    data class OpenLogger(val entry: Proposal.Log) : ReviewEffect

    data class Saved(val batch: SavedBatch) : ReviewEffect
}

/**
 * The voice result form (LLD 07, THEME.md §5): the oldest open voice batch, shown over the last page. Typing in an amount or a note
 * stays here until Save, so a keystroke never rewrites the batch; picks and removals go to the [ProposalService] at once.
 */
@HiltViewModel
class ReviewViewModel @Inject constructor(private val proposals: ProposalService, categories: CategoryReader, accounts: AccountReader) : ViewModel() {
    private val amounts = MutableStateFlow<Map<String, String>>(emptyMap())
    private val notes = MutableStateFlow<Map<String, String>>(emptyMap())
    private val picker = MutableStateFlow<ReviewPicker?>(null)
    private val busy = MutableStateFlow(false)
    private val changed = MutableStateFlow(false)
    private val effects = Channel<ReviewEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private val batch = MutableStateFlow<ProposalBatch?>(null)
    private val handledSingles = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            proposals.observeOpen().collect { open ->
                val voice = open.firstOrNull { it.origin == ProposalOrigin.VOICE }
                val single = voice?.proposals?.singleOrNull() as? Proposal.Log
                if (voice != null && single != null && voice.id !in handledSingles) {
                    handledSingles += voice.id
                    effects.send(ReviewEffect.OpenLogger(single))
                    proposals.discard(voice.id)
                } else {
                    batch.value = voice?.takeIf { it.proposals.size > 1 }
                }
            }
        }
    }

    private val lookups = combine(
        categories.observe(CategoryKind.EXPENSE),
        categories.observe(CategoryKind.INCOME),
        accounts.observeAccountsWithBalances(),
    ) { e, i, a -> Triple((e + i).map { it.category }, a.filter { !it.account.isArchived }, a) }

    private val edits = combine(amounts, notes, picker, busy, changed) { a, n, p, b, c -> Edits(a, n, p, b, c) }

    private data class Edits(
        val amounts: Map<String, String>,
        val notes: Map<String, String>,
        val picker: ReviewPicker?,
        val busy: Boolean,
        val changed: Boolean,
    )

    val state = combine(batch, lookups, edits) { b, (cats, liveAccounts, allAccounts), e ->
        if (b == null) return@combine ReviewUiState()
        val catById = cats.associateBy { it.id }
        val acctById = allAccounts.associateBy { it.account.id }
        val names = acctById.mapValues { it.value.account.name }
        val rows = b.proposals.map { ReviewRows.row(it, e.amounts, e.notes, catById, names) }
        val ready = b.proposals.filter { ReviewRows.isReady(it, e.amounts) }
        ReviewUiState(
            batchId = b.id,
            transcript = b.transcript,
            rows = rows,
            total = Money(ready.filterIsInstance<Proposal.Log>().sumOf { ReviewRows.amountOf(it, e.amounts)!!.minor }),
            saveCount = ready.size,
            picker = e.picker,
            categories = cats.filter { !it.archived },
            accounts = liveAccounts,
            busy = e.busy,
            changed = e.changed,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReviewUiState())

    fun setAmount(
        rowId: String,
        text: String,
    ) {
        amounts.value += rowId to ReviewRows.cleanAmount(text)
    }

    fun setNote(
        rowId: String,
        text: String,
    ) {
        notes.value += rowId to text
    }

    /** The row's time line: a picked time is the user's (exact); "Time unknown" drops the time words (LLD 23 §4.1). */
    fun setTime(rowId: String, time: java.time.LocalTime?) {
        val b = batch.value ?: return
        val entry = b.logs.firstOrNull { it.id == rowId } ?: return
        val changed = if (time != null) {
            entry.copy(time = app.pennypulse.domain.behaviour.StatedTime.Exact(time))
        } else {
            entry.copy(time = null, daypart = null)
        }
        viewModelScope.launch { proposals.edit(b.id, changed) }
    }

    fun openCategory(rowId: String) {
        picker.value = ReviewPicker.Category(rowId, entry(rowId)?.mode == AddMode.INCOME)
    }

    fun openAccount(rowId: String) {
        picker.value = ReviewPicker.Account(rowId, entry(rowId)?.mode == AddMode.INCOME)
    }

    fun closePicker() {
        picker.value = null
    }

    fun pickCategory(categoryId: String) = editRow { it.copy(categoryId = categoryId, newCategoryName = null) }

    fun pickAccount(accountId: String?) = editRow { it.copy(accountId = accountId) }

    fun remove(rowId: String) {
        val id = batch.value?.id ?: return
        viewModelScope.launch { proposals.remove(id, rowId) }
    }

    fun discard() {
        val id = batch.value?.id ?: return
        clearLocal()
        viewModelScope.launch { proposals.discard(id) }
    }

    /** Applies what was typed, then saves the batch in one go (LLD 07 §4). */
    fun save() {
        val b = batch.value ?: return
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            for (entry in b.logs) {
                val typedAmount = amounts.value[entry.id]?.let { ReviewRows.amountOf(entry, amounts.value) }
                val typedNote = notes.value[entry.id]
                if (entry.id in amounts.value || typedNote != null) {
                    proposals.edit(b.id, entry.copy(amount = if (entry.id in amounts.value) typedAmount else entry.amount, note = typedNote ?: entry.note))
                }
            }
            when (val result = proposals.confirm(b.id)) {
                is PennyResult.Ok -> {
                    clearLocal()
                    effects.send(ReviewEffect.Saved(result.value))
                }
                is PennyResult.Err -> {
                    amounts.value = emptyMap()
                    notes.value = emptyMap()
                    changed.value = true
                }
            }
            busy.value = false
        }
    }

    fun undo(batchId: String) {
        viewModelScope.launch { proposals.undo(batchId) }
    }

    /** The toast's figure: "Saved 3 · ₹1,500". */
    fun format(total: Money): String = MoneyFormatter.format(total)

    private fun editRow(change: (Proposal.Log) -> Proposal.Log) {
        val b = batch.value ?: return
        val rowId = picker.value?.rowId ?: return
        val entry = b.logs.firstOrNull { it.id == rowId } ?: return
        picker.value = null
        viewModelScope.launch { proposals.edit(b.id, change(entry)) }
    }

    private fun entry(rowId: String) = batch.value?.logs?.firstOrNull { it.id == rowId }

    private fun clearLocal() {
        amounts.value = emptyMap()
        notes.value = emptyMap()
        picker.value = null
        changed.value = false
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
