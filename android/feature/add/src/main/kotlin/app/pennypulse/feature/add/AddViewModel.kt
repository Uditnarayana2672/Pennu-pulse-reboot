package app.pennypulse.feature.add

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.EditTransactionInput
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.StoredTime
import app.pennypulse.domain.behaviour.TimeBasis
import app.pennypulse.domain.behaviour.TimeChange
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.allows
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.ExpressionError
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.KeypadResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.rules.CheckContext
import app.pennypulse.rules.CheckDraft
import app.pennypulse.rules.CheckOutcome
import app.pennypulse.rules.PostLogCard
import app.pennypulse.rules.PostLogResults
import app.pennypulse.rules.PreSaveCheck
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AddSheet { Categories, AccountPaid, AccountFrom, AccountTo }

/** Before the clock is read. Not `LocalDate.EPOCH`: that field needs API 34 and minSdk is 26. */
private val UNSET_DATE: LocalDate = LocalDate.ofEpochDay(0)

data class AddUiState(
    /** The logger is a sheet over the current screen (P7 §0.2.2); closed, it draws nothing. */
    val open: Boolean = false,
    /** Edit mode: the type is fixed (no tabs), and saving rewrites [AddMode] row(s) of this transaction. */
    val editing: Boolean = false,
    val mode: AddMode = AddMode.EXPENSE,
    val expression: String = "",
    val amount: Money? = null,
    val capHit: Boolean = false,
    val grid: List<Category> = emptyList(),
    val picker: List<Category> = emptyList(),
    val category: Category? = null,
    /** The selected category is not one of the grid tiles, so "Others" is highlighted and shows it. */
    val categoryInOthers: Boolean = false,
    val accounts: List<AccountWithBalance> = emptyList(),
    val account: AccountWithBalance? = null,
    val from: AccountWithBalance? = null,
    val to: AccountWithBalance? = null,
    val date: LocalDate = UNSET_DATE,
    val today: LocalDate = UNSET_DATE,
    val note: String = "",
    val sheet: AddSheet? = null,
    /** What a save would still need right now. */
    val missing: Set<AddRules.Missing> = emptySet(),
    /** The red states on screen: what the last save attempt found missing and is still missing (each clears once fixed). */
    val errors: Set<AddRules.Missing> = emptySet(),
    /** Bumped by every rejected save so the erroring fields shake once (P7 §0.2.6). */
    val shake: Int = 0,
    val busy: Boolean = false,
    /** Why the last save was refused; the screen turns it into today's text (S1-C5). */
    val error: PennyError? = null,
    /** The "Check before saving" dialog, open while the mistake check has a suggestion (S4-C1). */
    val check: MistakeDialog? = null,
    /** Edit mode only: the entry's time line as it will be saved (LLD 23 §4.1). Null on a new entry: the add screen gets no time field. */
    val time: StoredTime? = null,
)

/**
 * What the dialog shows (THEME.md §5). [fixAmount] / [fixCategory] are the suggested fix (either may equal the entry), [usual] the
 * amount it was compared with and [keyword] the note word behind it. [fixPicked] is the chosen pick row; the fix is chosen first.
 */
data class MistakeDialog(
    val amount: Money,
    val category: Category,
    val fixAmount: Money,
    val fixCategory: Category,
    val usual: Money?,
    val keyword: String?,
    val patternKeys: List<String>,
    val fixPicked: Boolean = true,
)

sealed interface AddEffect {
    /**
     * [card] is the post-log line chosen for this save, or null when nothing fires (the toast keeps its usual second line). [pulse]:
     * every new, same-day, non-transfer save gets the heartbeat and haptic; edits, backfills and transfers do not (S4-C9).
     */
    data class Saved(val summary: SaveSummary, val card: PostLogCard? = null, val pulse: Boolean = false) : AddEffect

    data object Updated : AddEffect
}

/**
 * The logger, for adding and for editing (P7 §0.2). It is owned by the activity and drawn as a sheet over whatever screen is
 * showing. Every field lives in the [SavedStateHandle], so a process death mid-entry, or mid-edit, restores it as it was (C-29,
 * S-AD-15). The draft id is minted once per opening and reused until a save succeeds: a double tap, a retry after a lost response,
 * or a restored page can therefore never create two rows (C-30).
 */
