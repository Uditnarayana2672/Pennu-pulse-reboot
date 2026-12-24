package app.pennypulse.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.note.NoteAnswer
import app.pennypulse.core.actions.note.SyncDayNote
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.EditTransactionInput
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.behaviour.TimeChange
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.budget.HomeView
import app.pennypulse.domain.budget.RecordRow
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.budget.TxnPrefill
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudAccess
import app.pennypulse.domain.localmodel.TextModelController
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.note.DayNotes
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.port.StreakKeeper
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.SpeechSession
import app.pennypulse.domain.voice.SpeechUi
import app.pennypulse.domain.voice.VoiceModelController
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeSheet { Bell, Menu }

/** A cell's picker over Home: the existing category and account lists, the date and time dial, the delete confirm. */
sealed interface HomePicker {
    data class Category(val rowId: String, val kind: CategoryKind) : HomePicker

    /** [side] is null for an expense's or income's account, else the transfer's from or to. */
    data class Account(val rowId: String, val side: TransferSide?) : HomePicker

    data class When(val rowId: String) : HomePicker

    data class Delete(val rowId: String) : HomePicker
}

enum class TransferSide { FROM, TO }

/** One entry as the end-of-day window shows it. */
data class TodayRow(
    val id: String,
    val mode: AddMode,
    /** The person's own words; null when they gave none. */
    val note: String?,
    val amount: Money,
    val categoryId: String?,
    val categoryName: String?,
    val categoryIcon: String?,
    val accountId: String?,
    val accountName: String?,
    val peerAccountName: String?,
    val date: LocalDate,
    val time: LocalTime,
    /** Why this row also shows under Records → To review. */
    val review: ReviewReason? = null,
    /** How it got here, when not typed into the form. */
    val origin: EntryOrigin? = null,
    /** Who a bank message says the money went to or came from. */
    val counterparty: String? = null,
) {
    val description: String get() = note ?: categoryName.orEmpty()
}

data class HomeUiState(
    val data: HomeView? = null,
    val sheet: HomeSheet? = null,
    val today: List<TodayRow> = emptyList(),
    val note: NoteUi = NoteUi(),
    val picker: HomePicker? = null,
    val expenseCategories: List<Category> = emptyList(),
    val incomeCategories: List<Category> = emptyList(),
    val accounts: List<AccountWithBalance> = emptyList(),
    val now: LocalDate = LocalDate.ofEpochDay(0),
    /** The note box's "Today, 4:13 pm", from the injected clock. */
    val time: LocalTime = LocalTime.MIDNIGHT,
    /** Entries waiting for the person, for the "To review" card. */
    val toReview: Int = 0,
    /** The end-of-day window, while it is open. */
    val review: DayReview? = null,
)

/** A day's entries, to be looked through and confirmed (Udit, 25 Dec 2026). */
data class DayReview(val day: LocalDate, val rows: List<TodayRow>)

/** One-off things the screen shows. */
sealed interface HomeEffect {
    /** Lines erased from the note took their entries with them: [lines] puts them back. */
    data class Erased(val day: LocalDate, val count: Int, val lines: List<String>) : HomeEffect

    data object NoteFailed : HomeEffect

