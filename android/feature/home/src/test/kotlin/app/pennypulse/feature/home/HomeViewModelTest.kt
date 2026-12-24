package app.pennypulse.feature.home

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.note.NoteAnswer
import app.pennypulse.core.actions.note.SyncDayNote
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.records.SaveReview
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.HomeRepository
import app.pennypulse.core.data.budget.RecordsRepository
import app.pennypulse.core.data.budget.StreakService
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.note.RoomDayNotes
import app.pennypulse.core.data.review.RoomAtomicWrites
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.EntryOrigin
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.localmodel.NoteEntry
import app.pennypulse.domain.localmodel.NoteGap
import app.pennypulse.domain.localmodel.NoteLeftover
import app.pennypulse.domain.localmodel.NoteOpen
import app.pennypulse.domain.localmodel.NoteRead
import app.pennypulse.domain.localmodel.TextModelController
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.note.NoteQuestionKind
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelController
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceModelView
import app.pennypulse.domain.voice.VoiceRestoreResult
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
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

/** The day's note from typing to Records, over the real database, with a reader that understands "words amount". */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    private lateinit var db: PennyDatabase
    private lateinit var vm: HomeViewModel
    private lateinit var food: String
    private lateinit var account: String
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.parse("2026-08-11")
    private val clock: Clock = Clock.fixed(today.atTime(LocalTime.of(18, 10)).atZone(zone).toInstant(), zone)
    private val ids = IdGenerator { UUID.randomUUID().toString() }
    private val main = UnconfinedTestDispatcher()
    private val seen = MutableStateFlow(false)
    private val reads = mutableListOf<String>()

    private object NoText : TextModelController {
        override val availability = flowOf<ModelAvailability>(ModelAvailability.NotOffered)
        override fun download(mobileData: Boolean) = Unit
        override fun pause() = Unit
        override suspend fun remove() = Unit
    }

    private object NoVoice : VoiceModelController {
        override val view = flowOf(VoiceModelView(VoiceModelOffer.HIDDEN, VoiceInstallState.NOT_INSTALLED))
        override fun download() = Unit
        override fun pause() = Unit
        override suspend fun cancel() = Unit
        override suspend fun remove() = Unit
        override suspend fun restore() = VoiceRestoreResult.NOT_NOW
    }

    private object NoSpeech : SpeechInput {
        override suspend fun availability(language: String?) = SpeechAvailability.MODEL_NOT_INSTALLED
        override fun listen(config: ListenConfig): Flow<SpeechEvent> = emptyFlow()
        override fun stop() = Unit
    }

    private val consent = object : CloudConsent {
        override val noticeSeen = seen
        override val questionLog = flowOf(true)
        override suspend fun accept(questionLog: Boolean) {
            seen.value = true
        }

        override suspend fun setQuestionLog(on: Boolean) = Unit
    }

    /** "words amount" on every line; a line with no amount asks for it, and "zorblat" waits for the cloud's notice. */
    private fun read(text: String, day: LocalDate?): PennyResult<NoteRead> {
        reads += text
        val (cloud, phone) = text.lines().filter { it.isNotBlank() }.partition { "zorblat" in it && !seen.value }
        val (priced, unpriced) = phone.partition { it.substringAfterLast(' ').toLongOrNull() != null }
        return PennyResult.Ok(
            NoteRead(
                priced.map {
                    val amount = Money(it.substringAfterLast(' ').toLong() * 100)
                    NoteEntry(it, AddMode.EXPENSE, amount, food, account, day ?: today, it.substringBeforeLast(' '))
                },
                cloud.map { NoteLeftover(it, NoteGap.CATEGORY) },
                if (cloud.isEmpty()) NoteCloudStop.NONE else NoteCloudStop.NOTICE,
                open = unpriced.map { NoteOpen(it, NoteGap.AMOUNT, it, AddMode.EXPENSE) } +
                    cloud.map { NoteOpen(it, NoteGap.CATEGORY, it.substringBeforeLast(' '), AddMode.EXPENSE) },
            ),
        )
    }

    @Before fun open() {
        Dispatchers.setMain(main)
        db = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        runBlocking {
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
            food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
            AccountRepository(db, clock, ids).saveAccount(AccountDraft(null, "HDFC", "tabler:wallet", "bank", 0))
            account = db.accountDao().allLive().first().id
        }
        vm = viewModel(clock)
    }

    private fun viewModel(clock: Clock): HomeViewModel {
        val transactions = TransactionRepository(db, clock, ids)
        val marks = RoomReviewMarks(db, clock)
        val writes = RoomAtomicWrites(db)
        val executor = ActionExecutor(
            SetActionCatalog(
                setOf(
                    LogTransactionAction(transactions, SaveReview(RoomReviewFacts(db), marks, writes, clock)),
                    EditTransactionAction(transactions),
                    DeleteTransactionAction(transactions),
                ),
            ),
            PolicyEngine { GateDecision.Allowed },
            NoReviewSink,
        )
        val notes = RoomDayNotes(db, clock)
        val sync = SyncDayNote(notes, ::read, executor, transactions, { _, _, _ -> false }, writes, clock) { ids.newId() }
        return HomeViewModel(
            HomeRepository(db, clock), BudgetRepository(db, clock, ids), StreakService(db, clock, ids), RecordsRepository(db, clock),
            RoomCategoryRepository(db, clock, ids), AccountRepository(db, clock, ids), transactions, executor,
            NoText, NoVoice, notes, sync, { true }, NoSpeech, { EngineChoice.NotAvailable }, marks, consent, clock, SavedStateHandle(),
        )
    }

    @After fun close() {
        runBlocking { withTimeout(10_000) { vm.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun await(what: (HomeUiState) -> Boolean) = withTimeout(10_000) { vm.state.first(what) }

    /** Type the note and stop: three seconds later it is read. */
    private suspend fun type(text: String) {
        vm.note.setText(text)
        await { it.note.text == text }
        main.scheduler.advanceTimeBy(PAUSE + 1)
        main.scheduler.runCurrent()
    }

    private suspend fun entries(count: Int) = await { it.today.size == count && it.note.logged == count && !it.note.busy }.today

    @Test fun whatIsTypedIsSavedAtOnceAndLoggedAfterThePause() = runBlocking<Unit> {
        vm.note.setText("Noodles 125")
        assertEquals(0, await { it.note.text == "Noodles 125" }.today.size)
        main.scheduler.advanceTimeBy(PAUSE - 1)
        assertEquals(emptyList(), reads)
        main.scheduler.advanceTimeBy(2)
        val row = entries(1).single()
        assertEquals("Noodles", row.description)
        assertEquals(EntryOrigin.NOTE, row.origin)
        vm.setDescription(row.id, "Noodles with egg")
        assertEquals("Noodles with egg", await { it.today.single().note != "Noodles" }.today.single().description)
    }

    @Test fun changingALineCorrectsTheSameEntry() = runBlocking<Unit> {
        type("Noodles 125")
        val first = entries(1).single()
        type("Noodles 150")
        val after = await { it.today.singleOrNull()?.amount == Money(15_000) }.today.single()
        assertEquals(first.id, after.id)
    }

    @Test fun anErasedLineTakesItsEntryAndUndoBringsItBack() = runBlocking<Unit> {
        type("Noodles 125\nChai 20")
        entries(2)
        type("Chai 20")
        val erased = withTimeout(10_000) { vm.effectFlow.first() } as HomeEffect.Erased
        assertEquals(listOf("Noodles 125"), erased.lines)
        entries(1)
        vm.note.restore(erased.day, erased.lines)
        assertEquals("Chai 20\nNoodles 125", await { it.today.size == 2 }.note.text)
    }

    @Test fun aMissingAmountIsAskedForAndTheAnswerLogsIt() = runBlocking<Unit> {
        type("maggie\n")
        val question = await { it.note.open != null }.note.open!!
        assertEquals(NoteQuestionKind.AMOUNT, question.question.kind)
        vm.note.answer(question, NoteAnswer.Amount(Money(3_000)))
        assertEquals(Money(3_000), await { it.today.size == 1 && it.note.questions.isEmpty() }.today.single().amount)
    }

    @Test fun aLineForTheCloudWaitsForTheNoticeThenGoesOn() = runBlocking<Unit> {
        type("Noodles 125\nzorblat 40")
        await { it.note.notice != null && it.today.size == 1 }
        vm.note.acceptNotice()
        await { it.today.size == 2 && it.note.questions.isEmpty() }
    }

    @Test fun anOlderDaysNoteCanBeOpenedAndChanged() = runBlocking<Unit> {
        val yesterday = today.minusDays(1)
        await { it.note.day == today }
        vm.note.show(yesterday)
        await { it.note.day == yesterday && it.note.text.isEmpty() }
        type("Chai 20")
        await { it.note.logged == 1 }
        val id = RoomDayNotes(db, clock).get(yesterday).lines.single().records.single().txnId
        assertEquals(yesterday, TransactionRepository(db, clock, ids).prefill(id)?.date)
    }

    @Test fun afterTheReminderTimeTheDaysEntriesAreShownToConfirm() = runBlocking<Unit> {
        type("Noodles 125")
        entries(1)
        vm.viewModelScope.coroutineContext.job.cancelAndJoin()
        vm = viewModel(Clock.fixed(today.atTime(LocalTime.of(21, 30)).atZone(zone).toInstant(), zone))
        val review = await { it.review != null }.review!!
        assertEquals(today, review.day)
        vm.confirmReview(review)
        await { it.review == null }
        withTimeout(10_000) { RoomDayNotes(db, clock).observe(today).first { it.reviewed } }
        assertNotNull(vm.state.value.data)
    }

    private companion object {
        const val PAUSE = 3_000L
    }
}
