package app.pennypulse.feature.speak

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomIconCatalogRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.review.RoomAtomicWrites
import app.pennypulse.core.data.review.RoomLearnedPreferences
import app.pennypulse.core.data.review.RoomProposalStore
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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

/** The voice result form against the real review service, actions and Room (LLD 07). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewViewModelTest {
    private lateinit var db: PennyDatabase
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock: Clock = Clock.fixed(LocalDate.parse("2026-08-11").atTime(LocalTime.of(18, 10)).atZone(zone).toInstant(), zone)
    private val ids = IdGenerator { UUID.randomUUID().toString() }
    private lateinit var intake: ProposalIntake
    private lateinit var service: ProposalService

    @Before fun open() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        runBlocking {
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
        }
        val store = RoomProposalStore(db, clock)
        val validator = ProposalValidator(RoomReviewFacts(db), { _, _, _ -> false }, clock)
        intake = ProposalIntake(store, validator, ids, clock)
        val txns = TransactionRepository(db, clock, ids)
        val categories = RoomCategoryRepository(db, clock, ids)
        val executor = ActionExecutor(
            SetActionCatalog(setOf(LogTransactionAction(txns), DeleteTransactionAction(txns), CreateCategoryAction(categories))),
            PolicyEngine { GateDecision.Allowed },
            intake,
        )
        service = ProposalService(
            store,
            validator,
            executor,
            RoomAtomicWrites(db),
            RoomReviewMarks(db, clock),
            RoomLearnedPreferences(db, clock, ids),
            RoomIconCatalogRepository(db, 1),
        )
    }

    @After fun close() {
        Dispatchers.resetMain()
        db.close()
    }

    private fun model() = ReviewViewModel(service, RoomCategoryRepository(db, clock, ids), AccountRepository(db, clock, ids))

    private suspend fun food() = db.categoryDao().allLive().first { it.templateKey == "food" }.id

    private fun row(amount: Long?, category: String?) = ProposedEntry(
        UUID.randomUUID().toString(),
        AddMode.EXPENSE,
        amount?.let(::Money),
        category,
        null,
        null,
        null,
    )

    private suspend fun ReviewViewModel.await(what: (ReviewUiState) -> Boolean) = withTimeout(10_000) { state.first(what) }

    @Test fun oneSpokenEntryOpensTheLoggerInsteadAndLeavesNoBatch() = runBlocking<Unit> {
        val vm = model()
        val effects = mutableListOf<ReviewEffect>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { vm.effectFlow.collect { effects += it } }
        val entry = row(45_000, food())
        intake.propose(ProposalOrigin.VOICE, "lunch 450", listOf(entry))
        withTimeout(10_000) { while (effects.isEmpty()) kotlinx.coroutines.yield() }
        job.cancel()
        assertEquals(entry.id, (effects.single() as ReviewEffect.OpenLogger).entry.id)
        withTimeout(10_000) { while (service.observeOpen().first().isNotEmpty()) kotlinx.coroutines.yield() }
        assertNull(vm.state.value.batchId)
    }

    @Test fun severalEntriesShowAsTheFormWithTheTranscriptTheTotalAndWhatCanBeSaved() = runBlocking<Unit> {
        val vm = model()
        intake.propose(ProposalOrigin.VOICE, "lunch 450 and a gift", listOf(row(45_000, food()), row(null, food())))
        val s = vm.await { it.open }
        assertEquals("lunch 450 and a gift", s.transcript)
        assertEquals(2, s.rows.size)
        assertEquals(Money(45_000), s.total)
        assertEquals(1, s.saveCount)
        assertEquals("450", s.rows.first().amountText)
    }

    @Test fun aTypedAmountIsSavedAndTheFormClosesWithASavedEffect() = runBlocking<Unit> {
        val vm = model()
        val effects = mutableListOf<ReviewEffect>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { vm.effectFlow.collect { effects += it } }
        intake.propose(ProposalOrigin.VOICE, null, listOf(row(45_000, food()), row(12_000, food())))
        val s = vm.await { it.open }
        vm.setAmount(s.rows.first().id, "300")
        vm.await { it.total == Money(42_000) }
        vm.save()
        withTimeout(10_000) { while (effects.isEmpty()) kotlinx.coroutines.yield() }
        job.cancel()
        val saved = assertIs<ReviewEffect.Saved>(effects.single()).batch
        assertEquals(2 to Money(42_000), saved.count to saved.total)
        assertEquals(listOf(30_000L, 12_000L).sorted(), db.txnDao().livePeriod(db.budgetPeriodDao().all().last().id).map { it.amountMinor }.sorted())
        assertTrue(vm.await { !it.open }.rows.isEmpty())
    }

    @Test fun discardSavesNothing() = runBlocking<Unit> {
        val vm = model()
        intake.propose(ProposalOrigin.VOICE, null, listOf(row(45_000, food()), row(12_000, food())))
        vm.await { it.open }
        vm.discard()
        vm.await { !it.open }
        assertEquals(0, db.txnDao().count())
    }

    @Test fun pickingACategoryFillsAnEmptyRow() = runBlocking<Unit> {
        val vm = model()
        intake.propose(ProposalOrigin.VOICE, null, listOf(row(45_000, null), row(12_000, food())))
        val s = vm.await { it.open }
        assertEquals(1, s.saveCount)
        vm.openCategory(s.rows.first().id)
        vm.pickCategory(food())
        assertEquals(2, vm.await { it.saveCount == 2 }.saveCount)
    }
}
