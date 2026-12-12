package app.pennypulse.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.actions.review.SavedBatch
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.core.ai.harness.Chip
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
import app.pennypulse.domain.affordability.AffordForm
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatRules
import app.pennypulse.domain.chat.ChatSession
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.chat.ChatTitles
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.TitleSource
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.content.ContentTone
import app.pennypulse.domain.content.ContentType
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
import app.pennypulse.domain.review.EntryValues
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.QuoteMode
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.SpeechSession
import app.pennypulse.domain.voice.SpeechUi
import app.pennypulse.domain.voice.SpokenQuestion
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualSpec
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val Channel_CHAT = app.pennypulse.domain.gate.Channel.CHAT
private val Channel_VOICE = app.pennypulse.domain.gate.Channel.VOICE

/** No speech in this build or test: the mic is hidden. */
internal object NoSpeech : SpeechInput, SpeechRoute {
    override suspend fun availability(language: String?) = SpeechAvailability.NO_ON_DEVICE_RECOGNIZER

    override fun listen(config: ListenConfig): Flow<SpeechEvent> = emptyFlow()

    override fun stop() = Unit

    override suspend fun choose(language: String?): EngineChoice = EngineChoice.NotAvailable
}

/** What the thread draws, top to bottom (LLD 11 §1). Keys are stable for the LazyColumn. */
sealed interface ChatItem {
    val key: String

    /** [byVoice]: the words were spoken (UI-only marker for the live thread, Phase 0 answer l; not stored). */
    data class User(override val key: String, val text: String, val at: Instant, val byVoice: Boolean = false) : ChatItem

    /**
     * Penny's answer: its trace, text and charts. [chips] (follow-ups, ask-back amounts, Undo) and [askFeedback] ("Did I get that
     * right?") belong to the latest answer only and live in memory, not in chat.db (P13 part H, Udit's answer).
     */
    data class Answer(
        override val key: String,
        val text: String,
        val trace: Trace?,
        val visuals: List<VisualSpec>,
        val chips: List<Chip> = emptyList(),
        val askFeedback: Boolean = false,
    ) : ChatItem

    data class Note(override val key: String, val text: String) : ChatItem

    /** A question Penny had asked when the chat ended (LLD 22 §10.5). */
    data class ExpiredAsk(override val key: String, val question: String) : ChatItem

    /** Entries still unsaved when the chat was reopened: they can no longer be saved. */
    data class ExpiredForm(override val key: String) : ChatItem

    /** Under the last old message of a reopened chat: the numbers Penny uses from here are today's. */
    data class Remembered(val count: Int) : ChatItem {
        override val key: String get() = "remembered"
    }

    /** "Keep this goal?", asked once at the start of a chat (design/p16b I). */
    data class Goal(val goal: GoalAsk) : ChatItem {
        override val key: String get() = "goal-ask"
    }

    /** A notice sits above an empty chat without making it a conversation. */
    val isNotice: Boolean get() = this is Remembered || this is Goal

    data object NumbersUpdated : ChatItem {
        override val key: String = "numbers-updated"
    }

    /**
     * The phone's complete answer while the model polishes it (LLD 23 §8.2, SB3). Never stored: the saved answer replaces it.
     * [polishing] is the short "Penny is polishing this…" mark.
     */
    data class Draft(val text: String, val visuals: List<VisualSpec>, val polishing: Boolean) : ChatItem {
        override val key: String get() = "draft"
    }

    /** The review form under a message that proposed entries; [savedCount] once it was saved. */
    data class Form(
        override val key: String,
        val batchId: String,
        val rows: List<ReviewRowUi>,
        val total: Money,
        val saveCount: Int,
        val savedCount: Int? = null,
        /** The saved form added or changed an entry, so the note may point to Records. */
        val savedInRecords: Boolean = true,
    ) : ChatItem

    /** The run in progress: its trace so far, open, one step per real event (S7-C11). */
    data class Live(val trace: Trace) : ChatItem {
        override val key: String get() = LIVE
    }

    /** The thinking line under a run that has taken more than a second (THEME.md §6): quotes, rotated by the screen. */
    data class Thinking(val lines: List<String>) : ChatItem {
        override val key: String get() = "thinking"
    }

    /** Gate 6: the one-time cloud notice before the first message leaves the phone, with the question-log switch. */
    data class Notice(val questionLog: Boolean) : ChatItem {
        override val key: String get() = "notice"
    }

    companion object {
        const val LIVE = "live"
    }
}

/** A delete waiting for the person's yes (AI-U07): what is shown in the dialog. Nothing is deleted until they confirm. */
data class DeleteAsk(val entryId: String, val title: String?, val amount: Money, val date: java.time.LocalDate)

/** The quotes shown while Penny thinks, in a new order each time; none when the person turned quotes off. */
private suspend fun thinkingLines(content: ContentSource, afterLog: AfterLogPreferences?): List<String> {
    val mode = afterLog?.prefs?.first()?.quotes ?: QuoteMode.ON
    if (mode == QuoteMode.OFF) return emptyList()
    return content.items().filter { it.type == ContentType.QUOTE && it.lang == "en" }
        .filter { mode != QuoteMode.ENCOURAGING_ONLY || it.tone == ContentTone.ENCOURAGING }
        .map { "“${it.body}”" }
        .shuffled()
}

