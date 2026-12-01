package app.pennypulse.feature.chat

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.core.ai.harness.ChatTaskRunner
import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.harness.EntryDesk
import app.pennypulse.core.ai.harness.Harness
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.harness.ReviewDesk
import app.pennypulse.core.ai.harness.Router
import app.pennypulse.core.ai.harness.SettingsDesk
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.harness.UnderstandingValidator
import app.pennypulse.core.ai.harness.WorkflowCatalog
import app.pennypulse.core.ai.memory.AdviceBook
import app.pennypulse.core.ai.memory.MemoryBook
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.config.AllowanceInfo
import app.pennypulse.core.config.AllowanceSource
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomIconCatalogRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.LedgerRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.chat.RoomChatStore
import app.pennypulse.core.data.memory.RoomMemoryStore
import app.pennypulse.core.data.review.RoomAtomicWrites
import app.pennypulse.core.data.review.RoomLearnedPreferences
import app.pennypulse.core.data.review.RoomProposalStore
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.chat.ChatDatabase
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.EntryValues
import app.pennypulse.domain.review.ProposalValidator
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before

/** The real chat store, review service and Room, with the harness of P13 part E and a scripted model. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class ChatViewModelFixture {
    protected lateinit var db: PennyDatabase
    protected lateinit var chatDb: ChatDatabase
    protected val zone = ZoneId.of("Asia/Kolkata")
    protected var now = LocalDate.parse("2026-08-11").atTime(LocalTime.of(18, 10)).atZone(zone).toInstant()
    protected val clock: Clock = object : Clock() {
        override fun getZone() = this@ChatViewModelFixture.zone

        override fun withZone(zone: ZoneId?) = this

        override fun instant() = now
    }
    protected val ids = IdGenerator { UUID.randomUUID().toString() }
    protected lateinit var intake: ProposalIntake
    protected lateinit var service: ProposalService
    protected lateinit var store: RoomChatStore
    protected val look = object : ChatPreferences {
        override val background = MutableStateFlow(ChatBackground.TRANSLUCENT)

        override suspend fun set(background: ChatBackground) {
            this.background.value = background
        }
    }

    protected val main = UnconfinedTestDispatcher()

    @Before fun open() {
        Dispatchers.setMain(main)
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = PennyDatabase.inMemory(context)
        chatDb = ChatDatabase.inMemory(context)
        runBlocking {
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
        }
        store = RoomChatStore(chatDb, clock, ids)
        val proposals = RoomProposalStore(db, clock)
        val validator = ProposalValidator(RoomReviewFacts(db), { _, _, _ -> false }, clock)
        intake = ProposalIntake(proposals, validator, ids, clock)
        val txns = TransactionRepository(db, clock, ids)
        service = ProposalService(
            proposals,
            validator,
            ActionExecutor(SetActionCatalog(setOf(LogTransactionAction(txns), DeleteTransactionAction(txns))), PolicyEngine { GateDecision.Allowed }, intake),
            RoomAtomicWrites(db),
            RoomReviewMarks(db, clock),
            RoomLearnedPreferences(db, clock, ids),
            RoomIconCatalogRepository(db, 1),
        )
    }

    @After fun close() {
        // Cancel the view models' work and wait for it, so nothing still runs on Main while the test resets it.
        runBlocking { models.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
        db.close()
        chatDb.close()
    }

    protected val models = mutableListOf<ChatViewModel>()

    /** What the gate says, and what the scripted model does; each test sets what it needs. */
    protected var decision: GateDecision = GateDecision.Allowed
    protected var allowance: AllowanceInfo? = null
    protected var stop: Stop? = null
    protected var understand: (PreparedInput) -> List<Segment> = { emptyList() }
    protected var calls = 0

    /** While set, the scripted model waits here after the request was shaped, so the run can be seen in progress. */
    protected var hold: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    protected var readiness = app.pennypulse.core.ai.harness.CloudReadiness.READY
    protected var questions: app.pennypulse.core.ai.harness.QuestionAnswerer = app.pennypulse.core.ai.harness.QuestionAnswerer.NOT_YET
    protected val consent = FakeConsent()

    protected inner class FakeConsent : app.pennypulse.domain.ai.CloudConsent {
        override val noticeSeen = MutableStateFlow(false)
        override val questionLog = MutableStateFlow(true)
        var accepted: Boolean? = null

        override suspend fun accept(questionLog: Boolean) {
            accepted = questionLog
            noticeSeen.value = true
            readiness = app.pennypulse.core.ai.harness.CloudReadiness.READY
        }

        override suspend fun setQuestionLog(on: Boolean) {
            questionLog.value = on
        }
    }
    protected val sentTurns = mutableListOf<List<String>>()
    protected val model = UnderstanderFactory { call: CloudCall ->
        sentTurns += call.turns
        Understander { input ->
            calls++
            val s = stop
            if (s != null) {
                call.sink.stopped(s)
                PennyResult.Err(PennyError.Unavailable(retryable = true))
            } else {
                call.sink.shaped("""{"body":{}}""", "masked", emptySet(), 0, 1)
                hold?.await()
                PennyResult.Ok(Understanding(understand(input), "fake"))
            }
        }
    }
    protected val settingsDesk = FakeSettings()

    protected inner class FakeSettings : SettingsDesk {
        val applied = mutableListOf<Pair<String, String>>()
        val undone = mutableListOf<String>()

        override suspend fun apply(key: String, value: String): PennyResult<String> {
            applied += key to value
            return PennyResult.Ok("undo-1")
        }

        override suspend fun undo(undoId: String): PennyResult<Unit> = PennyResult.Ok(Unit).also { undone += undoId }

        override suspend fun canWrite(key: String, value: String) = true
    }
    protected val entryDesk = FakeEntries()

    protected inner class FakeEntries : EntryDesk {
        val deleted = mutableListOf<String>()
        val entry = EntryValues(Money(45_000), null, null, java.time.LocalDate.parse("2026-11-20"), "petrol")

        override suspend fun load(id: String): EntryValues? = entry.takeIf { id == "e1" }

        override suspend fun search(text: String): List<String> = emptyList()

        override suspend fun delete(id: String): PennyResult<Unit> = PennyResult.Ok(Unit).also { deleted += id }

        override suspend fun undoBatch(batchId: String): PennyResult<Unit> = PennyResult.Ok(Unit)
    }
    protected val auth = object : AuthSession {
        override val state = MutableStateFlow<AuthState>(AuthState.SignedOut)

        override suspend fun signIn(activityContext: android.content.Context): SignInResult = error("the host signs in")

        override suspend fun signOut() = Unit

        override suspend fun accessToken(forceRefresh: Boolean): String? = null
    }

    protected suspend fun foodId() = db.categoryDao().allLive().first { it.templateKey == "food" }.id

    protected fun harness(gate: FeatureGate = FeatureGate { decision }, handsQuestionsOver: Boolean = false): Harness {
        val categories = RoomCategoryRepository(db, clock, ids)
        val context = HarnessContext {
            val cats = categories.observe(CategoryKind.EXPENSE).first().map { CategoryOption(it.category.id, it.category.name, income = false) }
            ContextSnapshot(Language.EN, LocalDate.now(clock), categories = cats, cloud = readiness)
        }
        val desk = ReviewDesk(intake, service)
        return Harness(
            context,
            model,
            UnderstandingValidator(WorkflowCatalog.NONE, gate),
            Router(ids),
            desk,
            gate,
            clock,
            { "req" },
            questions = questions,
            tasks = ChatTaskRunner(settingsDesk, desk, ids, Texts(), entryDesk),
            renamesChats = !handsQuestionsOver,
            handsQuestionsOver = handsQuestionsOver,
            memory = MemoryBook(remembered(), RoomLearnedPreferences(db, clock, ids)),
        )
    }

    protected fun remembered() = RoomMemoryStore(db, clock)

    protected fun adviceBook(): AdviceBook {
        val board = BudgetRepository(db, clock, ids)
        val actions = SetActionCatalog(setOf(BudgetPaceAction(board)))
        val executor = ActionExecutor(actions, PolicyEngine { GateDecision.Allowed }) { _, _, _ -> error("No writes") }
        return AdviceBook(remembered(), executor, LedgerRepository(db, zone), { false }, clock, ids)
    }

    protected fun chatMemory() = ChatMemory(remembered(), RoomLearnedPreferences(db, clock, ids), adviceBook())

    protected lateinit var sessions: ChatSessionManager

    protected fun manager(h: Harness) = ChatSessionManager(h, store, store, service, clock).also { sessions = it }

    protected fun model(gate: FeatureGate = FeatureGate { decision }): ChatViewModel {
        val h = harness(gate)
        return ChatViewModel(
            store, service, look, RoomCategoryRepository(db, clock, ids), AccountRepository(db, clock, ids), h, auth,
            AllowanceSource { allowance },
            settingsDesk,
            entryDesk,
            consent,
            sessions = store,
            sessionManager = manager(h),
            clock = clock,
            memory = chatMemory(),
        ).also { models += it }
    }

    protected suspend fun ChatViewModel.await(what: (ChatUiState) -> Boolean) = withTimeout(10_000) { state.first(what) }

    /** The thread once the run has ended (P13 part H: while it runs, the thread also shows the live trace). */
    protected suspend fun ChatViewModel.thread(count: Int) = await { !it.working && it.items.size >= count }.items

    protected suspend fun ChatViewModel.note(count: Int): String {
        val state = await { !it.working && it.items.size >= count && it.items.lastOrNull() is ChatItem.Note }
        return assertIs<ChatItem.Note>(state.items.last()).text
    }
}
