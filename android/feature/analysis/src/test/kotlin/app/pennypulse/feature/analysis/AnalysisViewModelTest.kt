package app.pennypulse.feature.analysis

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.behaviour.BehaviourLoader
import app.pennypulse.core.actions.behaviour.ProfileCache
import app.pennypulse.core.actions.behaviour.SpendForecastAction
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.analysis.AnalysisRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.LedgerRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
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

/** Analysis over the real database: the forecast and the race come with the running period, follow new entries, and leave with it. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AnalysisViewModelTest {
    private lateinit var db: PennyDatabase
    private lateinit var vm: AnalysisViewModel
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
        val budget = BudgetRepository(db, clock, ids)
        var revision = 0L
        val loader = BehaviourLoader(
            LedgerRepository(db, zone),
            budget,
            budget,
            RoomCategoryRepository(db, clock, ids),
            { BehaviourRules() },
            ProfileCache { revision++ },
            clock,
        )
        val actions = ActionExecutor(SetActionCatalog(setOf(SpendForecastAction(loader))), PolicyEngine { GateDecision.Allowed }, NoReviewSink)
        vm = AnalysisViewModel(budget, AnalysisRepository(db, clock), budget, actions, clock, SavedStateHandle())
    }

    @After fun close() {
        runBlocking { withTimeout(10_000) { vm.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun await(what: (AnalysisUiState) -> Boolean) = withTimeout(10_000) { vm.state.first(what) }

    private suspend fun log(id: String, key: String, amount: Long) = TransactionRepository(db, clock, ids).save(
        TransactionDraft(id, AddMode.EXPENSE, Money(amount), categoryId = db.categoryDao().allLive().first { it.templateKey == key }.id),
    )

    @Test fun theForecastAndTheRaceFollowEachEntry() = runBlocking<Unit> {
        log("a", "food", 100)
        val before = assertNotNull(await { it.forecast != null }.forecast)
        assertEquals(Money(100), before.overall.actual)
        log("b", "food", 9_000_000)
        val after = await { it.forecast?.overall?.actual == Money(9_000_100) }
        val food = after.forecast!!.categories.single { it.trajectory.actual.minor > 0 }
        assertEquals(Money(9_000_100), food.trajectory.actual)
        assertTrue(food.trajectory.over)
        assertEquals(food.categoryId, assertNotNull(after.speed).lanes.first().categoryId)
    }

    /** DS-09: a flagged entry stays out of the forecast, and the state says how many did. */
    @Test fun aFlaggedEntryIsLeftOutAndCounted() = runBlocking<Unit> {
        log("a", "food", 100)
        RoomReviewMarks(db, clock).mark("a", ReviewReason.POSSIBLE_DUPLICATE)
        log("b", "food", 300)
        val s = await { it.forecast?.overall?.actual == Money(300) }
        assertEquals(1, s.waiting)
    }

    @Test fun anotherPeriodHasNeither() = runBlocking<Unit> {
        log("a", "food", 9_000_000)
        await { it.forecast != null && it.speed != null }
        vm.next()
        val next = await { it.forecast == null && (it.load as? AnalysisLoad.Ready)?.data?.snapshot?.period?.startsOn?.isAfter(LocalDate.now(clock)) == true }
        assertNull(next.speed)
    }
}