/** A note in the thread: the question Penny had asked when the chat ended, or the note's own code. */
private fun noteItem(m: ChatMessage): ChatItem = if (m.text.startsWith("${ChatRules.ASK_EXPIRED}|")) {
    ChatItem.ExpiredAsk(m.id, m.text.substringAfter('|'))
} else {
    ChatItem.Note(m.id, m.text)
}

/** What stands where a form was once it is saved. */
private fun savedForm(batch: SavedBatch) = ChatItem.Form(
    "form-${batch.batchId}",
    batch.batchId,
    emptyList(),
    Money.ZERO,
    0,
    savedCount = batch.count,
    savedInRecords = batch.inRecords,
)

/** Which picker is open over the thread, for which row of which batch. */
data class ChatPicker(val batchId: String, val rowId: String, val account: Boolean, val income: Boolean)

/**
 * Chat history over the thread (LLD 22 §10.4): its [chats], newest first, and the one dialog open about a chat. [renaming] can also
 * be open over the thread, from a tap on the header title.
 */
data class HistoryUi(
    val open: Boolean = false,
    val chats: List<ChatSession> = emptyList(),
    val today: java.time.LocalDate = java.time.LocalDate.EPOCH,
    val zone: java.time.ZoneId = java.time.ZoneOffset.UTC,
    val options: ChatSession? = null,
    val renaming: ChatSession? = null,
    val removing: ChatSession? = null,
)

/** A composer suggestion: its words and the workflow it runs on the phone with no model (free, offline, allowance used up). */
data class Suggestion(val label: String, val workflowId: String)

data class ChatUiState(
    val agentId: String? = null,
    val optionsOnly: Boolean = false,
    val agentAsk: TurnAction.Ask? = null,
    val items: List<ChatItem> = emptyList(),
    val input: String = "",
    val background: ChatBackground = ChatBackground.TRANSLUCENT,
    val openTraces: Set<String> = emptySet(),
    /** Steps opened by a tap, as `traceKey#index`. */
    val openSteps: Set<String> = emptySet(),
    val picker: ChatPicker? = null,
    val categories: List<Category> = emptyList(),
    val accounts: List<AccountWithBalance> = emptyList(),
    val busy: Boolean = false,
    /** A message is being worked on (the composer stays usable; the thread shows the live trace). */
    val working: Boolean = false,
    /** The allowance line under the composer: uses left, used up, or not in the plan (LLD 05 §7). */
    val allowance: AllowanceInfo? = null,
    /** The person chose "Continue with Google" in the sign-in sheet: the host opens Google's sheet (moment 2 of PP-D30). */
    val signInRequested: Boolean = false,
    /** Gate 5: the sign-in sheet that explains why, before Google's own sheet. */
    val signInAsk: Boolean = false,
    /** A delete the person has to confirm in a dialog. */
    val deleteAsk: DeleteAsk? = null,
    /** The mic (P14 E3): drawn when [micShown]; [voice] is the session; [voiceLocked] is hands-free recording. */
    val micShown: Boolean = false,
    val voice: SpeechUi = SpeechUi.Idle,
    val voiceLocked: Boolean = false,
    /** The current chat's title; null for a chat with nothing sent yet. */
    val title: String? = null,
    val history: HistoryUi = HistoryUi(),
    val notices: MemoryNotices = MemoryNotices(),
    /** The day the "Can I afford?" sheet reads a typed date against. */
    val today: java.time.LocalDate = java.time.LocalDate.EPOCH,
) {
    val typing: Boolean get() = input.isNotBlank()
    val empty: Boolean get() = items.isEmpty()
}

sealed interface ChatEffect {
    data class Saved(val batch: SavedBatch) : ChatEffect

    /** A setting was applied at once (P13 part G): the toast says what changed and offers [undoLabel]. */
    data class SettingApplied(val text: String, val undoLabel: String, val undoId: String) : ChatEffect

    /** Chat opens a screen for the person (navigation, and every account-level action: H9). */
    data class OpenScreen(val screenId: String, val periodId: String?, val categoryId: String?, val entryIds: List<String> = emptyList()) : ChatEffect

    /** The entry is deleted, after the person said yes. */
    data object Deleted : ChatEffect

    /** No engine can listen: the mic opens the Voice model screen. */
    data object OpenVoiceModel : ChatEffect

    /** A setting chat applied was put back from its chip. */
    data object SettingUndone : ChatEffect
}

