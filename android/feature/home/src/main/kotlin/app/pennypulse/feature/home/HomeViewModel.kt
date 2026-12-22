package app.pennypulse.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.EditTransactionInput
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.behaviour.TimeChange
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.HomeView
import app.pennypulse.domain.budget.RecordRow
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.budget.TxnPrefill
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.localmodel.NoteGap
import app.pennypulse.domain.localmodel.NoteRead
import app.pennypulse.domain.localmodel.NoteReader
import app.pennypulse.domain.localmodel.TextModelController
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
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
import java.time.LocalTime
import java.util.UUID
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeSheet { Bell, Menu }

/** Text or Voice in the note box. */
enum class NoteMode { TEXT, VOICE }

/** A cell's picker over Home: the existing category and account lists, the date and time dial, the delete confirm. */
sealed interface HomePicker {
    data class Category(val rowId: String, val kind: CategoryKind) : HomePicker

    /** [side] is null for an expense's or income's account, else the transfer's from or to. */
    data class Account(val rowId: String, val side: TransferSide?) : HomePicker

    data class When(val rowId: String) : HomePicker

    data class Delete(val rowId: String) : HomePicker
}

enum class TransferSide { FROM, TO }

/** One row of "Logged today" (Charan's table): type, description and cost first, then category, account, date and time. */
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
) {
    val description: String get() = note ?: categoryName.orEmpty()
}

data class NoteUi(
    val text: String = "",
    val mode: NoteMode = NoteMode.TEXT,
    val textModel: ModelAvailability = ModelAvailability.NotOffered,
    val voiceModel: ModelAvailability = ModelAvailability.NotOffered,
    val speech: SpeechUi = SpeechUi.Idle,
    val busy: Boolean = false,
    /** Why lines stayed in the note after the last tick. */
    val gaps: List<NoteGap> = emptyList(),
    /** The words just heard were put in the note: check them, then tick. */
    val heard: Boolean = false,
    /** Why Penny cloud could not help with the lines that stayed. */
    val cloud: NoteCloudStop = NoteCloudStop.NONE,
    /** The one-time cloud notice, with its question-log switch, while it waits for an answer. */
    val notice: Boolean? = null,
) {
    val voiceReady: Boolean get() = voiceModel == ModelAvailability.Ready

    /** Typing always works (Udit, 22 Dec 2026); Voice needs its model on the phone. */
    val shownMode: NoteMode get() = if (mode == NoteMode.VOICE && voiceReady) NoteMode.VOICE else NoteMode.TEXT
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
)

/** One-off things the screen shows: a toast after a tick, with Undo. */
sealed interface HomeEffect {
    data class Logged(val count: Int, val leftover: Int, val similar: Int, val ids: List<String>, val lines: String) : HomeEffect

    data object Undone : HomeEffect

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
    private val notes: NoteReader,
    speechInput: SpeechInput,
    speechRoute: SpeechRoute,
    private val marks: ReviewMarks,
    private val consent: CloudConsent,
    private val clock: Clock,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val sheet = MutableStateFlow(saved.get<String>("sheet")?.let(HomeSheet::valueOf))
    private val picker = MutableStateFlow<HomePicker?>(null)
    private val note = MutableStateFlow(NoteUi(text = saved["note"] ?: "", mode = saved.get<String>("noteMode")?.let(NoteMode::valueOf) ?: NoteMode.TEXT))
    private val speech = SpeechSession(speechInput, speechRoute, viewModelScope)
    private val period = MutableStateFlow<String?>(null)

    private val effects = Channel<HomeEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    private val today = combine(period.filterNotNull().flatMapLatest { records.observe(it) }, marks.observe()) { v, review ->
        v?.model?.days?.firstOrNull { it.isToday }?.rows?.map { row(it, review[it.txn.id]) }.orEmpty()
    }

    private val lists =
        combine(categories.observe(CategoryKind.EXPENSE), categories.observe(CategoryKind.INCOME), accounts.observeAccountsWithBalances()) { e, i, a ->
            Triple(AddRules.picker(e), AddRules.picker(i), a.filter { !it.account.isArchived })
        }

    private val noteWithModels = combine(note, textModel.availability, voiceModel.view, speech.state) { n, t, v, s ->
        n.copy(textModel = t, voiceModel = ModelAvailability.of(v), speech = s)
    }

    val state = combine(home.observe(), sheet, today, noteWithModels, combine(picker, lists) { p, l -> p to l }) { d, s, t, n, (p, l) ->
        HomeUiState(d, s, t, n, p, l.first, l.second, l.third, LocalDate.now(clock), LocalTime.now(clock).withSecond(0).withNano(0))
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
    }

    fun open(s: HomeSheet) {
        sheet.value = s
        saved["sheet"] = s.name
    }

    fun close() {
        sheet.value = null
        saved["sheet"] = null
    }

