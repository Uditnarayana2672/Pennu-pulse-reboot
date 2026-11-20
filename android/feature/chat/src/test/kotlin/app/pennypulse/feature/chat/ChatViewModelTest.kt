package app.pennypulse.feature.chat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.aicloud.AskOutcome
import app.pennypulse.core.aicloud.CloudAsker
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.config.AllowanceInfo
import app.pennypulse.core.config.AllowanceSource
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomIconCatalogRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.chat.RoomChatStore
import app.pennypulse.core.data.review.RoomAtomicWrites
import app.pennypulse.core.data.review.RoomLearnedPreferences
import app.pennypulse.core.data.review.RoomProposalStore
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.chat.ChatDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposalValidator
import app.pennypulse.domain.review.ProposedEntry
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Ask Penny's step 5 behaviour against the real chat store, review service and Room. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChatViewModelTest {
    private lateinit var db: PennyDatabase
    private lateinit var chatDb: ChatDatabase
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock: Clock = Clock.fixed(LocalDate.parse("2026-08-11").atTime(LocalTime.of(18, 10)).atZone(zone).toInstant(), zone)
    private val ids = IdGenerator { UUID.randomUUID().toString() }
    private lateinit var intake: ProposalIntake
    private lateinit var service: ProposalService
    private lateinit var store: RoomChatStore
    private val look = object : ChatPreferences {
        override val background = MutableStateFlow(ChatBackground.TRANSLUCENT)

        override suspend fun set(background: ChatBackground) {
            this.background.value = background
        }
    }

    @Before fun open() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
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
        Dispatchers.resetMain()
        db.close()
        chatDb.close()
    }

    /** What the gate says about cloud questions, and what the stub relay answers; each test sets what it needs. */
    private var decision: GateDecision = GateDecision.Hidden
    private var allowance: AllowanceInfo? = null
    private var reply: AskOutcome = AskOutcome.Answered("A canned reply.", 9, 10, LocalDate.parse("2026-12-01"), true)
    private var asks = 0
    private val asker = object : CloudAsker {
        override suspend fun ask(): AskOutcome {
            asks++
            return reply
        }
    }
    private val auth = object : AuthSession {
        override val state = MutableStateFlow<AuthState>(AuthState.SignedOut)

        override suspend fun signIn(activityContext: android.content.Context): SignInResult = error("the host signs in")

        override suspend fun signOut() = Unit

        override suspend fun accessToken(forceRefresh: Boolean): String? = null
    }

    private fun model() = ChatViewModel(
        store, service, look, RoomCategoryRepository(db, clock, ids), AccountRepository(db, clock, ids),
        FeatureGate { decision }, asker, auth, AllowanceSource { allowance },
    )

    private suspend fun ChatViewModel.await(what: (ChatUiState) -> Boolean) = withTimeout(10_000) { state.first(what) }

    @Test fun aSentMessageStaysOnThePhoneWithANoteThatAnswersComeLater() = runBlocking<Unit> {
        val vm = model()
        vm.setInput("  how much on food?  ")
        vm.send()
        val s = vm.await { it.items.size == 2 }
        assertEquals("how much on food?", assertIs<ChatItem.User>(s.items[0]).text)
        assertEquals(ChatViewModel.NOT_YET, assertIs<ChatItem.Note>(s.items[1]).text)
        assertEquals("", s.input)
    }

    @Test fun aBlankMessageIsNotSentAndNewChatClearsTheThread() = runBlocking<Unit> {
        val vm = model()
        vm.send("   ")
        vm.send("one")
        vm.await { it.items.size == 2 }
        vm.newChat()
        assertTrue(vm.await { it.empty }.empty)
    }

    @Test fun proposedEntriesUnderAnAnswerSaveThroughTheReviewService() = runBlocking<Unit> {
        val food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        val batch = intake.propose(ProposalOrigin.NL_TEXT, null, listOf(ProposedEntry("e1", AddMode.EXPENSE, Money(9_900), food, null, null, "tea"))).single()
        store.append(ChatRole.ASSISTANT, "Here is what I understood.", proposalBatchId = batch)
        val vm = model()
        val form = vm.await { s -> s.items.any { it is ChatItem.Form } }.items.filterIsInstance<ChatItem.Form>().single()
        assertEquals(1, form.saveCount)
        vm.setAmount("e1", "120")
        vm.save(batch)
        val saved = vm.await { s -> s.items.filterIsInstance<ChatItem.Form>().singleOrNull()?.savedCount == 1 }
        assertEquals(1, saved.items.filterIsInstance<ChatItem.Form>().single().savedCount)
        assertEquals(12_000L, db.txnDao().get("e1")!!.amountMinor)
    }

    @Test fun theBackgroundFollowsTheSetting() = runBlocking<Unit> {
        val vm = model()
        look.set(ChatBackground.SOLID)
        assertEquals(ChatBackground.SOLID, vm.await { it.background == ChatBackground.SOLID }.background)
    }

    // ------------------------------------------------------------------ cloud questions (step 6, stub relay)
    private suspend fun ChatViewModel.thread(count: Int) = await { it.items.size >= count }.items

    @Test fun anAllowedQuestionGoesToTheStubRelayAndTheCannedReplyIsShown() = runBlocking<Unit> {
        decision = GateDecision.Allowed
        val vm = model()
        vm.send("how much on food?")
        val items = vm.thread(2)
        assertEquals("how much on food?", assertIs<ChatItem.User>(items[0]).text)
        assertEquals("A canned reply.", assertIs<ChatItem.Note>(items[1]).text)
        assertEquals(1, asks)
    }

    @Test fun aQuestionThePlanDoesNotIncludeIsKeptButNeverSentAndPointsToThePlans() = runBlocking<Unit> {
        decision = GateDecision.Locked
        val vm = model()
        vm.send("why is my budget tight?")
        assertEquals(ChatViewModel.LOCKED, assertIs<ChatItem.Note>(vm.thread(2)[1]).text)
        assertEquals(0, asks)
    }

    @Test fun whenTheAllowanceIsUsedUpTheQuestionIsKeptAndNotSent() = runBlocking<Unit> {
        decision = GateDecision.LimitReached(10, 10, LocalDate.parse("2026-12-01"))
        val vm = model()
        vm.send("one more?")
        assertEquals(ChatViewModel.ALLOWANCE, assertIs<ChatItem.Note>(vm.thread(2)[1]).text)
        assertEquals(0, asks)
    }

    @Test fun anUnsupportedOrSwitchedOffFeatureKeepsTheOldNoteAndSendsNothing() = runBlocking<Unit> {
        for (d in listOf(GateDecision.Hidden, GateDecision.Unsupported)) {
            decision = d
            val vm = model()
            vm.newChat()
            vm.await { it.items.isEmpty() }
            vm.send("hello")
            assertEquals(ChatViewModel.NOT_YET, assertIs<ChatItem.Note>(vm.thread(2)[1]).text)
        }
        assertEquals(0, asks)
    }

    @Test fun aQuestionThatNeedsSignInOpensTheSheetThenAsksAgainAfterAGoodSignIn() = runBlocking<Unit> {
        decision = GateDecision.Allowed
        reply = AskOutcome.NeedsSignIn
        val vm = model()
        vm.send("how much left?")
        vm.await { it.signInRequested }
        assertEquals(1, vm.state.value.items.size, "the message waits; nothing was answered yet")

        reply = AskOutcome.Answered("A canned reply.", 9, 10, LocalDate.parse("2026-12-01"), true)
        vm.signInDone(SignInResult.Done(AuthState.SignedIn("a".repeat(64), null)))
        val s = vm.await { it.items.size == 2 }
        assertEquals("A canned reply.", assertIs<ChatItem.Note>(s.items[1]).text)
        assertEquals(false, s.signInRequested)
        assertEquals(2, asks)
    }

    @Test fun closingTheSignInSheetOrFailingSaysSoAndAsksNothing() = runBlocking<Unit> {
        decision = GateDecision.Allowed
        reply = AskOutcome.NeedsSignIn
        val vm = model()
        vm.send("q1")
        vm.await { it.signInRequested }
        vm.signInDone(SignInResult.Cancelled)
        assertEquals(ChatViewModel.SIGNIN_NEEDED, assertIs<ChatItem.Note>(vm.thread(2)[1]).text)
        vm.signInDone(SignInResult.Network)
        assertEquals(ChatViewModel.SIGNIN_FAILED, assertIs<ChatItem.Note>(vm.thread(3)[2]).text)
        assertEquals(1, asks)
    }

    @Test fun eachRefusalFromTheRelayIsItsOwnNote() = runBlocking<Unit> {
        decision = GateDecision.Allowed
        val cases = listOf(
            AskOutcome.QuotaExhausted(10, 10, LocalDate.parse("2026-12-01")) to ChatViewModel.ALLOWANCE,
            AskOutcome.Locked to ChatViewModel.LOCKED,
            AskOutcome.RateLimited to ChatViewModel.RATE_LIMITED,
            AskOutcome.Busy to ChatViewModel.BUSY,
            AskOutcome.DeviceNotVerified to ChatViewModel.DEVICE,
            AskOutcome.Offline to ChatViewModel.OFFLINE,
            AskOutcome.Failed("Internal") to ChatViewModel.FAILED,
        )
        for ((outcome, note) in cases) {
            reply = outcome
            val vm = model()
            vm.newChat()
            vm.await { it.items.isEmpty() }
            vm.send("q")
            assertEquals(note, assertIs<ChatItem.Note>(vm.thread(2)[1]).text, outcome.toString())
        }
    }

    @Test fun theAllowanceLineFollowsTheAllowanceSource() = runBlocking<Unit> {
        val vm = model()
        allowance = AllowanceInfo.Left(7, 10, LocalDate.parse("2026-12-01"))
        vm.send("hi")
        assertEquals(allowance, vm.await { it.items.isNotEmpty() }.allowance)
        allowance = AllowanceInfo.Reached(10, 10, LocalDate.parse("2026-12-01"))
        vm.send("again")
        assertEquals(allowance, vm.await { it.items.size >= 3 }.allowance)
    }
}
