package app.pennypulse.feature.budget

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.database.PennyDatabase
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

    @After fun close() {
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun BudgetViewModel.await(what: (BudgetUiState) -> Boolean) = withTimeout(10_000) { state.first(what) }

    /** P7 §0.4.4: an empty or zero limit shows "Enter a limit above ₹0" and writes nothing. */
    @Test fun aZeroLimitIsRefusedAndNothingIsWritten() = runBlocking<Unit> {
        val vm = BudgetViewModel(BudgetRepository(db, clock, ids), SavedStateHandle())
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
        val vm = BudgetViewModel(BudgetRepository(db, clock, ids), SavedStateHandle())
        val current = vm.await { it.board != null }.board!!
        vm.next()
        val upcoming = vm.await { it.board?.periodId != current.periodId && it.board?.canCopyPrevious == true }.board!!
        vm.copyFromPrevious()
        val after = vm.await { it.board?.copiedFromPrevious == true }.board!!
        assertEquals(upcoming.periodId, after.periodId)
        assertEquals(db.budgetLimitDao().forPeriod(current.periodId).size, db.budgetLimitDao().forPeriod(upcoming.periodId).size)
    }
}
