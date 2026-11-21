package app.pennypulse.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.actions.review.SavedBatch
import app.pennypulse.core.aicloud.AskOutcome
import app.pennypulse.core.aicloud.CloudAsker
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
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualSpec
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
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
) {
    val typing: Boolean get() = input.isNotBlank()
    val empty: Boolean get() = items.isEmpty()
}

sealed interface ChatEffect {
    data class Saved(val batch: SavedBatch) : ChatEffect
}

/**
 * Ask Penny (LLD 11, PP-D68–PP-D70), step 5: the thread, its storage and the composer. Penny's live answers arrive with the agent
 * harness in step 7; until then a sent message is kept on the phone and a system note says so. Proposed entries show as the same
 * review form as voice and save through the review service (LLD 07).
 */
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chat: ChatStore,
    private val proposals: ProposalService,
    looks: ChatPreferences,
    categories: CategoryReader,
    accounts: AccountReader,
    private val gate: FeatureGate,
    private val asker: CloudAsker,
    private val auth: AuthSession,
    private val allowance: AllowanceSource,
) : ViewModel() {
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

    val state = combine(chat.observeCurrent(), proposals.observeOpen(), looks.background, lookups, local) { messages, open, background, l, x ->
        ChatUiState(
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
     * Send (or a suggestion chip). The message is always kept on the phone. A cloud question goes through the gate first: switched off,
     * not in the plan, or this month's allowance used up each get a note and the plans entry instead (LLD 05 §7). Otherwise it goes to the
     * STUB relay (step 6): the person's words are not sent until the privacy layer of step 7 exists, so the stub only counts it and
     * answers with a canned line. Logging on the phone is never blocked by any of this.
     */
    fun send(text: String = input.value) {
        val message = text.trim()
        if (message.isEmpty()) return
        input.value = ""
        viewModelScope.launch {
            chat.append(ChatRole.USER, message)
            when (gate.canUse(FeatureKeys.OPEN_LOOP)) {
                GateDecision.Allowed -> askCloud()
                GateDecision.Locked -> chat.append(ChatRole.NOTE, LOCKED)
                is GateDecision.LimitReached -> chat.append(ChatRole.NOTE, ALLOWANCE)
                GateDecision.Hidden, GateDecision.Unsupported -> chat.append(ChatRole.NOTE, NOT_YET)
            }
            allowanceTick.value++
        }
    }

    private suspend fun askCloud() {
        val note = when (val outcome = asker.ask()) {
            is AskOutcome.Answered -> outcome.text.ifBlank { NOT_YET }
            AskOutcome.NeedsSignIn -> {
                signInRequested.value = true
                return
            }
            is AskOutcome.QuotaExhausted -> ALLOWANCE
            AskOutcome.Locked -> LOCKED
            AskOutcome.RateLimited -> RATE_LIMITED
            AskOutcome.Busy -> BUSY
            AskOutcome.DeviceNotVerified -> DEVICE
            AskOutcome.Offline -> OFFLINE
            is AskOutcome.Failed -> FAILED
        }
        chat.append(ChatRole.NOTE, note)
    }

    /** The host opened Google's sheet because a question needed sign-in; a good sign-in asks again, anything else says so. */
    fun signInDone(result: SignInResult) {
        signInRequested.value = false
        viewModelScope.launch {
            when (result) {
                is SignInResult.Done -> askCloud()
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
        viewModelScope.launch { proposals.discard(batchId) }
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
                val result = proposals.confirm(batchId)
                amounts.value = amounts.value - b.proposals.map { it.id }.toSet()
                notes.value = notes.value - b.proposals.map { it.id }.toSet()
                if (result is PennyResult.Ok) {
                    saved.value += batchId to result.value.count
                    effects.send(ChatEffect.Saved(result.value))
                }
            }
            busy.value = false
        }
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
    }
}