/**
 * Ask Penny (LLD 11, PP-D68–PP-D70, P13 part H). A sent message is kept on the phone and goes through the AI harness (LLD 21): the
 * gates, the privacy floor, understanding and routing. While it works the thread shows the live trace, one step per real event, and
 * after a second the thinking line; when it ends the answer, ask-back, form or note is written to the thread with the folded trace,
 * which collapses. Chips under the latest answer act without typing; "Did I get that right?" follows a workflow answer (the No path
 * is a note until step 10). Sign-in (gate 5) and the one-time cloud notice (gate 6) stop a message before anything is prepared, and
 * it is asked again once they are done. Composer suggestions run their workflows on the phone, so they work offline and with the
 * allowance used up. Logged entries save only when the person taps Save (LLD 07).
 *
 * Chats are sessions (LLD 22 §10, P16b part G): [ChatSessionManager] decides when one starts and ends, and every message and its
 * answer are written inside one session. What this class keeps in memory for a chat is dropped when the chat is replaced.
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
    private val consent: CloudConsent = NoConsentStore,
    private val content: ContentSource = ContentSource { emptyList() },
    private val afterLog: AfterLogPreferences? = null,
    speech: SpeechInput = NoSpeech,
    private val route: SpeechRoute = NoSpeech,
    private val voiceGate: FeatureGate = FeatureGate { GateDecision.Hidden },
    private val moneySnapshot: MoneySnapshot? = null,
    private val sessions: ChatSessions,
    private val sessionManager: ChatSessionManager,
    private val clock: Clock,
    memory: ChatMemory? = null,
) : ViewModel() {
    private data class Local(
        val input: String = "",
        val openTraces: Set<String> = emptySet(),
        val openSteps: Set<String> = emptySet(),
        val picker: ChatPicker? = null,
        val busy: Boolean = false,
        val signIn: Boolean = false,
        val signInAsk: Boolean = false,
        val notice: Boolean? = null,
        val deleteAsk: DeleteAsk? = null,
        val amounts: Map<String, String> = emptyMap(),
        val notes: Map<String, String> = emptyMap(),
        val saved: Map<String, SavedBatch> = emptyMap(),
        val working: Boolean = false,
        val live: Trace? = null,
        val draft: ChatItem.Draft? = null,
        val thinkingShown: Boolean = false,
        val thinking: List<String> = emptyList(),
        val chips: Map<String, List<Chip>> = emptyMap(),
        val feedback: Set<String> = emptySet(),
        val tick: Int = 0,
        val micShown: Boolean = false,
        val voice: SpeechUi = SpeechUi.Idle,
        val voiceLocked: Boolean = false,
        val voiceIds: Set<String> = emptySet(),
    )

    /** Chat history, rename and delete. */
    val history = ChatHistoryModel(sessions, sessionManager, moneySnapshot, clock, viewModelScope)

    /** What the chat shows about Penny's memory. */
    val memories = ChatMemoryModel(memory, chat, sessions, sessionManager, proposals, viewModelScope)

    private val local = MutableStateFlow(Local())
    private val effects = Channel<ChatEffect>(Channel.BUFFERED)
    val effectFlow = effects.receiveAsFlow()

    /** The last message handed to the harness, asked again after a sign-in or the cloud notice it needed. */
    private var lastAsked: String? = null
    private var waitJob: Job? = null

    private data class Lookups(val categories: List<Category>, val accounts: List<AccountWithBalance>, val all: List<AccountWithBalance>)

    private val lookups = combine(categories.observe(CategoryKind.EXPENSE), categories.observe(CategoryKind.INCOME), accounts.observeAccountsWithBalances()) {
            e,
            i,
            a,
        ->
        Lookups((e + i).map { it.category }, a.filter { !it.account.isArchived }, a)
    }

    /** A thread with what is known about its review forms: the open ones, and those that expired when it was reopened. */
    private data class Forms(val messages: List<ChatMessage>, val open: List<ProposalBatch>, val expired: Set<String>, val resumedAfter: String?)

    private val forms = combine(chat.observeCurrent(), proposals.observeOpen(), sessionManager.resumed) { messages, open, resumed ->
        val openIds = open.map { it.id }.toSet()
        val expired = messages.mapNotNull { it.proposalBatchId }.filter { it !in openIds }
            .filterTo(mutableSetOf()) { proposals.observe(it).first()?.status == BatchStatus.EXPIRED }
        Forms(messages, open, expired, resumed?.takeIf { r -> messages.firstOrNull()?.conversationId == r.sessionId }?.afterMessageId)
    }

    private val thread = combine(forms, looks.background, lookups, local) { f, background, l, x ->
        ChatUiState(
            agentAsk = harness.agentAsk,
            agentId = harness.agentId,
            optionsOnly = harness.optionsOnly,
            deleteAsk = x.deleteAsk,
            items = items(f, l, x),
            input = x.input,
            background = background,
            openTraces = x.openTraces,
            openSteps = x.openSteps,
            picker = x.picker,
            categories = l.categories.filter { !it.archived },
            accounts = l.accounts,
            busy = x.busy,
            working = x.working,
            allowance = allowance.allowance(),
            signInRequested = x.signIn,
            signInAsk = x.signInAsk,
            micShown = x.micShown,
            voice = x.voice,
            voiceLocked = x.voiceLocked,
            today = java.time.LocalDate.now(clock),
        )
    }

    val state = combine(thread, history.view, memories.notices) { ui, (title, history), notices ->
        val top = listOfNotNull(notices.remembered.takeIf { it > 0 }?.let(ChatItem::Remembered), notices.goal?.let(ChatItem::Goal))
        ui.copy(title = title, history = history, notices = notices, items = top + ui.items)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ChatUiState())

    private val session = SpeechSession(speech, route, viewModelScope)

    init {
        viewModelScope.launch {
            sessionManager.start()
            moneySnapshot?.current()
            sessionManager.inSession {
                harness.recovery()?.let { show(it) }
            }
            tick()
        }
        viewModelScope.launch { sessionManager.switches.drop(1).collect { forgetChat() } }
        viewModelScope.launch { local.update { it.copy(thinking = thinkingLines(content, afterLog)) } }
        viewModelScope.launch { refreshMic() }
        viewModelScope.launch {
            session.state.collect { ui ->
                local.update { it.copy(voice = ui, voiceLocked = if (ui is SpeechUi.Listening || ui is SpeechUi.NeedsPermission) it.voiceLocked else false) }
                when (ui) {
                    is SpeechUi.Done -> {
                        session.reset()
                        sendVoice(ui.text)
                    }
                    SpeechUi.NotAvailable -> {
                        session.reset()
                        effects.send(ChatEffect.OpenVoiceModel)
                    }
                    else -> Unit
                }
            }
        }
    }

    /** The mic is hidden only when no engine can listen AND the gate says Hidden (S8-C9, E2); asked again when the composer opens. */
    suspend fun refreshMic() {
        val shown = route.choose(null) != EngineChoice.NotAvailable || voiceGate.canUse(FeatureKeys.VOICE_LOCAL) !is GateDecision.Hidden
        local.update { it.copy(micShown = shown) }
    }

    /** Press (hold to record) or the first tap for TalkBack: starts listening. [locked] starts hands-free. */
    fun startVoice(locked: Boolean = false) {
        local.update { it.copy(voiceLocked = locked) }
        session.start()
    }

    /** Slide up: keep recording after the finger lifts. */
    fun lockVoice() = local.update { it.copy(voiceLocked = true) }

    /** Release (or the Send button when locked): stop, and the words are sent like typed text. */
    fun finishVoice() = session.stop()

    /** Slide left, or Cancel when locked: nothing is sent. */
    fun cancelVoice() = session.cancel()

    fun voicePermission(granted: Boolean, forever: Boolean) {
        // The system dialog took the finger away: recording that starts after it is hands-free.
        if (granted) local.update { it.copy(voiceLocked = true) }
        session.permissionResult(granted, forever)
    }

    /** A notice's Try again, or dismissing it. */
    fun voiceTryAgain() = startVoice(locked = true)

    fun voiceDismiss() = session.reset()

    /** "Send what I heard" after an interruption. */
    fun sendSpoken(words: String) {
        session.reset()
        sendVoice(words)
    }

    /**
     * Words spoken outside the chat (the voice screen, or a question from the Speak window): they open a new chat as its first
     * message, and the person carries on there by voice or typing (LLD 22 §13).
     */
    fun askAloud(text: String, handedOver: SpokenQuestion? = null) {
        if (text.isBlank()) return
        viewModelScope.launch {
            sessionManager.newChat()
            sendVoice(text, handedOver)
        }
    }

    /** Spoken words go in like typed text, marked voice for the harness (every gate unchanged) and for the thread's small marker. */
    private fun sendVoice(text: String, handedOver: SpokenQuestion? = null) {
        val message = text.trim()
        if (message.isEmpty()) return
        local.update { it.copy(chips = emptyMap(), feedback = emptySet()) }
        inSession {
            val m = chat.append(ChatRole.USER, message)
            local.update { it.copy(voiceIds = it.voiceIds + m.id) }
            ask(message, Channel_VOICE, handedOver)
        }
    }

    /** Writes and runs inside one chat session, so the chat can't change between a message and its answer. */
    private fun inSession(block: suspend () -> Unit) {
        viewModelScope.launch { sessionManager.inSession(block) }
    }

    /** The chat on screen was replaced: what was kept in memory for the old one goes. What is typed stays. */
    private fun forgetChat() {
        history.close()
        waitJob?.cancel()
        lastAsked = null
        feedbackRequest = null
        local.update {
            Local(input = it.input, micShown = it.micShown, voice = it.voice, voiceLocked = it.voiceLocked, thinking = it.thinking, voiceIds = it.voiceIds)
        }
    }

    private fun items(
        f: Forms,
        l: Lookups,
        x: Local,
    ): List<ChatItem> {
        val messages = f.messages
        val open = f.open.associateBy { it.id }
        val cats = l.categories.associateBy { it.id }
        val names = l.all.associate { it.account.id to it.account.name }
        val thread = messages.flatMap { m ->
            val item = when (m.role) {
                ChatRole.USER -> ChatItem.User(m.id, m.text, m.createdAt, byVoice = m.id in x.voiceIds)
                ChatRole.ASSISTANT -> ChatItem.Answer(
                    m.id,
                    m.text,
                    m.trace,
                    m.visuals.mapNotNull(VisualCodec::decode),
                    chips = if (m.text == "Your earlier question is paused." && messages.lastOrNull { it.text == m.text }?.id == m.id) {
                        harness.parkedAgentId?.let { listOf(Chip("Resume", ChipAction.Resume(it))) }.orEmpty()
                    } else {
                        x.chips[m.id].orEmpty()
                    },
                    askFeedback = m.id in x.feedback,
                )
                ChatRole.NOTE -> noteItem(m)
            }
            // The line about today's numbers sits under the last old message and its form.
            val after = listOfNotNull(ChatItem.NumbersUpdated.takeIf { m.id == f.resumedAfter })
            val batchId = m.proposalBatchId ?: return@flatMap listOf(item) + after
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
                x.saved[batchId] != null -> savedForm(x.saved.getValue(batchId))
                batchId in f.expired -> ChatItem.ExpiredForm("form-$batchId")
                else -> null
            }
            // A message that only held the form has nothing of its own left once the form has expired.
            val own = item.takeUnless { form is ChatItem.ExpiredForm && m.text.isBlank() && m.trace == null }
            listOfNotNull(own, form) + after
        }
        val live = listOfNotNull(
            x.live?.takeIf { x.working }?.let { ChatItem.Live(it) },
            x.draft?.takeIf { x.working },
            // With the answer already on screen, there is nothing to wait for behind a quote.
            x.thinking.takeIf { x.working && x.draft == null && x.thinkingShown && it.isNotEmpty() }?.let { ChatItem.Thinking(it) },
            x.notice?.let { ChatItem.Notice(it) },
        )
        return thread + live
    }

    fun setInput(text: String) {
        local.update { it.copy(input = text) }
    }

    /**
     * Send. The message is always kept on the phone, then handed to the harness, which applies the gates (not in the plan, allowance
     * used up, sign-in, the cloud notice) before anything leaves the phone (LLD 05 §7, LLD 21 §7.3).
     */
    fun send(text: String = local.value.input) {
        val message = text.trim()
        if (message.isEmpty()) return
        local.update { it.copy(input = "", chips = emptyMap(), feedback = emptySet()) }
        inSession {
            chat.append(ChatRole.USER, message)
            ask(message)
        }
    }

    /** A composer suggestion: its workflow runs on the phone, no model and no cloud unless it explains (P13 part H). */
    fun suggest(suggestion: Suggestion) = runChip(suggestion.label, ChipAction.RunWorkflow(suggestion.workflowId))

    /** The "Can I afford?" sheet's Check (LLD 24 AF17): the harness answers on the phone, with no model. */
    fun checkAfford(
        label: String,
        form: AffordForm,
    ) = runChip(label, ChipAction.CheckAfford(form))

    /** A chip under the latest answer. It acts once; the chips go away. */
    fun tapChip(chip: Chip) {
        val action = chip.action
        // Looking at a finding's entries keeps the answer's other chips for when the person comes back.
        if (action is ChipAction.Evidence) {
            viewModelScope.launch { effects.send(ChatEffect.OpenScreen("records", action.periodId, null, action.entryIds)) }
            return
        }
        local.update { it.copy(chips = emptyMap()) }
        when (val a = action) {
            is ChipAction.Say -> send(a.text)
            is ChipAction.AnswerOption, is ChipAction.Escalate, is ChipAction.Resume -> runChip(chip.label, a)
            is ChipAction.Paid, ChipAction.NotPaid, is ChipAction.RunWorkflow -> runChip(chip.label, a)
            is ChipAction.ConfirmLink, is ChipAction.RejectLink -> runChip(chip.label, a)
            is ChipAction.CheckAfford -> runChip(chip.label, a)
            // "Paid a different amount": the ask stays open and the person types the amount.
            ChipAction.PaidDifferent -> Unit
            is ChipAction.UndoSetting -> undoSetting(a.undoId)
            is ChipAction.Open -> viewModelScope.launch { effects.send(ChatEffect.OpenScreen(a.screenId, null, null)) }
            is ChipAction.Evidence -> Unit
        }
    }

    private fun runChip(
        label: String,
        action: ChipAction,
    ) {
        local.update { it.copy(chips = emptyMap(), feedback = emptySet()) }
        inSession {
            chat.append(ChatRole.USER, label)
            show(harness.chip(action, label))
            tick()
        }
    }

    /** "Did I get that right?" Yes: the line goes. No: a note, until step 10 can do something with it. */
    private var feedbackRequest: Pair<String, String>? = null

    fun feedback(
        key: String,
        right: Boolean,
    ) {
        local.update { it.copy(feedback = it.feedback - key) }
        val request = feedbackRequest?.takeIf { it.first == key }?.second
        feedbackRequest = null
        if (!right && request != null) {
            runChip("No", ChipAction.Escalate(request))
        } else if (!right) {
            viewModelScope.launch { chat.append(ChatRole.NOTE, FEEDBACK_NO) }
        }
    }

    private suspend fun ask(message: String, channel: app.pennypulse.domain.gate.Channel = Channel_CHAT, spoken: SpokenQuestion? = null) {
        lastAsked = message
        show(harness.handle(UserMessage(message, channel = channel, spoken = spoken)))
        tick()
    }

    private fun tick() = local.update { it.copy(tick = it.tick + 1) }

    /**
     * One harness run: the live trace grows with each event; after a second the thinking line shows; when the run ends its form,
     * ask-back, reply or note is written with the folded trace on the first of them (or on its own when nothing else was written, so
     * a failed run keeps its trace).
     */
    private suspend fun show(run: Flow<HarnessEvent>) {
        val events = mutableListOf<HarnessEvent>()
        local.update { it.copy(working = true, live = null, thinkingShown = false) }
        val thinking = viewModelScope.launch {
            delay(THINK_AFTER_MS)
            local.update { it.copy(thinkingShown = true) }
        }
        try {
            run.collect { e ->
                events += e
                if (e is HarnessEvent.Draft) draft(e)
                TraceRecorder.fold(events)?.let { t -> local.update { it.copy(live = t) } }
            }
        } finally {
            thinking.cancel()
        }
        local.update { it.copy(draft = null) }
        write(events)
        local.update { it.copy(working = false, live = null, thinkingShown = false) }
    }

    private fun draft(e: HarnessEvent.Draft) {
        val shown = ChatItem.Draft(e.text, e.visuals.mapNotNull(VisualCodec::decode), polishing = true)
        local.update { it.copy(draft = shown) }
        viewModelScope.launch {
            delay(POLISH_MARK_MS)
            local.update { if (it.draft == shown) it.copy(draft = shown.copy(polishing = false)) else it }
        }
    }

    private suspend fun write(events: List<HarnessEvent>) {
        val trace = TraceRecorder.fold(events)
        var traced = false
        fun traceOnce(): Trace? = if (traced) null else trace.also { traced = true }
        val chips = mutableMapOf<String, List<Chip>>()
        var lastReply: String? = null
        for (e in events) {
            when (e) {
                is HarnessEvent.RetryDraft -> local.update { if (it.input.isBlank()) it.copy(input = e.text) else it }
                is HarnessEvent.Proposed -> {
                    e.advisedBy?.let { memories.advisedBy(e.batchIds, it) }
                    e.batchIds.filter {
                        !e.joined || it != e.batchIds.first()
                    }.forEach { chat.append(ChatRole.ASSISTANT, "", traceOnce(), proposalBatchId = it) }
                }
                is HarnessEvent.Asked -> {
                    val m = chat.append(ChatRole.ASSISTANT, e.card.text.orEmpty(), traceOnce())
                    chips[m.id] = e.card.chips
                }
                is HarnessEvent.Replied -> {
                    lastReply = writeReply(e, traceOnce(), chips)
                }
                is HarnessEvent.OpenScreen -> effects.send(ChatEffect.OpenScreen(e.screenId, e.periodId, e.categoryId))
                is HarnessEvent.ConfirmDelete, is HarnessEvent.ConfirmForgetAll -> confirm(e)
                is HarnessEvent.Waiting -> waitForForm()
                is HarnessEvent.RenameChat, is HarnessEvent.Topic -> title(e)
                is HarnessEvent.Stopped -> {
                    // A cloud call that really went out and then failed keeps its trace above the note (`design/ai-trace` screen 5).
                    if (!traced && keepsTrace(trace, e.stop)) chat.append(ChatRole.ASSISTANT, "", traceOnce())
                    stopped(e.stop)
                }
                else -> Unit
            }
        }
        // A workflow ran (a phone step read the records): its answer asks whether it was right.
        val workflow = harness.usesLegacyQuestions && trace?.steps?.any { it.name == "run" && it.place == StepPlace.PHONE } == true
        local.update { x ->
            x.copy(chips = chips, feedback = if (workflow || feedbackRequest?.first == lastReply) setOfNotNull(lastReply) else emptySet())
        }
    }

    /** Nothing is deleted or forgotten until the person says yes in the dialog this raises. */
    private suspend fun confirm(e: HarnessEvent) {
        when (e) {
            is HarnessEvent.ConfirmDelete ->
                local.update { it.copy(deleteAsk = DeleteAsk(e.entryId, titleOf(e.entry), e.entry.amount, e.entry.date)) }
            is HarnessEvent.ConfirmForgetAll -> memories.askForgetAll(e.done)
            else -> Unit
        }
    }

    /** "See" on the remembered line opens "Things Penny knows about you". */
    fun seeMemory() {
        memories.seen()
        viewModelScope.launch { effects.send(ChatEffect.OpenScreen(Harness.MEMORY_SCREEN, null, null)) }
    }

    private fun keepsTrace(trace: Trace?, stop: Stop): Boolean =
        trace?.steps?.any { it.place == StepPlace.CLOUD } == true && stop != Stop.NeedsSignIn && stop != Stop.NeedsCloudNotice

    private suspend fun title(e: HarnessEvent) {
        val id = sessions.currentId.value ?: return
        when (e) {
            is HarnessEvent.RenameChat -> sessions.rename(id, e.title, TitleSource.USER)
            is HarnessEvent.Topic -> titleFrom(id, e.title)
            else -> Unit
        }
    }

    /** The first message names the chat (LLD 22 §10.3): "<topic> · <date>". Later topics don't, and a user's title stays. */
    private suspend fun titleFrom(id: String, topic: String) {
        val first = sessions.messages(id).filter { it.role == ChatRole.USER }.singleOrNull() ?: return
        ChatTitles.code(topic, first.createdAt.atZone(clock.zone).toLocalDate())?.let { sessions.rename(id, it, TitleSource.AUTO) }
    }

    private suspend fun writeReply(e: HarnessEvent.Replied, folded: Trace?, chips: MutableMap<String, List<Chip>>): String {
        val detail = if (e.sections.isEmpty()) folded else (folded ?: Trace(emptyList(), 0)).copy(sections = e.sections)
        val m = chat.append(ChatRole.ASSISTANT, e.text, detail, visuals = e.visuals)
        if (e.chips.isNotEmpty()) chips[m.id] = e.chips
        e.feedbackId?.let { feedbackRequest = m.id to it }

        // A setting applied at once also says so in a toast with its Undo (the chip stays under the answer too).
        e.chips.firstNotNullOfOrNull { c -> (c.action as? ChipAction.UndoSetting)?.let { c.label to it.undoId } }
            ?.let { (label, id) -> effects.send(ChatEffect.SettingApplied(e.text, label, id)) }
        return m.id
    }

    private suspend fun stopped(stop: Stop) {
        val note = when (stop) {
            Stop.NeedsSignIn -> {
                local.update { it.copy(signInAsk = true) }
                return
            }
            Stop.NeedsCloudNotice -> {
                val log = consent.questionLog.first()
                local.update { it.copy(notice = log) }
                return
            }
            is Stop.Locked -> if (stop.key == FeatureKeys.CLOUD_ALLOWANCE) LOCKED else "$LOCKED|${stop.key}"
            is Stop.LimitReached -> "$ALLOWANCE|${stop.used}|${stop.limit}|${stop.resetsOn}"
            Stop.RateLimited -> RATE_LIMITED
            Stop.Busy -> BUSY
            Stop.DeviceNotVerified -> DEVICE
            Stop.Offline -> {
                local.update { if (it.input.isBlank()) it.copy(input = lastAsked.orEmpty()) else it }
                OFFLINE
            }
            Stop.PrivacyBlocked -> PRIVACY
            Stop.AppLocked -> APP_LOCKED
            Stop.LocalUnavailable -> LOCAL_UNAVAILABLE
            is Stop.Failed -> FAILED
        }
        chat.append(ChatRole.NOTE, note)
    }

    /** R8: a question waits for the form; after two minutes it is answered anyway. */
    private fun waitForForm() {
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(WAIT_MS)
            sessionManager.inSession { show(harness.waitingDue()) }
        }
    }

    private fun formClosed(
        batchId: String,
        savedRowIds: List<String>,
    ) {
        inSession { show(harness.formClosed(batchId, savedRowIds)) }
    }

    /** Gate 5's sheet: "Continue with Google" opens Google's own sheet through the host. */
    fun continueSignIn() {
        local.update { it.copy(signInAsk = false, signIn = true) }
    }

    /** Gate 5's sheet closed without signing in: nothing was sent, and the note says what still works. */
    fun notNowSignIn() {
        local.update { it.copy(signInAsk = false) }
        viewModelScope.launch { chat.append(ChatRole.NOTE, SIGNIN_NEEDED) }
    }

    /** The host opened Google's sheet because a question needed sign-in; a good sign-in asks again, anything else says so. */
    fun signInDone(result: SignInResult) {
        local.update { it.copy(signIn = false) }
        inSession {
            when (result) {
                is SignInResult.Done -> lastAsked?.let { ask(it) }
                SignInResult.Cancelled -> chat.append(ChatRole.NOTE, SIGNIN_NEEDED)
                else -> chat.append(ChatRole.NOTE, SIGNIN_FAILED)
            }
            tick()
        }
    }

    /** The question-log switch inside the cloud notice. */
    fun setNoticeQuestionLog(on: Boolean) {
        local.update { it.copy(notice = it.notice?.let { on }) }
    }

    /** Gate 6 accepted: remembered on this phone with the switch as it was left, and the waiting message is asked again. */
    fun acceptNotice() {
        val log = local.value.notice ?: return
        local.update { it.copy(notice = null) }
        inSession {
            consent.accept(log)
            lastAsked?.let { ask(it) }
        }
    }

    /** Gate 6 declined: nothing was sent; it is offered again with the next message. */
    fun declineNotice() {
        local.update { it.copy(notice = null) }
        viewModelScope.launch { chat.append(ChatRole.NOTE, NOTICE_DECLINED) }
    }

    /** For the host: the sign-in itself (needs an Activity), kept out of this class. */
    val authSession: AuthSession get() = auth

    fun leaveChat() {
        history.close()
        if (harness.agentAsk != null) {
            inSession {
                show(harness.leaveWithAsk())
                tick()
            }
        }
    }

    fun newChat() {
        viewModelScope.launch { sessionManager.newChat() }
    }

    fun toggleTrace(key: String) {
        local.update { it.copy(openTraces = it.openTraces.toggle(key)) }
    }

    /** A step in a trace opened or closed by a tap: its tool call and data, or for a cloud step what was sent and kept. */
    fun toggleStep(
        traceKey: String,
        index: Int,
    ) {
        local.update { it.copy(openSteps = it.openSteps.toggle("$traceKey#$index")) }
    }

    private fun Set<String>.toggle(key: String) = if (key in this) this - key else this + key

    fun setAmount(
        rowId: String,
        text: String,
    ) {
        local.update { it.copy(amounts = it.amounts + (rowId to ReviewRows.cleanAmount(text))) }
    }

    fun setNote(
        rowId: String,
        text: String,
    ) {
        local.update { it.copy(notes = it.notes + (rowId to text)) }
    }

    /** A review row's time line: a picked time is the user's (exact); "Time unknown" drops the time words (LLD 23 §4.1). */
    fun setTime(batchId: String, rowId: String, time: java.time.LocalTime?) {
        viewModelScope.launch {
            val entry = batch(batchId)?.logs?.firstOrNull { it.id == rowId } ?: return@launch
            val changed = if (time != null) {
                entry.copy(time = app.pennypulse.domain.behaviour.StatedTime.Exact(time))
            } else {
                entry.copy(time = null, daypart = null)
            }
            proposals.edit(batchId, changed)
        }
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
            local.update { it.copy(picker = ChatPicker(batchId, rowId, account, entry?.mode == AddMode.INCOME)) }
        }
    }

    fun closePicker() {
        local.update { it.copy(picker = null) }
    }

    fun pick(id: String?) {
        val p = local.value.picker ?: return
        local.update { it.copy(picker = null) }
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
        if (local.value.busy) return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            val b = batch(batchId)
            if (b != null) {
                val amounts = local.value.amounts
                val notes = local.value.notes
                for (entry in b.logs) {
                    val typedNote = notes[entry.id]
                    if (entry.id in amounts || typedNote != null) {
                        val amount = if (entry.id in amounts) ReviewRows.amountOf(entry, amounts) else entry.amount
                        proposals.edit(batchId, entry.copy(amount = amount, note = typedNote ?: entry.note))
                    }
                }
                // A limit's amount typed in the form reaches its row before Save, like a logged entry's.
                for (limit in b.proposals.filterIsInstance<Proposal.SetLimit>()) {
                    if (limit.id in amounts) proposals.edit(batchId, limit.copy(amount = ReviewRows.amountOf(limit, amounts)))
                }
                val result = proposals.confirm(batchId)
                val ids = b.proposals.map { it.id }.toSet()
                local.update { it.copy(amounts = it.amounts - ids, notes = it.notes - ids) }
                if (result is PennyResult.Ok) {
                    memories.saved(b, categoriesNow().associate { it.id to it.name })
                    local.update { it.copy(saved = it.saved + (batchId to result.value)) }
                    effects.send(ChatEffect.Saved(result.value))
                    formClosed(batchId, b.logs.map { it.id })
                }
            }
            local.update { it.copy(busy = false) }
        }
    }

    private suspend fun titleOf(entry: EntryValues): String? =
        entry.note?.takeIf { it.isNotBlank() } ?: entry.categoryId?.let { id -> (state.value.categories + categoriesNow()).firstOrNull { it.id == id }?.name }

    private suspend fun categoriesNow(): List<Category> = lookups.first().categories

    /** The person said yes in the delete dialog: only now is the entry deleted, through `delete_transaction` with the dialog as confirmation. */
    fun confirmDelete() {
        val ask = local.value.deleteAsk ?: return
        local.update { it.copy(deleteAsk = null) }
        viewModelScope.launch {
            if (entries.delete(ask.entryId) is PennyResult.Ok) effects.send(ChatEffect.Deleted)
        }
    }

    /** The person said no: nothing was deleted. */
    fun keepEntry() {
        local.update { it.copy(deleteAsk = null) }
    }

    /** The Undo of a setting that chat applied at once: puts it back as it was. */
    fun undoSetting(undoId: String) {
        viewModelScope.launch {
            if (settings.undo(undoId) is PennyResult.Ok) effects.send(ChatEffect.SettingUndone)
        }
    }

    fun undo(batchId: String) {
        viewModelScope.launch {
            if (proposals.undo(batchId) is PennyResult.Ok) local.update { it.copy(saved = it.saved - batchId) }
        }
    }

    private suspend fun batch(batchId: String): ProposalBatch? = proposals.observe(batchId).first()

    /** Quotes for the thinking line (Quote Engine, THEME.md §6): none when quotes are off, only encouraging ones when set so. */

    companion object {
        private const val STOP_MS = 5_000L

        /** "Penny is polishing this…" stays this long over the phone's answer, then the answer reads plain (LLD 23 §8.2). */
        private const val POLISH_MARK_MS = 1_000L

        /** The thinking line shows only for waits over about a second, and never adds delay (THEME.md §6). */
        private const val THINK_AFTER_MS = 1_000L

        /** The system note codes stored in the thread; the screen shows its own words for each (`code|arg|...` carries values). */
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
        const val NOTICE_DECLINED = "notice_declined"
        const val FEEDBACK_NO = "feedback_no"

        /** R10: the local model couldn't answer and the plan has no cloud route. */
        const val LOCAL_UNAVAILABLE = "local_unavailable"

        /** The composer's suggestions and the template workflows they run (all free, answered on the phone, H6). */
        const val SUGGEST_TODAY = "safe_to_spend_today"
        const val SUGGEST_MONTH = "where_money_went"
        const val SUGGEST_BUDGETS = "budget_tight"

        /** R8 (LLD 21 §19): a question waiting for the form is answered after two minutes. */
        private const val WAIT_MS = 120_000L
    }
}

/** For tests and previews: no notice to show and the question log off. Production binds the DataStore one. */
private object NoConsentStore : CloudConsent {
    override val noticeSeen = kotlinx.coroutines.flow.flowOf(true)
    override val questionLog = kotlinx.coroutines.flow.flowOf(false)

    override suspend fun accept(questionLog: Boolean) = Unit

    override suspend fun setQuestionLog(on: Boolean) = Unit
}
