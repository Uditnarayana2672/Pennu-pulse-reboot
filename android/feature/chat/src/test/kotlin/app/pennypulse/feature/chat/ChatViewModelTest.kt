package app.pennypulse.feature.chat

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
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
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.DeleteKind
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.EntryTarget
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.OutOfScopeKind
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.chat.ChatRole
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
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposalValidator
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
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

/** Ask Penny against the real chat store, review service and Room, with the harness of P13 part E and a scripted model. */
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

    private val main = UnconfinedTestDispatcher()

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

    private val models = mutableListOf<ChatViewModel>()

    /** What the gate says, and what the scripted model does; each test sets what it needs. */
    private var decision: GateDecision = GateDecision.Allowed
    private var allowance: AllowanceInfo? = null
    private var stop: Stop? = null
    private var understand: (PreparedInput) -> List<Segment> = { emptyList() }
    private var calls = 0

    /** While set, the scripted model waits here after the request was shaped, so the run can be seen in progress. */
    private var hold: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    private var readiness = app.pennypulse.core.ai.harness.CloudReadiness.READY
    private var questions: app.pennypulse.core.ai.harness.QuestionAnswerer = app.pennypulse.core.ai.harness.QuestionAnswerer.NOT_YET
    private val consent = object : app.pennypulse.domain.ai.CloudConsent {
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
    private val model = UnderstanderFactory { call: CloudCall ->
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
    private val settingsDesk = object : SettingsDesk {
        val applied = mutableListOf<Pair<String, String>>()
        val undone = mutableListOf<String>()

        override suspend fun apply(key: String, value: String): PennyResult<String> {
            applied += key to value
            return PennyResult.Ok("undo-1")
        }

        override suspend fun undo(undoId: String): PennyResult<Unit> = PennyResult.Ok(Unit).also { undone += undoId }

        override suspend fun canWrite(key: String, value: String) = true
    }
    private val entryDesk = object : EntryDesk {
        val deleted = mutableListOf<String>()
        val entry = EntryValues(Money(45_000), null, null, java.time.LocalDate.parse("2026-11-20"), "petrol")

        override suspend fun load(id: String): EntryValues? = entry.takeIf { id == "e1" }

        override suspend fun search(text: String): List<String> = emptyList()

        override suspend fun delete(id: String): PennyResult<Unit> = PennyResult.Ok(Unit).also { deleted += id }

        override suspend fun undoBatch(batchId: String): PennyResult<Unit> = PennyResult.Ok(Unit)
    }
    private val auth = object : AuthSession {
        override val state = MutableStateFlow<AuthState>(AuthState.SignedOut)

        override suspend fun signIn(activityContext: android.content.Context): SignInResult = error("the host signs in")

        override suspend fun signOut() = Unit

        override suspend fun accessToken(forceRefresh: Boolean): String? = null
    }

    private suspend fun foodId() = db.categoryDao().allLive().first { it.templateKey == "food" }.id

    private fun harness(gate: FeatureGate = FeatureGate { decision }): Harness {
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
        )
    }

    private fun model(gate: FeatureGate = FeatureGate { decision }): ChatViewModel =
        ChatViewModel(
            store, service, look, RoomCategoryRepository(db, clock, ids), AccountRepository(db, clock, ids), harness(gate), auth,
            AllowanceSource {
                allowance
            },
            settingsDesk,
            entryDesk,
            consent,
        ).also {
            models +=
                it
        }

    private suspend fun ChatViewModel.await(what: (ChatUiState) -> Boolean) = withTimeout(10_000) { state.first(what) }

    /** The thread once the run has ended (P13 part H: while it runs, the thread also shows the live trace). */
    private suspend fun ChatViewModel.thread(count: Int) = await { !it.working && it.items.size >= count }.items

    private suspend fun ChatViewModel.note(count: Int): String {
        val state = await { !it.working && it.items.size >= count && it.items.lastOrNull() is ChatItem.Note }
        return assertIs<ChatItem.Note>(state.items.last()).text
    }

    @Test fun aTypedLogLandsInTheFormAndNothingIsSavedUntilSave() = runBlocking<Unit> {
        val food = foodId()
        understand =
            { p ->
                listOf(Segment(0..1, Intent.LOG, SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate(p.amounts[0].id), CategoryChoice.Existing(food))))
            }
        val vm = model()
        vm.setInput("  lunch 300  ")
        vm.send()
        val s = vm.await { st -> st.items.any { it is ChatItem.Form } }
        assertEquals("lunch 300", assertIs<ChatItem.User>(s.items[0]).text)
        val answer = assertIs<ChatItem.Answer>(s.items[1])
        assertNotNull(answer.trace, "the form's message carries the trace")
        val form = s.items.filterIsInstance<ChatItem.Form>().single()
        assertEquals(1, form.saveCount)
        val rowId = service.observe(form.batchId).first()!!.proposals.single().id
        assertEquals(null, db.txnDao().get(rowId), "nothing is written before Save (S7-C6)")
        assertEquals("", s.input)

        vm.save(form.batchId)
        vm.await { st -> st.items.filterIsInstance<ChatItem.Form>().singleOrNull()?.savedCount == 1 }
        assertEquals(30_000L, db.txnDao().get(rowId)!!.amountMinor)
    }

    @Test fun aRefusalIsPennysAnswerWithItsTrace() = runBlocking<Unit> {
        understand = { p -> listOf(Segment(0..p.words.lastIndex, Intent.OUT_OF_SCOPE, SegmentFields.OutOfScope(OutOfScopeKind.MOVE_MONEY))) }
        val vm = model()
        vm.send("send 500 to Ravi")
        val answer = assertIs<ChatItem.Answer>(vm.thread(2)[1])
        assertEquals("I can't move money. Want me to log it once you've paid?", answer.text)
        assertEquals(listOf("prepare", "privacy", "understand", "check", "route"), answer.trace?.steps?.map { it.name })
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
        val batch = intake.propose(
            ProposalOrigin.NL_TEXT,
            null,
            listOf(Proposal.Log("e1", AddMode.EXPENSE, Money(9_900), foodId(), null, null, "tea")),
        ).single()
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

    // ------------------------------------------------------------------ gates and cloud stops
    @Test fun aMessageThePlanDoesNotIncludeIsKeptButNeverSent() = runBlocking<Unit> {
        for (d in listOf(GateDecision.Locked, GateDecision.Hidden, GateDecision.Unsupported)) {
            decision = d
            store.deleteAll() // see eachCloudStopIsItsOwnNote: nothing of the previous case may be read
            val vm = model()
            vm.send("why is my budget tight?")
            assertEquals(ChatViewModel.LOCKED, assertIs<ChatItem.Note>(vm.thread(2)[1]).text, d.toString())
        }
        assertEquals(0, calls)
    }

    @Test fun whenTheAllowanceIsUsedUpTheMessageIsKeptAndNotSent() = runBlocking<Unit> {
        decision = GateDecision.LimitReached(10, 10, LocalDate.parse("2026-12-01"))
        val vm = model()
        vm.send("one more?")
        assertEquals("${ChatViewModel.ALLOWANCE}|10|10|2026-12-01", assertIs<ChatItem.Note>(vm.thread(2)[1]).text, "the note carries the numbers it shows")
        assertEquals(0, calls)
    }

    @Test fun aMessageThatNeedsSignInOpensTheSheetThenAsksAgainAfterAGoodSignIn() = runBlocking<Unit> {
        stop = Stop.NeedsSignIn
        val vm = model()
        vm.send("how much left?")
        vm.await { state -> state.signInAsk && state.items.any { it !is ChatItem.Live } }
        assertEquals(1, vm.state.value.items.count { it !is ChatItem.Live }, "the message waits; nothing was answered yet")
        vm.continueSignIn()
        vm.await { it.signInRequested && !it.signInAsk }

        stop = null
        vm.signInDone(SignInResult.Done(AuthState.SignedIn("a".repeat(64), null)))
        val items = vm.thread(2)
        assertEquals("I didn't get that. Try 'auto 250' or ask a question.", assertIs<ChatItem.Answer>(items[1]).text)
        assertEquals(false, vm.state.value.signInRequested)
        assertEquals(2, calls)
    }

    @Test fun closingTheSignInSheetOrFailingSaysSoAndAsksNothing() = runBlocking<Unit> {
        stop = Stop.NeedsSignIn
        val vm = model()
        vm.send("q1")
        vm.await { it.signInAsk }
        vm.continueSignIn()
        vm.signInDone(SignInResult.Cancelled)
        assertEquals(ChatViewModel.SIGNIN_NEEDED, vm.note(2))
        vm.signInDone(SignInResult.Network)
        assertEquals(ChatViewModel.SIGNIN_FAILED, vm.note(3))
        assertEquals(1, calls)
    }

    @Test fun eachCloudStopIsItsOwnNote() = runBlocking<Unit> {
        val cases = listOf(
            Stop.LimitReached(10, 10, LocalDate.parse("2026-12-01")) to "${ChatViewModel.ALLOWANCE}|10|10|2026-12-01",
            Stop.Locked() to ChatViewModel.LOCKED,
            Stop.RateLimited to ChatViewModel.RATE_LIMITED,
            Stop.Busy to ChatViewModel.BUSY,
            Stop.DeviceNotVerified to ChatViewModel.DEVICE,
            Stop.Offline to ChatViewModel.OFFLINE,
            Stop.PrivacyBlocked to ChatViewModel.PRIVACY,
            Stop.LocalUnavailable to ChatViewModel.LOCAL_UNAVAILABLE,
            Stop.Failed("Internal") to ChatViewModel.FAILED,
        )
        for ((s, note) in cases) {
            stop = s
            // Review fix (this test failed under load): `newChat()` + `await { items.isEmpty() }` returned at once, because the view
            // model's first state is already empty, so the next case could land in the previous case's conversation. Clearing the store
            // directly, and waiting for it, leaves nothing of an earlier case to be read.
            store.deleteAll()
            val vm = model()
            vm.send("q")
            assertEquals(note, vm.note(2), s.toString())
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

    /** P13 part G: a setting that only restyles the app is applied at once, the toast offers Undo, and Undo puts it back. */
    @Test fun aSettingAppliedByChatShowsAnUndoToastAndUndoPutsItBack() = runBlocking<Unit> {
        understand = { listOf(Segment(0..3, Intent.SETTING, SegmentFields.Setting("theme", "lilac"))) }
        val vm = model()
        val effects = mutableListOf<ChatEffect>()
        val collector = launch { vm.effectFlow.collect { effects += it } }
        vm.send("switch to lilac theme please")
        val thread = vm.thread(2)
        assertEquals("Theme set to Lilac.", (thread.last() as ChatItem.Answer).text)
        withTimeout(10_000) { while (effects.isEmpty()) delay(10) }
        val toast = effects.single() as ChatEffect.SettingApplied
        assertEquals("Undo", toast.undoLabel)
        vm.undoSetting(toast.undoId)
        withTimeout(10_000) { while (settingsDesk.undone.isEmpty()) delay(10) }
        assertEquals(listOf("undo-1"), settingsDesk.undone)
        collector.cancel()
    }

    /** P13 part G, H9: asking for an account-level screen only opens it; nothing is applied and no form appears. */
    @Test fun anAccountLevelRequestOnlyOpensItsScreen() = runBlocking<Unit> {
        understand = { listOf(Segment(0..3, Intent.NAVIGATE, SegmentFields.Navigate("delete_data"))) }
        val vm = model()
        val effects = mutableListOf<ChatEffect>()
        val collector = launch { vm.effectFlow.collect { effects += it } }
        vm.send("delete all my data now")
        val thread = vm.thread(2)
        assertTrue(thread.none { it is ChatItem.Form })
        withTimeout(10_000) { while (effects.isEmpty()) delay(10) }
        assertEquals(ChatEffect.OpenScreen("delete_data", null, null), effects.single())
        assertTrue(settingsDesk.applied.isEmpty())
        collector.cancel()
    }

    /** P13 part G, AI-U07: a delete asked in chat shows the confirm dialog and deletes only after the person says yes. */
    @Test fun aDeleteByChatWaitsForTheDialogsYesAndNoDeletesNothing() = runBlocking<Unit> {
        understand = { listOf(Segment(0..2, Intent.DELETE, SegmentFields.Delete(DeleteKind.ENTRY, EntryTarget.Recent("e1")))) }
        val vm = model()
        val effects = mutableListOf<ChatEffect>()
        val collector = launch { vm.effectFlow.collect { effects += it } }
        vm.send("delete the petrol one")
        val ask = withTimeout(10_000) { vm.state.first { it.deleteAsk != null } }.deleteAsk!!
        assertEquals("e1", ask.entryId)
        assertEquals("petrol", ask.title)
        assertTrue(entryDesk.deleted.isEmpty(), "nothing is deleted while the dialog is open")
        vm.keepEntry()
        assertEquals(null, withTimeout(10_000) { vm.state.first { it.deleteAsk == null } }.deleteAsk)
        assertTrue(entryDesk.deleted.isEmpty(), "No keeps the entry")

        vm.send("delete the petrol one again")
        withTimeout(10_000) { vm.state.first { it.deleteAsk != null } }
        vm.confirmDelete()
        withTimeout(10_000) { while (entryDesk.deleted.isEmpty()) delay(10) }
        assertEquals(listOf("e1"), entryDesk.deleted)
        withTimeout(10_000) { while (ChatEffect.Deleted !in effects) delay(10) }
        collector.cancel()
    }

    // ------------------------------------------------------------------ P13 part H: the live trace, gates 5-6, chips, feedback
    @Test fun whileTheModelWorksTheThreadShowsTheLiveTraceThenTheAnswerCarriesItCollapsed() = runBlocking<Unit> {
        understand = { p -> listOf(Segment(0..p.words.lastIndex, Intent.OUT_OF_SCOPE, SegmentFields.OutOfScope(OutOfScopeKind.MOVE_MONEY))) }
        hold = kotlinx.coroutines.CompletableDeferred()
        val vm = model()
        vm.send("send 500 to Ravi")
        val live = vm.await { s -> s.items.any { it is ChatItem.Live } }
        val running = assertIs<ChatItem.Live>(live.items.last()).trace
        assertEquals(listOf("prepare", "privacy", "understand"), running.steps.map { it.name })
        assertEquals(app.pennypulse.domain.chat.StepStatus.RUNNING, running.steps.last().status, "the cloud call has not answered yet")
        assertTrue(live.working)

        hold!!.complete(Unit)
        val answer = assertIs<ChatItem.Answer>(vm.thread(2)[1])
        assertTrue(answer.trace!!.steps.none { it.status == app.pennypulse.domain.chat.StepStatus.RUNNING })
        assertTrue(answer.key !in vm.state.value.openTraces, "collapsed when done")
        assertTrue(vm.state.value.items.none { it is ChatItem.Live })
    }

    @Test fun theThinkingLineShowsOnlyAfterASecondOfWaiting() = runBlocking<Unit> {
        hold = kotlinx.coroutines.CompletableDeferred()
        val quotes = app.pennypulse.domain.content.ContentSource {
            listOf(
                app.pennypulse.domain.content.ContentItem(
                    "q1",
                    app.pennypulse.domain.content.ContentType.QUOTE,
                    "en",
                    emptyList(),
                    app.pennypulse.domain.content.ContentTone.REFLECTIVE,
                    "Spend less than you earn.",
                    "Anon",
                ),
            )
        }
        val vm = ChatViewModel(
            store, service, look, RoomCategoryRepository(db, clock, ids), AccountRepository(db, clock, ids), harness(), auth, AllowanceSource { null },
            settingsDesk, entryDesk, consent.also { readiness = app.pennypulse.core.ai.harness.CloudReadiness.READY }, quotes,
        ).also { models += it }
        vm.send("q")
        vm.await { s -> s.items.any { it is ChatItem.Live } }
        assertTrue(vm.state.value.items.none { it is ChatItem.Thinking }, "never for a short wait")
        main.scheduler.advanceTimeBy(1_001)
        val thinking = vm.await { s -> s.items.any { it is ChatItem.Thinking } }.items.filterIsInstance<ChatItem.Thinking>().single()
        assertEquals(listOf("“Spend less than you earn.”"), thinking.lines)
        hold!!.complete(Unit)
        vm.thread(2)
        assertTrue(vm.state.value.items.none { it is ChatItem.Thinking }, "gone when the answer arrives")
    }

    @Test fun theFirstMessageWaitsForTheCloudNoticeAndIsAskedOnceItIsAccepted() = runBlocking<Unit> {
        readiness = app.pennypulse.core.ai.harness.CloudReadiness.NEEDS_NOTICE
        val vm = model()
        vm.send("how much left?")
        val notice = vm.await { s -> s.items.any { it is ChatItem.Notice } }.items.filterIsInstance<ChatItem.Notice>().single()
        assertEquals(true, notice.questionLog, "the question log is on by default (PP-D60)")
        assertEquals(0, calls, "nothing left the phone")

        vm.setNoticeQuestionLog(false)
        vm.acceptNotice()
        vm.thread(2)
        assertEquals(false, consent.accepted, "remembered with the switch as the person left it")
        assertEquals(1, calls, "the waiting message is asked once")
        assertTrue(vm.state.value.items.none { it is ChatItem.Notice })
    }

    @Test fun notNowOnTheCloudNoticeSendsNothingAndSaysWhatStillWorks() = runBlocking<Unit> {
        readiness = app.pennypulse.core.ai.harness.CloudReadiness.NEEDS_NOTICE
        val vm = model()
        vm.send("how much left?")
        vm.await { s -> s.items.any { it is ChatItem.Notice } }
        vm.declineNotice()
        assertEquals(ChatViewModel.NOTICE_DECLINED, vm.note(2))
        assertEquals(0, calls)
        assertEquals(null, consent.accepted)
    }

    @Test fun aSuggestionStillAnswersOnThePhoneWhenTheAllowanceIsUsedUp() = runBlocking<Unit> {
        decision = GateDecision.LimitReached(10, 10, LocalDate.parse("2026-12-01"))
        val vm = model()
        vm.suggest(Suggestion("How much can I spend today?", ChatViewModel.SUGGEST_TODAY))
        val thread = vm.thread(2)
        assertEquals("How much can I spend today?", assertIs<ChatItem.User>(thread[0]).text)
        assertIs<ChatItem.Answer>(thread[1])
        assertEquals(0, calls, "no model, nothing counted")
    }

    @Test fun theLatestAnswersChipsActOnceAndGoAway() = runBlocking<Unit> {
        understand = { p -> listOf(Segment(0..p.words.lastIndex, Intent.QUESTION, SegmentFields.Question(null))) }
        val vm = model()
        vm.send("what is my net worth trend")
        val answer = vm.thread(2).filterIsInstance<ChatItem.Answer>().last()
        assertEquals(3, answer.chips.size, "I can't answer that yet + 3 suggestions (LLD 21 §10.0)")
        vm.tapChip(answer.chips.first())
        val after = vm.thread(4)
        assertEquals(answer.chips.first().label, assertIs<ChatItem.User>(after[2]).text, "the chip was sent as the next message")
        assertTrue(after.filterIsInstance<ChatItem.Answer>().first().chips.isEmpty(), "older answers lose their chips")
        assertEquals(2, calls)
    }

    @Test fun fc172_aWorkflowAnswerAsksDidIGetThatRightAndNoLeavesANote() = runBlocking<Unit> {
        questions = app.pennypulse.core.ai.harness.QuestionAnswerer { _, trace ->
            trace.begin(app.pennypulse.core.ai.harness.StepName.RUN, app.pennypulse.core.ai.harness.Where.PHONE, "streak_status()").finish("12 days")
            trace.emit(app.pennypulse.core.ai.harness.HarnessEvent.Replied("You've logged 12 days in a row."))
            emptyMap()
        }
        val vm = model()
        vm.suggest(Suggestion("What's my streak?", "streak"))
        val answer = vm.thread(2).filterIsInstance<ChatItem.Answer>().single()
        assertTrue(answer.askFeedback)
        vm.feedback(answer.key, right = false)
        assertEquals(ChatViewModel.FEEDBACK_NO, vm.note(3))
        assertTrue(vm.state.value.items.filterIsInstance<ChatItem.Answer>().none { it.askFeedback }, "asked once")
    }

    @Test fun aLockedFeatureNoteNamesTheFeature() = runBlocking<Unit> {
        decision = GateDecision.Allowed
        val gated = FeatureGate { if (it == app.pennypulse.domain.gate.FeatureKeys.CHAT_LOGGING) GateDecision.Locked else GateDecision.Allowed }
        val food = foodId()
        understand = { p ->
            listOf(Segment(0..1, Intent.LOG, SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate(p.amounts[0].id), CategoryChoice.Existing(food))))
        }
        val vm = model(gated)
        vm.send("lunch 300")
        assertEquals("${ChatViewModel.LOCKED}|chat_logging", vm.note(2))
    }

    // ---- P14 E3: the Ask Penny mic
    private class Speech(var events: List<app.pennypulse.domain.voice.SpeechEvent>, var choice: app.pennypulse.domain.voice.EngineChoice) :
        app.pennypulse.domain.voice.SpeechInput,
        app.pennypulse.domain.voice.SpeechRoute {
        var stops = 0

        override suspend fun availability(language: String?) = app.pennypulse.domain.voice.SpeechAvailability.READY

        override fun listen(config: app.pennypulse.domain.voice.ListenConfig) = kotlinx.coroutines.flow.flowOf(*events.toTypedArray())

        override fun stop() {
            stops++
        }

        override suspend fun choose(language: String?) = choice
    }

    private val spoken = listOf(
        app.pennypulse.domain.voice.SpeechEvent.Ready,
        app.pennypulse.domain.voice.SpeechEvent.Final("lunch 300", app.pennypulse.domain.voice.SpeechEngine.WHISPER_LOCAL),
        app.pennypulse.domain.voice.SpeechEvent.Ended,
    )

    private fun voiceModel(
        speech: Speech,
        voiceGate: FeatureGate = FeatureGate { GateDecision.Allowed },
    ): ChatViewModel =
        ChatViewModel(
            store, service, look, RoomCategoryRepository(db, clock, ids), AccountRepository(db, clock, ids), harness(), auth, AllowanceSource { null },
            settingsDesk, entryDesk, consent, speech = speech, route = speech, voiceGate = voiceGate,
        ).also { models += it }

    @Test fun spokenWordsAreSentLikeTypedTextWithTheVoiceMarker() = runBlocking<Unit> {
        val food = foodId()
        understand =
            { p ->
                listOf(Segment(0..1, Intent.LOG, SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate(p.amounts[0].id), CategoryChoice.Existing(food))))
            }
        val vm = voiceModel(Speech(spoken, app.pennypulse.domain.voice.EngineChoice.Use(app.pennypulse.domain.voice.SpeechEngine.WHISPER_LOCAL)))
        vm.startVoice()
        val s = vm.await { st -> st.items.any { it is ChatItem.Form } }
        val user = assertIs<ChatItem.User>(s.items[0])
        assertEquals("lunch 300", user.text)
        assertEquals(true, user.byVoice)
        assertEquals(1, s.items.filterIsInstance<ChatItem.Form>().single().saveCount)
    }

    @Test fun aTypedMessageHasNoVoiceMarker() = runBlocking<Unit> {
        understand = { p -> listOf(Segment(0..p.words.lastIndex, Intent.OUT_OF_SCOPE, SegmentFields.OutOfScope(OutOfScopeKind.MOVE_MONEY))) }
        val vm = voiceModel(Speech(spoken, app.pennypulse.domain.voice.EngineChoice.NotAvailable))
        vm.send("send 500 to Ravi")
        assertEquals(false, assertIs<ChatItem.User>(vm.thread(2)[0]).byVoice)
    }

    @Test fun theMicShowsWhenAnEngineIsReadyAndHidesWhenNothingCanListenAndTheGateIsHidden() = runBlocking<Unit> {
        val speech = Speech(spoken, app.pennypulse.domain.voice.EngineChoice.NotAvailable)
        val vm = voiceModel(speech, FeatureGate { GateDecision.Hidden })
        vm.refreshMic()
        assertEquals(false, vm.await { true }.micShown)
        speech.choice = app.pennypulse.domain.voice.EngineChoice.Use(app.pennypulse.domain.voice.SpeechEngine.ANDROID_ON_DEVICE)
        vm.refreshMic()
        assertEquals(true, vm.await { it.micShown }.micShown)
    }

    @Test fun noEngineOpensTheVoiceModelScreenAndSendsNothing() = runBlocking<Unit> {
        val vm = voiceModel(Speech(spoken, app.pennypulse.domain.voice.EngineChoice.NotAvailable))
        vm.startVoice()
        assertEquals(ChatEffect.OpenVoiceModel, withTimeout(10_000) { vm.effectFlow.first() })
        assertEquals(0, vm.state.value.items.size)
    }

    @Test fun cancelSendsNothing() = runBlocking<Unit> {
        val speech = Speech(emptyList(), app.pennypulse.domain.voice.EngineChoice.Use(app.pennypulse.domain.voice.SpeechEngine.WHISPER_LOCAL))
        val vm = voiceModel(speech)
        vm.startVoice()
        vm.cancelVoice()
        assertEquals(0, vm.state.value.items.size)
        assertEquals(1, speech.stops)
    }

    @Test fun aPermissionAskedFirstThenGrantedListensAndSends() = runBlocking<Unit> {
        understand = { p -> listOf(Segment(0..p.words.lastIndex, Intent.OUT_OF_SCOPE, SegmentFields.OutOfScope(OutOfScopeKind.MOVE_MONEY))) }
        val speech = Speech(spoken, app.pennypulse.domain.voice.EngineChoice.AskPermission(app.pennypulse.domain.voice.SpeechEngine.WHISPER_LOCAL))
        val vm = voiceModel(speech)
        vm.startVoice()
        assertTrue(vm.await { it.voice is app.pennypulse.domain.voice.SpeechUi.NeedsPermission }.items.isEmpty())
        speech.choice = app.pennypulse.domain.voice.EngineChoice.Use(app.pennypulse.domain.voice.SpeechEngine.WHISPER_LOCAL)
        vm.voicePermission(granted = true, forever = false)
        assertEquals("lunch 300", assertIs<ChatItem.User>(vm.thread(2)[0]).text)
    }

    @Test fun aRefusedPermissionSendsNothingAndSaysSo() = runBlocking<Unit> {
        val speech = Speech(spoken, app.pennypulse.domain.voice.EngineChoice.AskPermission(app.pennypulse.domain.voice.SpeechEngine.WHISPER_LOCAL))
        val vm = voiceModel(speech)
        vm.startVoice()
        vm.voicePermission(granted = false, forever = true)
        assertEquals(
            app.pennypulse.domain.voice.SpeechUi.PermissionDenied(true),
            vm.await {
                it.voice is app.pennypulse.domain.voice.SpeechUi.PermissionDenied
            }.voice,
        )
        assertTrue(vm.state.value.items.isEmpty())
    }
}