    // ---- the note box ----

    fun setNote(text: String) {
        note.update { it.copy(text = text, gaps = emptyList(), heard = false, cloud = NoteCloudStop.NONE, notice = null) }
        saved["note"] = text
    }

    fun setMode(mode: NoteMode) {
        if (mode == NoteMode.TEXT) speech.cancel()
        note.update { it.copy(mode = mode) }
        saved["noteMode"] = mode.name
    }

    fun downloadText() = textModel.download()

    /** The person chose to spend mobile data on it instead of waiting for Wi-Fi. */
    fun downloadTextOnMobileData() = textModel.download(mobileData = true)

    fun downloadVoice() = voiceModel.download()

    /** The orb: listen, or stop and use what was heard. */
    fun onMic() {
        if (speech.state.value is SpeechUi.Listening) speech.stop() else speech.start()
    }

    fun micPermission(granted: Boolean, forever: Boolean) = speech.permissionResult(granted, forever)

    /** Heard words go into the note to be checked (Charan's flow). */
    private fun heard(words: String) {
        speech.reset()
        if (words.isBlank()) return
        val text = note.value.text.trimEnd().let { if (it.isEmpty()) words.trim() else "$it\n${words.trim()}" }
        setNote(text)
        setMode(NoteMode.TEXT)
        note.update { it.copy(heard = true) }
    }

    /** The tick: the complete lines are logged, the rest stay in the note with what they lack. */
    fun submit() {
        val text = note.value.text
        if (text.isBlank() || note.value.busy) return
        note.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            when (val read = notes.read(text)) {
                is PennyResult.Err -> {
                    note.update { it.copy(busy = false) }
                    effects.send(HomeEffect.Failed(read.error))
                }
                is PennyResult.Ok -> log(read.value)
            }
        }
    }

    private suspend fun log(read: NoteRead) {
        val logged = mutableListOf<String>()
        val loggedLines = mutableListOf<String>()
        val failedLines = mutableListOf<String>()
        for (e in read.entries) {
            val id = UUID.randomUUID().toString()
            val draft = TransactionDraft(
                id, e.mode, e.amount, e.categoryId, e.accountId, date = e.date, note = e.note, time = e.time, daypart = e.daypart,
                categoryGuessed = e.guessed,
            )
            when (actions.run<SaveSummary>(LogTransactionAction.NAME, draft)) {
                is PennyResult.Ok -> {
                    logged += id
                    loggedLines += e.line
                }
                is PennyResult.Err -> failedLines += e.line
            }
        }
        val left = (read.leftover.map { it.line } + failedLines).distinct()
        setNote(left.joinToString("\n"))
        // The first line that needs the cloud asks once; Continue reads the waiting lines again.
        val notice = if (read.cloud == NoteCloudStop.NOTICE) consent.questionLog.first() else null
        note.update { it.copy(busy = false, gaps = read.leftover.map { l -> l.gap } + failedLines.map { NoteGap.UNREAD }, cloud = read.cloud, notice = notice) }
        if (logged.isNotEmpty()) {
            val similar = marks.observe().first().count { (id, reason) -> id in logged && reason == ReviewReason.POSSIBLE_DUPLICATE }
            effects.send(HomeEffect.Logged(logged.size, left.size, similar, logged, loggedLines.distinct().joinToString("\n")))
        }
    }

    fun setNoticeLog(on: Boolean) = note.update { it.copy(notice = it.notice?.let { on }) }

    fun acceptNotice() {
        val questionLog = note.value.notice ?: return
        viewModelScope.launch {
            consent.accept(questionLog)
            submit()
        }
    }

    fun declineNotice() = note.update { it.copy(notice = null) }

    /** The toast's Undo: the entries just logged go again (soft delete), and their lines come back to the note. */
    fun undo(ids: List<String>, lines: String) {
        viewModelScope.launch {
            ids.forEach { actions.run<Unit>(DeleteTransactionAction.NAME, it, CONFIRMED) }
            setNote(listOf(lines, note.value.text).filter { it.isNotBlank() }.joinToString("\n"))
            effects.send(HomeEffect.Undone)
        }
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
        (pendingNew ?: return).let { if (it is HomePicker.Category) pickCategory(it.rowId, categoryId) }
        pendingNew = null
    }

    fun accountCreated(accountId: String) {
        (pendingNew ?: return).let { if (it is HomePicker.Account) pickAccount(it.rowId, it.side, accountId) }
        pendingNew = null
    }

    /** The picker whose "New" row was tapped; its dialog is drawn by the shell. */
    fun newFrom(p: HomePicker) {
        pendingNew = p
        picker.value = null
    }

    private var pendingNew: HomePicker? = null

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
        )
    }

    override fun onCleared() {
        speech.cancel()
    }

    private companion object {
        val CONFIRMED = ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)
    }
}
