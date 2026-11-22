package app.pennypulse.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.actions.review.SavedBatch
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.core.ai.harness.EntryDesk
import app.pennypulse.core.ai.harness.Harness
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.SettingsDesk
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.TraceRecorder
import app.pennypulse.core.ai.harness.UserMessage
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.config.AllowanceInfo
import app.pennypulse.core.config.AllowanceSource
import app.pennypulse.core.ui.components.ReviewRowUi
import app.pennypulse.core.ui.components.ReviewRows
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.EntryValues
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualSpec
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch

/** What the thread draws, top to bottom (LLD 11 §1). Keys are stable for the LazyColumn. */
sealed interface ChatItem {
    val key: String

    data class User(override val key: String, val text: String, val at: Instant) : ChatItem

    data class Answer(override val key: String, val text: String, val trace: Trace?, val visuals: List<VisualSpec>) : ChatItem

    data class Note(override val key: String, val text: String) : ChatItem

    /** The review form under a message that proposed entries; [savedCount] once it was saved. */
    data class Form(
        override val key: String,
        val batchId: String,
        val rows: List<ReviewRowUi>,
        val total: Money,
        val saveCount: Int,
        val savedCount: Int? = null,
    ) : ChatItem
}

/** A delete waiting for the person's yes (AI-U07): what is shown in the dialog. Nothing is deleted until they confirm. */
data class DeleteAsk(val entryId: String, val title: String?, val amount: Money, val date: java.time.LocalDate)

/** Which picker is open over the thread, for which row of which batch. */
data class ChatPicker(val batchId: String, val rowId: String, val account: Boolean, val income: Boolean)

data class ChatUiState(
    val items: List<ChatItem> = emptyList(),
    val input: String = "",
    val background: ChatBackground = ChatBackground.TRANSLUCENT,
    val openTraces: Set<String> = emptySet(),
    val picker: ChatPicker? = null,
    val categories: List<Category> = emptyList(),
    val accounts: List<AccountWithBalance> = emptyList(),
    val busy: Boolean = false,
    /** The allowance line under the composer: uses left, used up, or not in the plan (LLD 05 §7). */
    val allowance: AllowanceInfo? = null,
    /** A cloud question needs the person to sign in: the host opens Google's sheet (moment 2 of PP-D30). */
    val signInRequested: Boolean = false,
    /** A delete the person has to confirm in a dialog. */
    val deleteAsk: DeleteAsk? = null,
) {
    val typing: Boolean get() = input.isNotBlank()
    val empty: Boolean get() = items.isEmpty()
}

sealed interface ChatEffect {
    data class Saved(val batch: SavedBatch) : ChatEffect

    /** A setting was applied at once (P13 part G): the toast says what changed and offers [undoLabel]. */
    data class SettingApplied(val text: String, val undoLabel: String, val undoId: String) : ChatEffect

    /** Chat opens a screen for the person (navigation, and every account-level action: H9). */
    data class OpenScreen(val screenId: String, val periodId: String?, val categoryId: String?) : ChatEffect

    /** The entry is deleted, after the person said yes. */
    data object Deleted : ChatEffect
}

