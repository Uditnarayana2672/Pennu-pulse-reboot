package app.pennypulse.feature.speak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.actions.review.SavedBatch
import app.pennypulse.core.ui.components.AmountAttention
import app.pennypulse.core.ui.components.ReviewRowUi
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposedEntry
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
    data class OpenLogger(val entry: ProposedEntry) : ReviewEffect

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
                if (voice != null && voice.entries.size == 1 && voice.id !in handledSingles) {
                    handledSingles += voice.id
                    effects.send(ReviewEffect.OpenLogger(voice.entries.single()))
                    proposals.discard(voice.id)
                } else {
                    batch.value = voice?.takeIf { it.entries.size > 1 }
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
        val rows = b.entries.map { row(it, e, catById, acctById) }
        val amountsNow = b.entries.map { amountOf(it, e.amounts) }
        val ready = b.entries.zip(amountsNow).filter { (entry, amount) -> amount != null && (entry.categoryId != null || entry.newCategoryName != null) }
        ReviewUiState(
            batchId = b.id,
            transcript = b.transcript,
            rows = rows,
            total = Money(ready.sumOf { it.second!!.minor }),
            saveCount = ready.size,
            picker = e.picker,
            categories = cats.filter { !it.archived },
            accounts = liveAccounts,
            busy = e.busy,
            changed = e.changed,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReviewUiState())

    private fun row(
        e: ProposedEntry,
        edits: Edits,
        cats: Map<String, Category>,
        accounts: Map<String, AccountWithBalance>,
    ): ReviewRowUi {
        val category = e.categoryId?.let(cats::get)
        val amountText = edits.amounts[e.id] ?: e.amount?.let { Keypad.minorToPlain(it.minor) }.orEmpty()
        val attention = when {
            amountOf(e, edits.amounts) == null -> AmountAttention.EMPTY
            e.flags[EntryField.AMOUNT] == FieldFlag.SUSPICIOUS && e.id !in edits.amounts -> AmountAttention.SUSPICIOUS
            else -> AmountAttention.NONE
        }
        return ReviewRowUi(
            id = e.id,
            amountText = amountText,
            amountAttention = attention,
            categoryLabel = category?.label ?: e.newCategoryName,
            categoryIcon = category?.icon,
            newCategory = category == null && e.newCategoryName != null,
            income = e.mode == AddMode.INCOME,
            accountLabel = e.accountId?.let { accounts[it]?.account?.name },
            accountGuessed = e.flags[EntryField.ACCOUNT] == FieldFlag.GUESSED,
            note = edits.notes[e.id] ?: e.note.orEmpty(),
            preview = e.preview?.let { it.categoryName to it.usedPercent },
            possibleDuplicate = e.possibleDuplicate,
        )
    }

    private fun amountOf(
        e: ProposedEntry,
        typed: Map<String, String>,
    ): Money? {
        val text = typed[e.id] ?: return e.amount
        return (ExpressionEvaluator.evaluate(text) as? ExpressionResult.Ok)?.amount?.takeIf { it.minor > 0 }
    }

    fun setAmount(
        rowId: String,
        text: String,
    ) {
        amounts.value += rowId to text.filter { it.isDigit() || it == '.' }
    }

    fun setNote(
        rowId: String,
        text: String,
    ) {
        notes.value += rowId to text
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
            for (entry in b.entries) {
                val typedAmount = amounts.value[entry.id]?.let { amountOf(entry, amounts.value) }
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

    private fun editRow(change: (ProposedEntry) -> ProposedEntry) {
        val b = batch.value ?: return
        val rowId = picker.value?.rowId ?: return
        val entry = b.entries.firstOrNull { it.id == rowId } ?: return
        picker.value = null
        viewModelScope.launch { proposals.edit(b.id, change(entry)) }
    }

    private fun entry(rowId: String) = batch.value?.entries?.firstOrNull { it.id == rowId }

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
