package app.pennypulse.feature.add

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.data.budget.SaveSummary
import app.pennypulse.core.data.budget.TransactionDraft
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.Instrument
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.ExpressionError
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.KeypadResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.CategoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AddSheet { Categories, AccountPaid, AccountFrom, AccountTo }

data class AddUiState(
    val mode: AddMode = AddMode.EXPENSE,
    val expression: String = "",
    val amount: Money? = null,
    val capHit: Boolean = false,
    val grid: List<Category> = emptyList(),
    val picker: List<Category> = emptyList(),
    val category: Category? = null,
    /** The selected category is not one of the grid tiles, so "Others" is highlighted. */
    val categoryInOthers: Boolean = false,
    val accounts: List<AccountWithBalance> = emptyList(),
    val account: AccountWithBalance? = null,
    val from: AccountWithBalance? = null,
    val to: AccountWithBalance? = null,
    val date: LocalDate = LocalDate.EPOCH,
    val today: LocalDate = LocalDate.EPOCH,
    val timeLabel: String = "",
    val detailsOpen: Boolean = false,
    val merchant: String = "",
    val note: String = "",
    val effectiveBucket: Bucket? = null,
    val bucketOverridden: Boolean = false,
    val showWhy: Boolean = false,
    val why: Why? = null,
    val instrument: Instrument? = null,
    val sheet: AddSheet? = null,
    val save: AddRules.SaveState = AddRules.SaveState.Blocked(AddRules.BlockReason.PickCategory),
    val busy: Boolean = false,
    val error: String? = null,
)

sealed interface AddEffect {
    data class Saved(val summary: SaveSummary) : AddEffect
}

/**
 * The + page. Every field lives in the [SavedStateHandle], so a process death mid-entry restores the page as it was (C-29, S-AD-15).
 * The draft id is minted once and reused until a save succeeds: a double tap, a retry after a lost response, or a restored
 * page can therefore never create two rows (C-30).
 */