/**
 * Ask Penny (LLD 11, PP-D68–PP-D70). A sent message is kept on the phone and goes through the AI harness (LLD 21, P13 part E): the
 * harness checks the gate, shapes the message through the privacy floor, has it understood and routed. Logged entries show as the same
 * review form as voice and save only when the person taps Save (LLD 07); ask-backs, template replies and refusals show as Penny's
 * answers with the trace of what really ran. The live trace, chips and gate UI are part H.
 */
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chat: ChatStore,
    private val proposals: ProposalService,
    looks: ChatPreferences,
    categories: CategoryReader,
    accounts: AccountReader,
    private val harness: Harness,
    private val auth: AuthSession,
    private val allowance: AllowanceSource,
    private val settings: SettingsDesk,
    private val entries: EntryDesk,
) : ViewModel() {
    private val deleteAsk = MutableStateFlow<DeleteAsk?>(null)
    private val input = MutableStateFlow("")
    private val openTraces = MutableStateFlow<Set<String>>(emptySet())
    private val picker = MutableStateFlow<ChatPicker?>(null)
    private val busy = MutableStateFlow(false)
    private val allowanceTick = MutableStateFlow(0)
    private val signInRequested = MutableStateFlow(false)
    private val amounts = MutableStateFlow<Map<String, String>>(emptyMap())
    private val notes = MutableStateFlow<Map<String, String>>(emptyMap())
    private val saved = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val effects = Channel<ChatEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    /** The last message handed to the harness, asked again after a sign-in it needed. */
    private var lastAsked: String? = null
    private var waitJob: Job? = null

    private data class Lookups(val categories: List<Category>, val accounts: List<AccountWithBalance>, val all: List<AccountWithBalance>)

    private data class Local(
        val input: String,
        val openTraces: Set<String>,
        val picker: ChatPicker?,
        val busy: Boolean,
        val amounts: Map<String, String>,
        val notes: Map<String, String>,
        val saved: Map<String, Int>,
        val signIn: Boolean,
    )

    private val lookups = combine(categories.observe(CategoryKind.EXPENSE), categories.observe(CategoryKind.INCOME), accounts.observeAccountsWithBalances()) {
            e,
            i,
            a,
        ->
        Lookups((e + i).map { it.category }, a.filter { !it.account.isArchived }, a)
    }

    private data class Screen(val input: String, val openTraces: Set<String>, val picker: ChatPicker?, val busy: Boolean, val signIn: Boolean = false)

    private val screen = combine(
        combine(input, openTraces, picker, busy, allowanceTick) { a, b, c, d, _ -> Screen(a, b, c, d) },
        signInRequested,
    ) { s, signIn -> s.copy(signIn = signIn) }

    private val local = combine(
        screen,
        combine(amounts, notes, saved) { a, b, c -> Triple(a, b, c) },
    ) { s, (a, n, done) -> Local(s.input, s.openTraces, s.picker, s.busy, a, n, done, s.signIn) }

    val state = combine(
        combine(chat.observeCurrent(), proposals.observeOpen(), looks.background, lookups, local) { messages, open, background, l, x ->
            arrayOf(messages, open, background, l, x)
        },
        deleteAsk,
    ) { parts, ask ->
        @Suppress("UNCHECKED_CAST")
        val messages = parts[0] as List<ChatMessage>

        @Suppress("UNCHECKED_CAST")
        val open = parts[1] as List<ProposalBatch>
        val background = parts[2] as ChatBackground
        val l = parts[3] as Lookups
        val x = parts[4] as Local
        ChatUiState(
            deleteAsk = ask,
            items = items(messages, open.associateBy { it.id }, l, x),
            input = x.input,
            background = background,
            openTraces = x.openTraces,
            picker = x.picker,
            categories = l.categories.filter { !it.archived },
            accounts = l.accounts,
            busy = x.busy,
            allowance = allowance.allowance(),
            signInRequested = x.signIn,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ChatUiState())

    private fun items(
        messages: List<ChatMessage>,
        open: Map<String, ProposalBatch>,
        l: Lookups,
        x: Local,
    ): List<ChatItem> {
        val cats = l.categories.associateBy { it.id }
        val names = l.all.associate { it.account.id to it.account.name }
        return messages.flatMap { m ->
            val item = when (m.role) {
                ChatRole.USER -> ChatItem.User(m.id, m.text, m.createdAt)
                ChatRole.ASSISTANT -> ChatItem.Answer(m.id, m.text, m.trace, m.visuals.mapNotNull(VisualCodec::decode))
                ChatRole.NOTE -> ChatItem.Note(m.id, m.text)
            }
            val batchId = m.proposalBatchId ?: return@flatMap listOf(item)
            val batch = open[batchId]
            val form = when {
                batch != null && batch.status == BatchStatus.OPEN -> {
                    val ready = batch.proposals.filter { ReviewRows.isReady(it, x.amounts) }
                    ChatItem.Form(
                        key = "form-$batchId",
                        batchId = batchId,
                        rows = batch.proposals.map { ReviewRows.row(it, x.amounts, x.notes, cats, names) },
                        total = Money(ready.filterIsInstance<Proposal.Log>().sumOf { ReviewRows.amountOf(it, x.amounts)!!.minor }),
                        saveCount = ready.size,
                    )
                }
                x.saved[batchId] != null -> ChatItem.Form("form-$batchId", batchId, emptyList(), Money.ZERO, 0, savedCount = x.saved[batchId])
                else -> null
            }
            listOfNotNull(item, form)
        }
    }

    fun setInput(text: String) {
        input.value = text
    }

    /**
     * Send (or a suggestion chip). The message is always kept on the phone, then handed to the harness, which applies the gate (not in
     * the plan, allowance used up, switched off) before anything leaves the phone (LLD 05 §7, LLD 21 §7.3).
     */
    fun send(text: String = input.value) {
        val message = text.trim()
        if (message.isEmpty()) return
        input.value = ""
        viewModelScope.launch {
            chat.append(ChatRole.USER, message)
            ask(message)
            allowanceTick.value++
        }
    }

    private suspend fun ask(message: String) {
        lastAsked = message
        show(harness.handle(UserMessage(message)))
    }

    /**
     * Writes one harness run into the thread: a form for new rows, Penny's lines for ask-backs and replies, a note when it stopped.
     * The trace of what ran goes with the first of them. Part H replaces this with the live trace.
     */
    private suspend fun show(run: Flow<HarnessEvent>) {
        val events = run.toList()
        val trace = TraceRecorder.fold(events)
        var traced = false
        fun traceOnce(): Trace? = if (traced) null else trace.also { traced = true }
        for (e in events) {
            when (e) {
                is HarnessEvent.Proposed -> e.batchIds.filter { !e.joined || it != e.batchIds.first() }.forEach {
                    chat.append(ChatRole.ASSISTANT, "", traceOnce(), proposalBatchId = it)
                }
                is HarnessEvent.Asked -> chat.append(ChatRole.ASSISTANT, e.card.text ?: e.card.chips.joinToString(" · ") { it.label }, traceOnce())
                is HarnessEvent.Replied -> {
                    chat.append(ChatRole.ASSISTANT, e.text, traceOnce(), visuals = e.visuals)
                    // Part H draws chips; until then the one that matters is the Undo of a setting applied at once.
                    e.chips.firstNotNullOfOrNull { c -> (c.action as? ChipAction.UndoSetting)?.let { c.label to it.undoId } }
                        ?.let { (label, id) -> effects.send(ChatEffect.SettingApplied(e.text, label, id)) }
                }
                is HarnessEvent.OpenScreen -> effects.send(ChatEffect.OpenScreen(e.screenId, e.periodId, e.categoryId))
                is HarnessEvent.ConfirmDelete -> deleteAsk.value = DeleteAsk(e.entryId, titleOf(e.entry), e.entry.amount, e.entry.date)
                is HarnessEvent.Waiting -> waitForForm()
                is HarnessEvent.Stopped -> stopped(e.stop)
                else -> Unit
            }
        }
    }

    private suspend fun stopped(stop: Stop) {
        val note = when (stop) {
            Stop.NeedsSignIn -> {
                signInRequested.value = true
                return
            }
            Stop.Locked -> LOCKED
            is Stop.LimitReached -> ALLOWANCE
            Stop.RateLimited -> RATE_LIMITED
            Stop.Busy -> BUSY
            Stop.DeviceNotVerified -> DEVICE
            Stop.Offline -> OFFLINE
            Stop.PrivacyBlocked -> PRIVACY
            Stop.AppLocked -> APP_LOCKED
            is Stop.Failed -> FAILED
        }
        chat.append(ChatRole.NOTE, note)
    }

    /** R8: a question waits for the form; after two minutes it is answered anyway. */
    private fun waitForForm() {
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(WAIT_MS)
            show(harness.waitingDue())
        }
    }

    private fun formClosed(
        batchId: String,
        savedRowIds: List<String>,
    ) {
        viewModelScope.launch { show(harness.formClosed(batchId, savedRowIds)) }
    }

    /** The host opened Google's sheet because a question needed sign-in; a good sign-in asks again, anything else says so. */
    fun signInDone(result: SignInResult) {
        signInRequested.value = false
        viewModelScope.launch {
            when (result) {
                is SignInResult.Done -> lastAsked?.let { ask(it) }
                SignInResult.Cancelled -> chat.append(ChatRole.NOTE, SIGNIN_NEEDED)
                else -> chat.append(ChatRole.NOTE, SIGNIN_FAILED)
            }
            allowanceTick.value++
        }
    }

    /** For the host: the sign-in itself (needs an Activity), kept out of this class. */
    val authSession: AuthSession get() = auth

    fun newChat() {
        viewModelScope.launch { chat.startNew() }
    }

    fun toggleTrace(key: String) {
        openTraces.value = openTraces.value.let { if (key in it) it - key else it + key }
    }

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

    fun openCategory(
        batchId: String,
        rowId: String,
    ) = openPicker(batchId, rowId, account = false)

    fun openAccount(
        batchId: String,
        rowId: String,
    ) = openPicker(batchId, rowId, account = true)

    private fun openPicker(
        batchId: String,
        rowId: String,
        account: Boolean,
    ) {
        viewModelScope.launch {
            val entry = batch(batchId)?.logs?.firstOrNull { it.id == rowId }
            picker.value = ChatPicker(batchId, rowId, account, entry?.mode == AddMode.INCOME)
        }
    }

    fun closePicker() {
        picker.value = null
    }

    fun pick(id: String?) {
        val p = picker.value ?: return
        picker.value = null
        viewModelScope.launch {
            val entry = batch(p.batchId)?.logs?.firstOrNull { it.id == p.rowId } ?: return@launch
            proposals.edit(p.batchId, if (p.account) entry.copy(accountId = id) else entry.copy(categoryId = id ?: return@launch, newCategoryName = null))
        }
    }

    fun remove(
        batchId: String,
        rowId: String,
    ) {
        viewModelScope.launch { proposals.remove(batchId, rowId) }
    }

    fun discard(batchId: String) {
        viewModelScope.launch {
            proposals.discard(batchId)
            formClosed(batchId, emptyList())
        }
    }

    fun save(batchId: String) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            val b = batch(batchId)
            if (b != null) {
                for (entry in b.logs) {
                    val typedNote = notes.value[entry.id]
                    if (entry.id in amounts.value || typedNote != null) {
                        val amount = if (entry.id in amounts.value) ReviewRows.amountOf(entry, amounts.value) else entry.amount
                        proposals.edit(batchId, entry.copy(amount = amount, note = typedNote ?: entry.note))
                    }
                }
                // A limit's amount typed in the form reaches its row before Save, like a logged entry's.
                for (limit in b.proposals.filterIsInstance<Proposal.SetLimit>()) {
                    if (limit.id in amounts.value) proposals.edit(batchId, limit.copy(amount = ReviewRows.amountOf(limit, amounts.value)))
                }
                val result = proposals.confirm(batchId)
                amounts.value = amounts.value - b.proposals.map { it.id }.toSet()
                notes.value = notes.value - b.proposals.map { it.id }.toSet()
                if (result is PennyResult.Ok) {
                    saved.value += batchId to result.value.count
                    effects.send(ChatEffect.Saved(result.value))
                    formClosed(batchId, b.logs.map { it.id })
                }
            }
            busy.value = false
        }
    }

    private suspend fun titleOf(entry: EntryValues): String? =
        entry.note?.takeIf { it.isNotBlank() } ?: entry.categoryId?.let { id -> (state.value.categories + categoriesNow()).firstOrNull { it.id == id }?.name }

    private suspend fun categoriesNow(): List<Category> = lookups.first().categories

    /** The person said yes in the delete dialog: only now is the entry deleted, through `delete_transaction` with the dialog as confirmation. */
    fun confirmDelete() {
        val ask = deleteAsk.value ?: return
        deleteAsk.value = null
        viewModelScope.launch {
            if (entries.delete(ask.entryId) is PennyResult.Ok) effects.send(ChatEffect.Deleted)
        }
    }

    /** The person said no: nothing was deleted. */
    fun keepEntry() {
        deleteAsk.value = null
    }

    /** The Undo of a setting that chat applied at once: puts it back as it was. */
    fun undoSetting(undoId: String) {
        viewModelScope.launch { settings.undo(undoId) }
    }

    fun undo(batchId: String) {
        viewModelScope.launch {
            if (proposals.undo(batchId) is PennyResult.Ok) saved.value -= batchId
        }
    }

    private suspend fun batch(batchId: String): ProposalBatch? = proposals.observe(batchId).first()

    companion object {
        private const val STOP_MS = 5_000L

        /** The system note under a message until live answers arrive (step 7); the screen shows its own translated text. */
        const val NOT_YET = "not_yet"
        const val LOCKED = "locked"
        const val ALLOWANCE = "allowance"
        const val RATE_LIMITED = "rate_limited"
        const val BUSY = "busy"
        const val DEVICE = "device"
        const val OFFLINE = "offline"
        const val FAILED = "failed"
        const val SIGNIN_NEEDED = "signin_needed"
        const val SIGNIN_FAILED = "signin_failed"
        const val PRIVACY = "privacy"
        const val APP_LOCKED = "app_locked"

        /** R8 (LLD 21 §19): a question waiting for the form is answered after two minutes. */
        private const val WAIT_MS = 120_000L
    }
}
