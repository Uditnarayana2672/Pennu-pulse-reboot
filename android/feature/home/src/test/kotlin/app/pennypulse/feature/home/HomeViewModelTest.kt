package app.pennypulse.feature.home

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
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
import app.pennypulse.core.data.review.RoomAtomicWrites
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.localmodel.NoteEntry
import app.pennypulse.domain.localmodel.NoteGap
import app.pennypulse.domain.localmodel.NoteLeftover
import app.pennypulse.domain.localmodel.NoteRead
import app.pennypulse.domain.localmodel.TextModelController
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ReviewReason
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

/** The note box from the tick to "Logged today", over the real database, with no model on the phone. */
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

    /** "words amount" on every line; "zorblat" is a word only the cloud knows, and the cloud waits for its notice. */
    private fun read(text: String): PennyResult<NoteRead> {
        reads += text
        val (cloud, phone) = text.lines().filter { it.isNotBlank() }.partition { "zorblat" in it && !seen.value }
        return PennyResult.Ok(
            NoteRead(
                phone.map {
                    NoteEntry(it, AddMode.EXPENSE, Money(it.substringAfterLast(' ').toLong() * 100), food, account, today, it.substringBeforeLast(' '))
                },
                cloud.map { NoteLeftover(it, NoteGap.CATEGORY) },
                if (cloud.isEmpty()) NoteCloudStop.NONE else NoteCloudStop.NOTICE,
            ),
        )
    }

    @Before fun open() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        runBlocking {
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
            food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
            AccountRepository(db, clock, ids).saveAccount(AccountDraft(null, "HDFC", "tabler:wallet", "bank", 0))
            account = db.accountDao().allLive().first().id
        }
        val transactions = TransactionRepository(db, clock, ids)
        val marks = RoomReviewMarks(db, clock)
        val actions = setOf(
            LogTransactionAction(transactions, SaveReview(RoomReviewFacts(db), marks, RoomAtomicWrites(db), clock)),
            EditTransactionAction(transactions),
            DeleteTransactionAction(transactions),
        )
        vm = HomeViewModel(
            HomeRepository(db, clock), BudgetRepository(db, clock, ids), StreakService(db, clock, ids), RecordsRepository(db, clock),
            RoomCategoryRepository(db, clock, ids), AccountRepository(db, clock, ids), transactions,
            ActionExecutor(SetActionCatalog(actions), PolicyEngine { GateDecision.Allowed }, NoReviewSink),
            NoText, NoVoice, ::read, NoSpeech, { EngineChoice.NotAvailable }, marks, consent, clock, SavedStateHandle(),
        )
    }

    @After fun close() {
        runBlocking { withTimeout(10_000) { vm.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun await(what: (HomeUiState) -> Boolean) = withTimeout(10_000) { vm.state.first(what) }

    private suspend fun tick(text: String): HomeEffect.Logged {
        vm.setNote(text)
        vm.submit()
        return withTimeout(10_000) { vm.effectFlow.first() } as HomeEffect.Logged
    }

    @Test fun theDescriptionIsWhatWasTypedAndCanBeChanged() = runBlocking<Unit> {
        tick("Noodles 125")
        val row = await { it.today.size == 1 }.today.single()
        assertEquals("Noodles", row.description)
        assertEquals(Money(12_500), row.amount)
        vm.setDescription(row.id, "Noodles with egg")
        assertEquals("Noodles with egg", await { it.today.single().note != "Noodles" }.today.single().description)
    }

    @Test fun theSameEntryAgainIsSavedAndFlaggedUntilItIsEdited() = runBlocking<Unit> {
        assertEquals(0, tick("Noodles 125").similar)
        assertEquals(1, tick("Noodles 125").similar)
        val rows = await { s -> s.today.size == 2 && s.today.any { it.review != null } }.today
        val again = rows.single { it.review == ReviewReason.POSSIBLE_DUPLICATE }
        vm.setAmount(again.id, Money(9_000))
        await { s -> s.today.any { it.amount == Money(9_000) } && s.today.none { it.review != null } }
    }

    @Test fun twoOfTheSameInOneNoteFlagTheSecond() = runBlocking<Unit> {
        assertEquals(1, tick("Chai 20\nChai 20").similar)
    }

    @Test fun aLineForTheCloudWaitsForTheNoticeThenGoesOn() = runBlocking<Unit> {
        val first = tick("Noodles 125\nzorblat 40")
        assertEquals(1 to 1, first.count to first.leftover)
        val waiting = await { it.note.notice != null }.note
        assertEquals("zorblat 40", waiting.text)
        vm.acceptNotice()
        await { it.today.size == 2 && it.note.text.isEmpty() }
        assertEquals("zorblat 40", reads.last())
    }

    @Test fun undoTakesTheEntryBackIntoTheNote() = runBlocking<Unit> {
        val done = tick("Noodles 125")
        await { it.today.size == 1 }
        vm.undo(done.ids, done.lines)
        assertEquals("Noodles 125", await { it.today.isEmpty() && it.note.text.isNotEmpty() }.note.text)
        assertNotNull(vm.state.value.data)
    }
}