    data class Failed(val error: app.pennypulse.domain.result.PennyError) : HomeEffect
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList", "TooManyFunctions")
class HomeViewModel @Inject constructor(
    home: HomeReader,
    private val periods: PeriodNavigator,
    private val streaks: StreakKeeper,
    records: RecordsReader,
    categories: CategoryReader,
    accounts: AccountReader,
    private val lookup: TransactionLookup,
    private val actions: ActionExecutor,
    private val textModel: TextModelController,
    private val voiceModel: VoiceModelController,
    private val notes: DayNotes,
    noteSync: SyncDayNote,
    noteAccess: NoteCloudAccess,
    speechInput: SpeechInput,
    speechRoute: SpeechRoute,
    private val marks: ReviewMarks,
    consent: CloudConsent,
    private val clock: Clock,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val sheet = MutableStateFlow(saved.get<String>("sheet")?.let(HomeSheet::valueOf))
    private val picker = MutableStateFlow<HomePicker?>(null)
    private val speech = SpeechSession(speechInput, speechRoute, viewModelScope)
    private val period = MutableStateFlow<String?>(null)

    private val effects = Channel<HomeEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    internal val note = DayNoteController(viewModelScope, notes, noteSync, consent, noteAccess, clock, saved) { effects.send(it) }

    private val reviewDay = MutableStateFlow<LocalDate?>(null)

    /** The window opens by itself once per run of the app; after that only when asked for. */
    private var offeredReview = false

    private data class Entries(val today: List<TodayRow>, val toReview: Int, val review: DayReview?)

    private val entries = combine(period.filterNotNull().flatMapLatest { records.observe(it) }, marks.observe(), reviewDay) { v, marked, review ->
        val days = v?.model?.days.orEmpty()
        fun rows(on: LocalDate) = days.firstOrNull { it.date == on }?.rows?.map { row(it, marked[it.txn.id]) }.orEmpty()
        val waiting = marked.keys + days.flatMap { d -> d.rows.filter { it.missingCategory }.map { it.txn.id } }
        Entries(
            today = days.firstOrNull { it.isToday }?.rows?.map { row(it, marked[it.txn.id]) }.orEmpty(),
            toReview = waiting.size,
            review = review?.let { DayReview(it, rows(it)) }?.takeIf { it.rows.isNotEmpty() },
        )
    }

    private val lists =
        combine(categories.observe(CategoryKind.EXPENSE), categories.observe(CategoryKind.INCOME), accounts.observeAccountsWithBalances()) { e, i, a ->
            Triple(AddRules.picker(e), AddRules.picker(i), a.filter { !it.account.isArchived })
        }

    private val noteWithModels = combine(note.ui, textModel.availability, voiceModel.view, speech.state) { n, t, v, s ->
        n.copy(textModel = t, voiceModel = ModelAvailability.of(v), speech = s)
    }

    val state = combine(home.observe(), sheet, entries, noteWithModels, combine(picker, lists) { p, l -> p to l }) { d, s, e, n, (p, l) ->
        HomeUiState(
            d, s, e.today, n, p, l.first, l.second, l.third, LocalDate.now(clock), LocalTime.now(clock).withSecond(0).withNano(0),
            e.toReview, e.review,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        refresh()
        viewModelScope.launch { speech.state.collect { if (it is SpeechUi.Done) heard(it.text) } }
    }

    /**
     * Runs on every launch and resume (S-HO-11): the clock may have moved into a new period, and the streak rolls over through every
     * day since the last run. Both are idempotent, so being called often costs nothing.
     */
    fun refresh() {
        viewModelScope.launch {
            runCatching { period.value = periods.prepareCurrent() }
            runCatching { streaks.rollover() }
        }
        note.refresh()
        viewModelScope.launch { runCatching { offerReview() } }
    }

    /**
     * The first open after "Remind me at" shows the day's entries to confirm (Udit, 25 Dec 2026). A day that was never looked at is
     * offered the next morning.
     */
    private suspend fun offerReview() {
        if (offeredReview) return
        val reminder = state.first { it.data != null }.data?.reminder
        val at = reminder?.timeLocal?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: REVIEW_AT
        val now = LocalDateTime.now(clock)
        val due = if (now.toLocalTime() >= at) now.toLocalDate() else now.toLocalDate().minusDays(1)
        if (notes.get(due).reviewed) return
        offeredReview = true
        reviewDay.value = due
    }

    fun openReview() {
        reviewDay.value = LocalDate.now(clock)
    }

    fun closeReview() {
        reviewDay.value = null
    }

    /** Confirm: the day is done and its "have a look" marks are cleared. */
    fun confirmReview(review: DayReview) {
        reviewDay.value = null
        viewModelScope.launch {
            review.rows.forEach { marks.clear(it.id) }
            notes.setReviewed(review.day)
        }
    }

    fun open(s: HomeSheet) {
        sheet.value = s
        saved["sheet"] = s.name
    }

    fun close() {
        sheet.value = null
        saved["sheet"] = null
    }

    // ---- the note box: see [DayNoteController] ----

    fun downloadText() = textModel.download()

    /** The person chose to spend mobile data on it instead of waiting for Wi-Fi. */
    fun downloadTextOnMobileData() = textModel.download(mobileData = true)

    fun downloadVoice() = voiceModel.download()

    /** The orb: listen, or stop and use what was heard. */
    fun onMic() {
        if (speech.state.value is SpeechUi.Listening) speech.stop() else speech.start()
    }

    fun micPermission(granted: Boolean, forever: Boolean) = speech.permissionResult(granted, forever)

    /** Heard words go into the note, where they are read like typed ones. */
    private fun heard(words: String) {
        speech.reset()
        if (words.isNotBlank()) note.heard(words)
    }

    fun setMode(mode: NoteMode) {
        if (mode == NoteMode.TEXT) speech.cancel()
        note.setMode(mode)
    }

    // ---- "Logged today" edits, all through the same edit action as the logger ----

    fun openPicker(p: HomePicker?) {
        picker.value = p
    }

    fun setDescription(id: String, text: String) = edit(id) { it.copy(note = text.trim().ifBlank { null }) }

    fun setAmount(id: String, amount: Money) {
        if (amount.minor > 0) edit(id) { it.copy(amount = amount) }
    }

    fun pickCategory(id: String, categoryId: String) {
        picker.value = null
        edit(id) { it.copy(categoryId = categoryId) }
    }

    fun pickAccount(id: String, side: TransferSide?, accountId: String) {
        picker.value = null
        edit(id) {
            when (side) {
                null -> it.copy(accountId = accountId)
                TransferSide.FROM -> it.copy(fromAccountId = accountId)
                TransferSide.TO -> it.copy(toAccountId = accountId)
            }
        }
    }

    fun pickWhen(id: String, date: LocalDate, time: LocalTime) {
        picker.value = null
        edit(id) { it.copy(date = date, time = TimeChange.Set(time)) }
    }

    fun delete(id: String) {
        picker.value = null
        viewModelScope.launch {
            (actions.run<Unit>(DeleteTransactionAction.NAME, id, CONFIRMED) as? PennyResult.Err)?.let { effects.send(HomeEffect.Failed(it.error)) }
        }
    }

    /** A category or account made from a picker's "New" row goes straight onto the row it was opened for. */
    fun categoryCreated(categoryId: String) {
        pendingQuestion?.let { note.answer(it, NoteAnswer.Category(categoryId)) }
        pendingQuestion = null
        (pendingNew as? HomePicker.Category)?.let { pickCategory(it.rowId, categoryId) }
        pendingNew = null
    }

    fun accountCreated(accountId: String) {
        pendingQuestion?.let { note.answer(it, NoteAnswer.Account(accountId)) }
        pendingQuestion = null
        (pendingNew as? HomePicker.Account)?.let { pickAccount(it.rowId, it.side, accountId) }
        pendingNew = null
    }

    /** The picker whose "New" row was tapped; its dialog is drawn by the shell. */
    fun newFrom(p: HomePicker) {
        pendingNew = p
        picker.value = null
    }

    private var pendingNew: HomePicker? = null

    /** The note question whose "New category" was tapped. */
    private var pendingQuestion: LineQuestion? = null

    fun newForQuestion(q: LineQuestion) {
        pendingQuestion = q
        note.ask(null)
    }

    private fun edit(id: String, change: (TxnEdit) -> TxnEdit) {
        viewModelScope.launch {
            val p = lookup.prefill(id) ?: return@launch
            val result = actions.run<Unit>(EditTransactionAction.NAME, EditTransactionInput(id, change(base(p))))
            (result as? PennyResult.Err)?.let { effects.send(HomeEffect.Failed(it.error)) }
        }
    }

    private fun base(p: TxnPrefill) = TxnEdit(p.amount, p.categoryId, p.date, p.note, p.accountId, p.fromAccountId, p.toAccountId)

    private fun row(r: RecordRow, review: ReviewReason?): TodayRow {
        val t = r.txn
        val mode = when {
            r.isTransfer -> AddMode.TRANSFER
            t.direction == "in" -> AddMode.INCOME
            else -> AddMode.EXPENSE
        }
        return TodayRow(
            id = t.id,
            mode = mode,
            note = t.note?.takeIf { it.isNotBlank() },
            amount = t.amount,
            categoryId = t.categoryId,
            categoryName = t.categoryName,
            categoryIcon = t.categoryIcon,
            accountId = t.accountId,
            accountName = t.accountName,
            peerAccountName = t.peerAccountName,
            date = t.occurredOn,
            time = t.occurredAt.atZone(clock.zone).toLocalTime(),
            review = review,
            origin = t.origin, counterparty = t.counterparty,
        )
    }

    override fun onCleared() {
        speech.cancel()
    }

    private companion object {
        val CONFIRMED = ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)

        /** When no reminder time is set. */
        val REVIEW_AT: LocalTime = LocalTime.of(21, 0)
    }
}
