package app.pennypulse.feature.records

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.RecordsRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.RecordFilter
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.budget.filtered
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.review.ReviewReason
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RecordsViewModelTest {
    private lateinit var db: PennyDatabase
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock: Clock = Clock.fixed(LocalDate.parse("2026-08-11").atTime(LocalTime.of(18, 10)).atZone(zone).toInstant(), zone)
    private val ids = IdGenerator { UUID.randomUUID().toString() }

    @Before fun open() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        runBlocking {
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
        }
    }

    /** Every model made by [model], so [close] can stop them. */
    private val models = mutableListOf<RecordsViewModel>()

    @After fun close() {
        stopModels()
        Dispatchers.resetMain()
        db.close()
    }

    /**
     * Waits for the models' work to end while Main is still the test dispatcher. A new model writes straight away
     * ([RecordsViewModel.refresh]) holding the database lock every test in this process shares. Left running past [resetMain], that
     * write resumes on Android's main looper, which here is the test thread: the next test's first write then blocks it for good.
     */
    private fun stopModels() = runBlocking {
        withTimeout(10_000) { models.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        models.clear()
    }

    private val transactions get() = TransactionRepository(db, clock, ids)

    private fun model(saved: SavedStateHandle = SavedStateHandle()) = RecordsViewModel(
        BudgetRepository(db, clock, ids),
        RecordsRepository(db, clock),
        RoomReviewMarks(db, clock),
        ActionExecutor(SetActionCatalog(setOf(DeleteTransactionAction(transactions))), PolicyEngine { GateDecision.Allowed }, NoReviewSink),
        clock,
        saved,
    ).also(models::add)

    private suspend fun RecordsViewModel.await(what: (RecordsUiState) -> Boolean) = withTimeout(10_000) { state.first(what) }
    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id
    private suspend fun log(id: String, key: String, amount: Long) =
        transactions.save(TransactionDraft(id, AddMode.EXPENSE, Money(amount), categoryId = cat(key)))

    @Test fun theCurrentPeriodLoadsWithItsRowsAndTheSummary() = runBlocking<Unit> {
        log("a", "food", 19_000)
        log("b", "groceries", 45_000)
        val vm = model()
        val s = vm.await { it.data?.model?.summary?.transactionCount == 2 }
        assertEquals(Money(64_000), s.data!!.model.summary.expense)
        assertEquals("Today · Tue 11 Aug", s.data!!.model.days.single().label)
    }

    /** P17 part F: a chat evidence chip lists only its entries; any other chip, or moving period, shows everything again. */
    @Test fun anEvidenceChipListsOnlyItsEntriesUntilAnotherChipIsTapped() = runBlocking<Unit> {
        log("a", "food", 19_000)
        log("b", "groceries", 45_000)
        val saved = SavedStateHandle()
        val vm = model(saved)
        vm.await { it.data?.model?.summary?.transactionCount == 2 }
        vm.showEvidence(null, setOf("a"))
        assertEquals(setOf("a"), vm.await { it.evidence.isNotEmpty() }.evidence)
        assertEquals(setOf("a"), model(saved).await { it.evidence.isNotEmpty() }.evidence, "kept across process death")
        vm.setFilter(RecordFilter.ALL)
        assertEquals(emptySet(), vm.await { it.evidence.isEmpty() }.evidence)
        assertEquals(2, vm.state.value.data?.model?.summary?.transactionCount, "the period itself never changes")
    }

    /** P7 §0.2.1: Edit closes the sheet and hands the row to the logger; the sheet itself edits nothing. */
    @Test fun editClosesTheSheetAndHandsTheRowToTheLogger() = runBlocking<Unit> {
        log("a", "food", 19_000)
        val vm = model()
        vm.await { it.data?.model?.days?.isNotEmpty() == true }
        vm.open("a")
        vm.await { it.selected != null }
        assertEquals("a", vm.startEdit())
        assertNull(vm.await { it.selected == null }.selected)
        assertEquals(1, db.txnDao().get("a")!!.version)
    }

    /** P7 §0.1.4: No closes only the dialog and leaves the row; Yes soft-deletes it and closes the sheet. */
    @Test fun deleteConfirmNoLeavesTheTransactionAndYesSoftDeletesIt() = runBlocking<Unit> {
        log("a", "food", 19_000)
        val vm = model()
        vm.await { it.data?.model?.days?.isNotEmpty() == true }
        vm.open("a")
        vm.await { it.selected != null }
        vm.askDelete()
        assertTrue(vm.await { it.confirmDelete }.confirmDelete)
        vm.keep()
        val kept = vm.await { !it.confirmDelete }
        assertNotNull(kept.selected) // the sheet stays open under the dialog
        assertNull(db.txnDao().get("a")!!.deletedAt)
        vm.askDelete()
        vm.delete()
        val s = vm.await { it.data?.model?.isEmpty == true }
        assertNull(s.selected)
        assertNotNull(db.txnDao().get("a")!!.deletedAt)
    }

    /** P8 part A: the chip survives moving between periods and process death (it lives in SavedStateHandle). */
    @Test fun theFilterIsKeptAcrossPeriodsAndProcessDeath() = runBlocking<Unit> {
        val saved = SavedStateHandle()
        val vm = model(saved)
        val first = vm.await { it.data != null }.data!!
        vm.setFilter(RecordFilter.INCOME)
        vm.next()
        assertEquals(RecordFilter.INCOME, vm.await { it.data?.periodId != first.periodId }.filter)
        val restored = model(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
        assertEquals(RecordFilter.INCOME, restored.await { it.data != null }.filter)
    }

    @Test fun previousAndNextRespectTheCapOfOnePeriodAhead() = runBlocking<Unit> {
        val vm = model()
        val first = vm.await { it.data != null }.data!!
        assertTrue(first.hasNext)
        assertEquals(false, first.hasPrevious)
        vm.next()
        val ahead = vm.await { it.data?.periodId != first.periodId }.data!!
        assertEquals(false, ahead.hasNext)
        assertTrue(ahead.hasPrevious)
        vm.next() // refused: still one period ahead, never two
        assertEquals(2, db.budgetPeriodDao().all().size)
    }

    /** Step 5 (LLD 07 §6): a marked row counts under To review until the user edits and saves it. */
    @Test fun aMarkedRowShowsUnderToReviewUntilItIsEdited() = runBlocking<Unit> {
        log("a", "food", 19_000)
        log("b", "food", 5_000)
        RoomReviewMarks(db, clock).mark("a", ReviewReason.CATEGORY_GUESSED)
        val vm = model()
        vm.setFilter(RecordFilter.TO_REVIEW)
        val s = vm.await { it.toReview.isNotEmpty() && it.data != null }
        assertEquals(mapOf("a" to ReviewReason.CATEGORY_GUESSED), s.toReview)
        assertEquals(listOf("a"), s.data!!.model.filtered(s.filter, s.toReview.keys).days.flatMap { d -> d.rows.map { it.txn.id } })
        transactions.edit("a", TxnEdit(Money(19_000), cat("food"), LocalDate.parse("2026-08-11"), null, null))
        assertTrue(vm.await { it.toReview.isEmpty() }.toReview.isEmpty())
    }
}