@HiltViewModel
class AddViewModel @Inject constructor(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    accountsRepo: AccountRepository,
    private val clock: Clock,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val mode = MutableStateFlow(AddMode.valueOf(saved["mode"] ?: AddMode.EXPENSE.name))
    private val expression = MutableStateFlow<String>(saved["expr"] ?: "")
    private val categoryId = MutableStateFlow<String?>(saved["cat"])
    private val accountId = MutableStateFlow<String?>(saved["acct"])
    private val fromId = MutableStateFlow<String?>(saved["from"])
    private val toId = MutableStateFlow<String?>(saved["to"])
    private val date = MutableStateFlow<String?>(saved["date"])
    private val detailsOpen = MutableStateFlow(saved["details"] ?: false)
    private val merchant = MutableStateFlow<String>(saved["merchant"] ?: "")
    private val note = MutableStateFlow<String>(saved["note"] ?: "")
    private val bucket = MutableStateFlow<String?>(saved["bucket"])
    private val why = MutableStateFlow<String?>(saved["why"])
    private val instrument = MutableStateFlow<String?>(saved["instr"])
    private val sheet = MutableStateFlow<String?>(saved["sheet"])
    private val capHit = MutableStateFlow(false)

    init {
        // "Log yesterday" from Home (S-HO-12): a fresh page opens dated yesterday, with the details open so the date is visible.
        if (saved.get<Boolean>("catchUp") == true && saved.get<Boolean>("catchUpApplied") != true) {
            saved["catchUpApplied"] = true
            if (date.value == null && expression.value.isEmpty()) {
                date.value = LocalDate.now(clock).minusDays(1).toString()
                detailsOpen.value = true
                saved["date"] = date.value
                saved["details"] = true
            }
        }
    }
    private val busy = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val effects = Channel<AddEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private var draftIdValue: String = (saved.get<String>("draft") ?: UUID.randomUUID().toString()).also { saved["draft"] = it }
    private val openedAtMs: Long = saved.get<Long>("opened") ?: clock.millis().also { saved["opened"] = it }
    private var edited: Boolean = saved["edited"] ?: false

    private data class Fields(val mode: AddMode, val expr: String, val cat: String?, val acct: String?, val from: String?, val to: String?, val date: String?)

    private data class Extras(
        val details: Boolean,
        val merchant: String,
        val note: String,
        val bucket: String?,
        val why: String?,
        val instr: String?,
        val sheet: String?,
    )

    private val fields = combine(mode, expression, categoryId, accountId, combine(fromId, toId, date) { f, t, d -> Triple(f, t, d) }) { m, e, c, a, ftd ->
        Fields(m, e, c, a, ftd.first, ftd.second, ftd.third)
    }
    private val extras = combine(detailsOpen, merchant, note, combine(bucket, why, instrument) { b, w, i -> Triple(b, w, i) }, sheet) { d, m, n, bwi, s ->
        Extras(d, m, n, bwi.first, bwi.second, bwi.third, s)
    }
    private val data = combine(
        categories.observe(CategoryKind.EXPENSE),
        categories.observe(CategoryKind.INCOME),
        accountsRepo.observeAccountsWithBalances(),
    ) { e, i, a -> Triple(e, i, a) }

    val state = combine(fields, extras, data, combine(capHit, busy, error) { c, b, e -> Triple(c, b, e) }) { f, x, d, flags ->
        build(f, x, d.first, d.second, d.third, flags)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddUiState())

    private fun build(
        f: Fields,
        x: Extras,
        expenses: List<CategoryWithStats>,
        incomes: List<CategoryWithStats>,
        allAccounts: List<AccountWithBalance>,
        flags: Triple<Boolean, Boolean, String?>,
    ): AddUiState {
        val accounts = allAccounts.filter { !it.account.isArchived }
        val items = if (f.mode == AddMode.INCOME) incomes else expenses
        val grid = AddRules.entryGrid(items)
        val picker = AddRules.picker(items)
        val category = if (f.mode == AddMode.TRANSFER) null else f.cat?.let { id -> picker.firstOrNull { it.id == id } }
        val amount = (ExpressionEvaluator.evaluate(f.expr) as? ExpressionResult.Ok)?.amount
        val today = java.time.LocalDate.now(clock)
        val date = f.date?.let(LocalDate::parse) ?: today
        val byId = accounts.associateBy { it.account.id }
        val from = byId[f.from] ?: accounts.getOrNull(0)
        val to = byId[f.to]?.takeIf { it.account.id != from?.account?.id } ?: accounts.firstOrNull { it.account.id != from?.account?.id }
        val override = x.bucket?.let(Bucket::parse)
        val effective = AddRules.effectiveBucket(f.mode, category?.bucket, override)
        return AddUiState(
            mode = f.mode, expression = f.expr, amount = amount, capHit = flags.first, grid = grid, picker = picker, category = category,
            categoryInOthers = category != null && grid.none { it.id == category.id }, accounts = accounts, account = byId[f.acct],
            from = from, to = to, date = date, today = today, timeLabel = timeLabel(), detailsOpen = x.details, merchant = x.merchant,
            note = x.note, effectiveBucket = effective, bucketOverridden = override != null && override != category?.bucket,
            showWhy = AddRules.showWhy(effective), why = x.why?.let { w -> Why.entries.firstOrNull { it.stored == w } },
            instrument = x.instr?.let { i -> Instrument.entries.firstOrNull { it.stored == i } },
            sheet = x.sheet?.let(AddSheet::valueOf),
            save = AddRules.saveState(f.mode, amount, category != null, from?.account?.id, to?.account?.id),
            busy = flags.second, error = flags.third,
        )
    }

    private fun timeLabel(): String =
        java.time.LocalTime.now(clock).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).lowercase(Locale.ENGLISH)

    fun setMode(m: AddMode) {
        if (m == mode.value) return
        // The comp resets the category, bucket and why on a tab change; the amount and accounts stay.
        mode.value = m
        categoryId.value = null
        bucket.value = null
        why.value = null
        persist()
    }

    fun key(k: String) {
        if (busy.value) return
        if (k == "del") markEdited()
        when (val r = Keypad.press(expression.value, k)) {
            is KeypadResult.Updated -> {
                expression.value = r.expression
                capHit.value = false
            }
            is KeypadResult.Rejected -> capHit.value = r.reason == ExpressionError.AmountTooLarge
        }
        persist()
    }

    fun pickCategory(id: String) {
        if (categoryId.value != null && categoryId.value != id) markEdited()
        categoryId.value = id
        bucket.value = null
        why.value = null
        sheet.value = null
        persist()
    }

    fun pickAccount(side: AddSheet, id: String?) {
        when (side) {
            AddSheet.AccountPaid -> accountId.value = id
            AddSheet.AccountFrom -> {
                fromId.value = id
                // Picking the account that is on the other side swaps them rather than leaving two equal (comp pickAcct).
                if (id != null && id == (state.value.to?.account?.id)) toId.value = state.value.from?.account?.id
            }
            AddSheet.AccountTo -> {
                toId.value = id
                if (id != null && id == (state.value.from?.account?.id)) fromId.value = state.value.to?.account?.id
            }
            AddSheet.Categories -> Unit
        }
        sheet.value = null
        persist()
    }

    fun swapAccounts() {
        val s = state.value
        fromId.value = s.to?.account?.id
        toId.value = s.from?.account?.id
        persist()
    }

    fun openSheet(s: AddSheet?) {
        sheet.value = s?.name
        persist()
    }

    fun toggleDetails() {
        detailsOpen.value = !detailsOpen.value
        persist()
    }

    fun setDate(d: LocalDate) {
        date.value = d.toString().takeUnless { d == LocalDate.now(clock) }
        persist()
    }

    fun setMerchant(v: String) {
        merchant.value = v.take(MAX_TEXT)
        persist()
    }

    fun setNote(v: String) {
        note.value = v.take(MAX_TEXT)
        persist()
    }

    /** Tapping the chip of the category's own bucket clears the override. */
    fun setBucket(b: Bucket) {
        val default = state.value.category?.bucket
        bucket.value = b.name.takeUnless { b == default }
        if (b != Bucket.WANTS) why.value = null
        markEdited()
        persist()
    }

    fun setWhy(w: Why) {
        why.value = w.stored.takeUnless { why.value == w.stored }
        persist()
    }

    fun setInstrument(i: Instrument) {
        instrument.value = i.stored.takeUnless { instrument.value == i.stored }
        persist()
    }

    /** A category created from the picker comes back selected (S-AD-4); an account created inline is auto-selected (S-AC-7). */
    fun categoryCreated(id: String) {
        pickCategory(id)
    }

    fun accountCreated(id: String) {
        // The picker sheet that offered "Add an account" is still open (it is saved state), so its side says where the account goes.
        val side = sheet.value?.let(AddSheet::valueOf)?.takeIf { it != AddSheet.Categories } ?: AddSheet.AccountPaid
        pickAccount(side, id)
    }

    fun clearError() {
        error.value = null
    }

    fun save() {
        val s = state.value
        if (busy.value || s.save !is AddRules.SaveState.Ready) return
        val amount = s.amount ?: return
        busy.value = true
        error.value = null
        viewModelScope.launch {
            try {
                val draft = TransactionDraft(
                    id = draftIdValue, mode = s.mode, amount = amount, categoryId = s.category?.id, accountId = s.account?.account?.id,
                    fromAccountId = s.from?.account?.id, toAccountId = s.to?.account?.id, date = s.date.takeUnless { it == s.today },
                    merchant = s.merchant.takeIf { s.mode != AddMode.TRANSFER }, note = s.note,
                    bucketOverride = s.effectiveBucket.takeIf { s.bucketOverridden }, why = s.why.takeIf { s.showWhy },
                    instrument = s.instrument.takeIf { s.mode != AddMode.TRANSFER },
                    entryDurationMs = (clock.millis() - openedAtMs).coerceIn(0, Int.MAX_VALUE.toLong()).toInt(), editedBeforeSave = edited,
                )
                val summary = transactions.save(draft)
                reset()
                effects.send(AddEffect.Saved(summary))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                error.value = e.message
            } finally {
                busy.value = false
            }
        }
    }

    private fun reset() {
        expression.value = ""
        categoryId.value = null
        accountId.value = null
        fromId.value = null
        toId.value = null
        date.value = null
        detailsOpen.value = false
        merchant.value = ""
        note.value = ""
        bucket.value = null
        why.value = null
        instrument.value = null
        sheet.value = null
        mode.value = AddMode.EXPENSE
        draftIdValue = UUID.randomUUID().toString()
        saved["opened"] = clock.millis()
        edited = false
        persist()
    }

    private fun markEdited() {
        edited = true
    }

    private fun persist() {
        saved["mode"] = mode.value.name
        saved["expr"] = expression.value
        saved["cat"] = categoryId.value
        saved["acct"] = accountId.value
        saved["from"] = fromId.value
        saved["to"] = toId.value
        saved["date"] = date.value
        saved["details"] = detailsOpen.value
        saved["merchant"] = merchant.value
        saved["note"] = note.value
        saved["bucket"] = bucket.value
        saved["why"] = why.value
        saved["instr"] = instrument.value
        saved["sheet"] = sheet.value
        saved["draft"] = draftIdValue
        saved["edited"] = edited
    }

    private companion object {
        const val MAX_TEXT = 120
    }
}