@HiltViewModel
class AddViewModel @Inject constructor(
    private val transactions: TransactionLookup,
    private val categories: CategoryReader,
    accountsRepo: AccountReader,
    private val actions: ActionExecutor,
    private val clock: Clock,
    private val saved: SavedStateHandle,
    private val mistakeCheck: PreSaveCheck,
    private val gate: FeatureGate,
    private val afterLog: AfterLogPreferences,
    private val postLog: PostLogResults,
) : ViewModel() {
    private val open = MutableStateFlow(saved["open"] ?: false)
    private val editId = MutableStateFlow<String?>(saved["editId"])
    private val mode = MutableStateFlow(AddMode.valueOf(saved["mode"] ?: AddMode.EXPENSE.name))
    private val expression = MutableStateFlow<String>(saved["expr"] ?: "")
    private val categoryId = MutableStateFlow<String?>(saved["cat"])
    private val accountId = MutableStateFlow<String?>(saved["acct"])
    private val fromId = MutableStateFlow<String?>(saved["from"])
    private val toId = MutableStateFlow<String?>(saved["to"])
    private val date = MutableStateFlow<String?>(saved["date"])
    private val note = MutableStateFlow<String>(saved["note"] ?: "")
    private val sheet = MutableStateFlow<String?>(saved["sheet"])
    private val capHit = MutableStateFlow(false)
    private val attempted = MutableStateFlow<Set<AddRules.Missing>>(emptySet())
    private val shake = MutableStateFlow(0)
    private val busy = MutableStateFlow(false)
    private val error = MutableStateFlow<PennyError?>(null)
    private val check = MutableStateFlow<MistakeDialog?>(null)

    /** Edit mode: the stored time and the user's change to it from the time sheet. */
    private data class EditTime(val stored: StoredTime, val change: TimeChange = TimeChange.Keep) {
        val shown: StoredTime get() = when (change) {
            TimeChange.Keep -> stored
            is TimeChange.Set -> StoredTime(TimeBasis.USER_EXACT, change.time, Daypart.of(change.time))
            TimeChange.Clear -> StoredTime.UNKNOWN
        }
    }
    private val editTime = MutableStateFlow<EditTime?>(null)
    private val effects = Channel<AddEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private var draftIdValue: String = (saved.get<String>("draft") ?: UUID.randomUUID().toString()).also { saved["draft"] = it }
    private var openedAtMs: Long = saved.get<Long>("opened") ?: clock.millis().also { saved["opened"] = it }
    private var edited: Boolean = saved["edited"] ?: false

    private data class Fields(val mode: AddMode, val expr: String, val cat: String?, val acct: String?, val from: String?, val to: String?, val date: String?)

    private data class Extras(
        val open: Boolean,
        val editId: String?,
        val note: String,
        val sheet: String?,
        val check: MistakeDialog?,
        val time: StoredTime? = null,
    )

    private val fields = combine(mode, expression, categoryId, accountId, combine(fromId, toId, date) { f, t, d -> Triple(f, t, d) }) { m, e, c, a, ftd ->
        Fields(m, e, c, a, ftd.first, ftd.second, ftd.third)
    }
    private val extras = combine(open, editId, note, sheet, combine(check, editTime) { k, t -> k to t }) { o, id, n, s, kt ->
        Extras(o, id, n, s, kt.first, kt.second?.shown)
    }
    private val data = combine(
        categories.observe(CategoryKind.EXPENSE),
        categories.observe(CategoryKind.INCOME),
        accountsRepo.observeAccountsWithBalances(),
    ) { e, i, a -> Triple(e, i, a) }

    private data class Flags(val capHit: Boolean, val busy: Boolean, val error: PennyError?, val attempted: Set<AddRules.Missing>, val shake: Int)

    val state = combine(fields, extras, data, combine(capHit, busy, error, attempted, shake) { c, b, e, a, k -> Flags(c, b, e, a, k) }) { f, x, d, flags ->
        build(f, x, d.first, d.second, d.third, flags)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddUiState())

    private fun build(
        f: Fields,
        x: Extras,
        expenses: List<CategoryWithStats>,
        incomes: List<CategoryWithStats>,
        allAccounts: List<AccountWithBalance>,
        flags: Flags,
    ): AddUiState {
        val accounts = allAccounts.filter { !it.account.isArchived }
        val items = if (f.mode == AddMode.INCOME) incomes else expenses
        val grid = AddRules.entryGrid(items)
        val picker = AddRules.picker(items)
        // An edit may keep an archived category or account, so look ids up among every row, not only the pickable ones.
        val category = if (f.mode == AddMode.TRANSFER) null else f.cat?.let { id -> items.firstOrNull { it.category.id == id }?.category }
        val amount = (ExpressionEvaluator.evaluate(f.expr) as? ExpressionResult.Ok)?.amount
        val today = LocalDate.now(clock)
        val date = f.date?.let(LocalDate::parse) ?: today
        val byId = allAccounts.associateBy { it.account.id }
        // P7 had no account preselected; since Charan's home item 12 (19 Dec 2026) a new expense or income starts on the primary
        // account, if there is one. Transfers still pick both sides.
        val from = byId[f.from]
        val to = byId[f.to]
        val account = byId[f.acct] ?: accounts.firstOrNull { it.account.isPrimary }.takeIf { x.editId == null && f.mode != AddMode.TRANSFER }
        val missing = AddRules.missing(f.mode, amount, category?.id, account?.account?.id, from?.account?.id, to?.account?.id)
        return AddUiState(
            open = x.open, editing = x.editId != null, mode = f.mode, expression = f.expr, amount = amount, capHit = flags.capHit, grid = grid,
            picker = picker, category = category, categoryInOthers = category != null && grid.none { it.id == category.id }, accounts = accounts,
            account = account, from = from, to = to, date = date, today = today, note = x.note,
            sheet = x.sheet?.let(AddSheet::valueOf), missing = missing, errors = flags.attempted intersect missing, shake = flags.shake,
            busy = flags.busy, error = flags.error, check = x.check, time = x.time.takeIf { x.editId != null },
        )
    }

    /** The ⊕ button, "Log an expense", a reminder tap. [catchUp] is Home's "Log yesterday" (S-HO-12); [categoryId] the onboarding hand-off (S-ON-6). */
    fun openAdd(catchUp: Boolean = false, categoryId: String? = null) {
        reset()
        if (catchUp) date.value = LocalDate.now(clock).minusDays(1).toString()
        this.categoryId.value = categoryId
        open.value = true
        persist()
    }

    /** A lock-safe quick add (PP-D21): no history is read for the mistake check and no post-log line is asked for. Set by the host. */
    var lockSafe: Boolean = false

    private val flash = MutableStateFlow(0)

    /** Bumped each time the logger opens filled from voice: the filled fields flash once in `hi` (THEME.md §6). */
    val fillFlash: StateFlow<Int> = flash

    /**
     * One spoken entry opens the logger filled instead of the review form (PP-D66, LLD 07 §3). Saving it is a normal manual save:
     * the user checks it here. Anything the voice left out stays empty.
     */
    fun openFilled(
        mode: AddMode,
        amount: Money?,
        categoryId: String?,
        accountId: String?,
        date: LocalDate?,
        noteText: String?,
    ) {
        reset()
        this.mode.value = mode
        expression.value = amount?.let { Keypad.minorToPlain(it.minor) }.orEmpty()
        this.categoryId.value = categoryId
        this.accountId.value = accountId
        this.date.value = date?.toString()?.takeUnless { date == LocalDate.now(clock) }
        note.value = noteText.orEmpty()
        open.value = true
        flash.value += 1
        persist()
    }

    /** Edit on the transaction sheet: the same logger, prefilled (P7 §0.2.1). Does nothing if the row has gone. */
    fun openEdit(id: String) {
        viewModelScope.launch {
            val p = transactions.prefill(id) ?: return@launch
            reset()
            editId.value = p.id
            mode.value = p.mode
            expression.value = Keypad.minorToPlain(p.amount.minor)
            categoryId.value = p.categoryId
            accountId.value = p.accountId
            fromId.value = p.fromAccountId
            toId.value = p.toAccountId
            date.value = p.date.toString().takeUnless { p.date == LocalDate.now(clock) }
            note.value = p.note.orEmpty()
            editTime.value = EditTime(p.time)
            // S4-C9: an edit is checked again only if its amount or category changes.
            saved["origAmt"] = p.amount.minor
            saved["origCat"] = p.categoryId
            open.value = true
            persist()
        }
    }

    fun close() {
        open.value = false
        sheet.value = null
        error.value = null
        check.value = null
        persist()
    }

    fun setMode(m: AddMode) {
        if (m == mode.value || editId.value != null) return
        // The comp resets the category and the error marks on a tab change; the amount and accounts stay.
        mode.value = m
        categoryId.value = null
        attempted.value = emptySet()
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
        sheet.value = null
        persist()
    }

    fun pickAccount(side: AddSheet, id: String?) {
        when (side) {
            AddSheet.AccountPaid -> accountId.value = id
            AddSheet.AccountFrom -> {
                // Picking the account that is on the other side swaps them rather than leaving two equal (comp pickAcct).
                if (id != null && id == toId.value) toId.value = fromId.value
                fromId.value = id
            }
            AddSheet.AccountTo -> {
                if (id != null && id == fromId.value) fromId.value = toId.value
                toId.value = id
            }
            AddSheet.Categories -> Unit
        }
        sheet.value = null
        persist()
    }

    fun swapAccounts() {
        val f = fromId.value
        fromId.value = toId.value
        toId.value = f
        persist()
    }

    fun openSheet(s: AddSheet?) {
        sheet.value = s?.name
        persist()
    }

    fun setDate(d: LocalDate) {
        date.value = d.toString().takeUnless { d == LocalDate.now(clock) }
        persist()
    }

    /** The time sheet on the edit screen: a picked time is the user's and authoritative; "Time unknown" clears it (LLD 23 §4.1). */
    fun setTime(t: java.time.LocalTime?) {
        editTime.value = editTime.value?.copy(change = t?.let { TimeChange.Set(it) } ?: TimeChange.Clear)
    }

    fun setNote(v: String) {
        note.value = v.take(MAX_TEXT)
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

    /**
     * The save button is never disabled (P7 §0.2.6). With something missing it marks those fields, shakes them once and saves nothing;
     * the marks clear one by one as the fields are filled.
     */
    fun save() {
        val s = state.value
        if (busy.value) return
        if (s.missing.isNotEmpty()) {
            attempted.value = s.missing
            shake.value += 1
            return
        }
        val amount = s.amount ?: return
        busy.value = true
        error.value = null
        viewModelScope.launch {
            guarded {
                val dialog = suggestion(s, amount)
                if (dialog != null) check.value = dialog else commit(s, amount, s.category?.id, emptyList())
            }
        }
    }

    /** A pick row in the "Check before saving" dialog. */
    fun pickCheck(fix: Boolean) {
        check.value = check.value?.copy(fixPicked = fix)
    }

    /** Close (✕, scrim, back): nothing is saved and the logger stays as it was. */
    fun dismissCheck() {
        check.value = null
    }

    /**
     * The dialog's Save. The fix fills the logger with the suggested amount and category and saves them; "It's right" saves the entry
     * as it is and remembers the pattern, in the same transaction, so it is never flagged again (S4-C1, A6).
     */
    fun saveCheck() {
        val d = check.value ?: return
        if (busy.value) return
        check.value = null
        busy.value = true
        error.value = null
        if (d.fixPicked) {
            expression.value = Keypad.minorToPlain(d.fixAmount.minor)
            categoryId.value = d.fixCategory.id
            persist()
        }
        val s = state.value
        viewModelScope.launch {
            guarded {
                if (d.fixPicked) {
                    commit(s, d.fixAmount, d.fixCategory.id, emptyList())
                } else {
                    commit(s, d.amount, d.category.id, d.patternKeys)
                }
            }
        }
    }

    /**
     * S4-C1: a manual expense is checked before it is written, when the gate allows `mistake_check` and Settings has it on. An edit
     * is checked only if its amount or category changed (S4-C9). The check never blocks: any failure just saves.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun suggestion(s: AddUiState, amount: Money): MistakeDialog? {
        val category = s.category ?: return null
        if (s.mode != AddMode.EXPENSE || lockSafe) return null
        val editing = editId.value
        if (editing != null && amount.minor == saved.get<Long>("origAmt") && category.id == saved.get<String>("origCat")) return null
        return try {
            if (!gate.allows(FeatureKeys.MISTAKE_CHECK) || !afterLog.prefs.first().checkUnusualAmounts) return null
            val active = s.picker.associateBy { it.id }
            when (val out = mistakeCheck.check(CheckDraft(amount.minor, category.id, s.note), CheckContext(active.keys))) {
                CheckOutcome.LooksFine -> null
                is CheckOutcome.Suggest -> MistakeDialog(
                    amount = amount,
                    category = category,
                    fixAmount = Money(out.amountMinor),
                    fixCategory = active[out.categoryId] ?: return null,
                    usual = out.usualMinor?.let(::Money),
                    keyword = out.keyword,
                    patternKeys = out.patternKeys,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    /** Saves through the executor as before, with [amount] and [category] as decided (P8: every write is an action). */
    private suspend fun commit(s: AddUiState, amount: Money, category: String?, suppressions: List<String>) {
        val editing = editId.value
        if (editing != null) {
            val edit = TxnEdit(
                amount, category, s.date, s.note, s.account?.account?.id, s.from?.account?.id, s.to?.account?.id, suppressions,
                time = editTime.value?.change ?: TimeChange.Keep,
            )
            when (val result = actions.run<Unit>(EditTransactionAction.NAME, EditTransactionInput(editing, edit))) {
                is PennyResult.Ok -> {
                    close()
                    effects.send(AddEffect.Updated)
                }
                is PennyResult.Err -> error.value = result.error
            }
        } else {
            val draft = TransactionDraft(
                id = draftIdValue, mode = s.mode, amount = amount, categoryId = category, accountId = s.account?.account?.id,
                fromAccountId = s.from?.account?.id, toAccountId = s.to?.account?.id, date = s.date.takeUnless { it == s.today },
                note = s.note, entryDurationMs = (clock.millis() - openedAtMs).coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
                editedBeforeSave = edited, mistakeSuppressions = suppressions,
            )
            when (val result = actions.run<SaveSummary>(LogTransactionAction.NAME, draft)) {
                is PennyResult.Ok -> {
                    close()
                    reset()
                    announce(draft.id, result.value, backfill = s.date.isBefore(s.today))
                }
                is PennyResult.Err -> error.value = result.error
            }
        }
    }

    /**
     * Tells the screen about a finished save. A new, same-day, non-transfer save gets the pulse and asks the post-log slot for its one
     * line (S4-C2, S4-C9). The wait happens off the save, so the logger is free at once.
     */
    private fun announce(id: String, summary: SaveSummary, backfill: Boolean) {
        val rewarded = !summary.duplicate && !backfill && summary.mode != AddMode.TRANSFER
        viewModelScope.launch {
            effects.send(AddEffect.Saved(summary, card = if (rewarded && !lockSafe) postLog.cardFor(id) else null, pulse = rewarded))
        }
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            error.value = PennyError.Unexpected(e::class.simpleName ?: "unknown")
        } finally {
            busy.value = false
        }
    }

    private fun reset() {
        editId.value = null
        editTime.value = null
        saved.remove<Long>("origAmt")
        saved.remove<String>("origCat")
        check.value = null
        expression.value = ""
        categoryId.value = null
        accountId.value = null
        fromId.value = null
        toId.value = null
        date.value = null
        note.value = ""
        sheet.value = null
        mode.value = AddMode.EXPENSE
        capHit.value = false
        error.value = null
        attempted.value = emptySet()
        draftIdValue = UUID.randomUUID().toString()
        openedAtMs = clock.millis()
        saved["opened"] = openedAtMs
        edited = false
        persist()
    }

    private fun markEdited() {
        edited = true
    }

    private fun persist() {
        saved["open"] = open.value
        saved["editId"] = editId.value
        saved["mode"] = mode.value.name
        saved["expr"] = expression.value
        saved["cat"] = categoryId.value
        saved["acct"] = accountId.value
        saved["from"] = fromId.value
        saved["to"] = toId.value
        saved["date"] = date.value
        saved["note"] = note.value
        saved["sheet"] = sheet.value
        saved["draft"] = draftIdValue
        saved["edited"] = edited
    }

    private companion object {
        const val MAX_TEXT = 120
    }
}
