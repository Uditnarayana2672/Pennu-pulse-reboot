package app.pennypulse.feature.budget

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.budget.CopyBudgetsFromLastMonthAction
import app.pennypulse.core.actions.budget.RemoveLimitAction
import app.pennypulse.core.actions.budget.SetBudgetAction
import app.pennypulse.core.actions.budget.SetIncomeSplitAction
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.debt.DebtLimitSync
import app.pennypulse.core.data.debt.RoomDebtStore
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.CLOSED_PERIOD
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyError
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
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
class BudgetViewModelTest {
    private lateinit var db: PennyDatabase
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock: Clock = Clock.fixed(LocalDate.parse("2026-08-11").atTime(LocalTime.NOON).atZone(zone).toInstant(), zone)
    private val ids = IdGenerator { UUID.randomUUID().toString() }

    @Before fun open() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        runBlocking {
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
        }
    }

    /** Every model made by [viewModel], so [close] can stop them. */
    private val models = mutableListOf<BudgetViewModel>()

    @After fun close() {
        stopModels()
        Dispatchers.resetMain()
        db.close()
    }

    /**
     * Waits for the models' work to end while Main is still the test dispatcher. A new model writes straight away
     * ([BudgetViewModel.refresh]) holding the database lock every test in this process shares. Left running past [resetMain], that
     * write resumes on Android's main looper, which here is the test thread: the next test's first write then blocks it for good.
     */
    private fun stopModels() = runBlocking {
        withTimeout(10_000) { models.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        models.clear()
    }

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()): BudgetViewModel {
        val repo = BudgetRepository(db, clock, ids)
        val writes = setOf(SetBudgetAction(repo), RemoveLimitAction(repo), CopyBudgetsFromLastMonthAction(repo), SetIncomeSplitAction(repo))
        val executor = ActionExecutor(SetActionCatalog(writes), PolicyEngine { GateDecision.Allowed }, NoReviewSink)
        val debts = RoomDebtStore(db, clock, DebtLimitSync(db, clock, ids))
        return BudgetViewModel(repo, repo, executor, saved, debts, RoomCategoryRepository(db, clock, ids), clock).also(models::add)
    }

    private suspend fun BudgetViewModel.await(what: (BudgetUiState) -> Boolean) = withTimeout(10_000) { state.first(what) }

    /** P7 §0.4.4: an empty or zero limit shows "Enter a limit above ₹0" and writes nothing. */
    @Test fun aZeroLimitIsRefusedAndNothingIsWritten() = runBlocking<Unit> {
        val vm = viewModel()
        val board = vm.await { it.board != null }.board!!
        val food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        val before = db.budgetLimitDao().find(board.periodId, food)!!.limitMinor
        vm.openLimit(food)
        vm.await { it.limit != null }
        vm.setLimitAmount("0")
        vm.saveLimit()
        assertTrue(vm.await { it.limit?.error == true }.limit!!.error)
        assertEquals(before, db.budgetLimitDao().find(board.periodId, food)!!.limitMinor)
    }

    /** P7 §0.5.2: "Set budget from last month" from the page fills the upcoming period. */
    @Test fun copyingFromThePageFillsTheUpcomingPeriod() = runBlocking<Unit> {
        val vm = viewModel()
        val current = vm.await { it.board != null }.board!!
        vm.next()
        val upcoming = vm.await { it.board?.periodId != current.periodId && it.board?.canCopyPrevious == true }.board!!
        vm.copyFromPrevious()
        val after = vm.await { it.board?.copiedFromPrevious == true }.board!!
        assertEquals(upcoming.periodId, after.periodId)
        assertEquals(db.budgetLimitDao().forPeriod(current.periodId).size, db.budgetLimitDao().forPeriod(upcoming.periodId).size)
    }

    /** A limit saved through the executor lands in this period only, and the sheet closes with the saved toast. */
    @Test fun savingALimitWritesItThroughTheAction() = runBlocking<Unit> {
        val vm = viewModel()
        val board = vm.await { it.board != null }.board!!
        val food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        vm.openLimit(food)
        vm.await { it.limit != null }
        vm.setLimitAmount("4200")
        vm.saveLimit()
        assertNull(vm.await { it.limit == null }.limit)
        assertEquals(420_000L, db.budgetLimitDao().find(board.periodId, food)!!.limitMinor)
        assertEquals(BudgetEffect.LimitSaved("Food", Money(420_000)), withTimeout(10_000) { vm.effectFlow.first() })
    }

    /** A write to a closed period is refused as `Conflict(closed_period)`, the sheet closes and nothing changes (as before P8). */
    @Test fun aClosedPeriodRefusesTheWriteAndClosesTheSheet() = runBlocking<Unit> {
        val current = db.budgetPeriodDao().all().single()
        db.budgetPeriodDao().insert(current.copy(id = "closed", startsOn = "2026-06-28", endsOn = "2026-07-27", carriedFromBudgetPeriodId = null))
        val vm = viewModel()
        vm.await { it.board?.periodId == current.id }
        vm.previous()
        val closed = vm.await { it.board?.closed == true }.board!!
        val food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        vm.openLimit(food)
        vm.await { it.limit != null }
        vm.setLimitAmount("4200")
        vm.saveLimit()
        assertNull(vm.await { it.limit == null }.limit)
        assertEquals(BudgetEffect.Failed(PennyError.Conflict(CLOSED_PERIOD)), withTimeout(10_000) { vm.effectFlow.first() })
        assertEquals("closed", closed.periodId)
        assertNull(db.budgetLimitDao().find(closed.periodId, food))
    }
}
