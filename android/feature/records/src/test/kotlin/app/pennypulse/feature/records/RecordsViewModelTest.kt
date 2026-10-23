package app.pennypulse.feature.records

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.RecordsRepository
import app.pennypulse.core.data.budget.TransactionDraft
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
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

    @After fun close() {
        Dispatchers.resetMain()
        db.close()
    }

    private val transactions get() = TransactionRepository(db, clock, ids)

    private fun model() = RecordsViewModel(
        BudgetRepository(db, clock, ids),
        RecordsRepository(db, clock),
        transactions,
        RoomCategoryRepository(db, clock, ids),
        AccountRepository(db, clock, ids),
        clock,
        SavedStateHandle(),
    )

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

    @Test fun editSavesThroughTheRepositoryAndTheRowRecomputes() = runBlocking<Unit> {
        log("a", "food", 19_000)
        val vm = model()
        vm.await { it.data?.model?.days?.isNotEmpty() == true }
        vm.open("a")
        vm.await { it.selected != null }
        vm.startEdit()
        vm.setAmount("250.5")
        vm.setNote("with Asha")
        vm.saveEdit()
        val s = vm.await { it.selected?.txn?.amount == Money(25_050) }
        assertEquals("with Asha", s.selected!!.txn.note)
        assertNull(s.edit)
        assertEquals(2, db.txnDao().get("a")!!.version)
    }

    @Test fun anEmptyAmountKeepsTheFormOpenWithAnError() = runBlocking<Unit> {
        log("a", "food", 19_000)
        val vm = model()
        vm.await { it.data?.model?.days?.isNotEmpty() == true }
        vm.open("a")
        vm.await { it.selected != null }
        vm.startEdit()
        vm.setAmount("")
        vm.saveEdit()
        val s = vm.await { it.edit?.amountError == true }
        assertEquals(19_000L, db.txnDao().get("a")!!.amountMinor)
        assertNotNull(s.edit)
    }

    @Test fun deleteAsksFirstThenSoftDeletesAndTheRowDisappears() = runBlocking<Unit> {
        log("a", "food", 19_000)
        val vm = model()
        vm.await { it.data?.model?.days?.isNotEmpty() == true }
        vm.open("a")
        vm.await { it.selected != null }
        vm.askDelete()
        assertTrue(vm.await { it.confirmDelete }.confirmDelete)
        vm.keep()
        assertEquals(false, vm.await { !it.confirmDelete }.confirmDelete)
        vm.askDelete()
        vm.delete()
        val s = vm.await { it.data?.model?.isEmpty == true }
        assertNull(s.selected)
        assertNotNull(db.txnDao().get("a")!!.deletedAt)
    }

    @Test fun duplicateFilesACopyDatedTodayAndClosesTheSheet() = runBlocking<Unit> {
        log("a", "food", 19_000)
        val vm = model()
        vm.await { it.data?.model?.days?.isNotEmpty() == true }
        vm.open("a")
        vm.await { it.selected != null }
        vm.duplicate()
        val s = vm.await { it.data?.model?.summary?.transactionCount == 2 && it.selected == null }
        assertEquals(2, s.data!!.model.summary.transactionCount)
        assertEquals(2, db.txnDao().count())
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
}
