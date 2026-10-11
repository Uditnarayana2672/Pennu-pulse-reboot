package app.pennypulse.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.onboarding.OnboardingPlan
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.OnboardingRepository
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private class FakeOnboardingRepo(var failCreate: Boolean = false) : OnboardingRepository {
    val created = mutableListOf<OnboardingPlan>()
    override suspend fun templates(): List<CategoryTemplate> = DevData.templates
    override suspend fun counts() = DataCounts(0, 0, 0, 0)
    override suspend fun profileExists() = false
    override suspend fun create(plan: OnboardingPlan) {
        if (failCreate) error("disk full")
        created += plan
    }
    override suspend fun deleteAllData() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = Clock.fixed(LocalDate.parse("2026-08-11").atTime(LocalTime.NOON).atZone(zone).toInstant(), zone)
    private var n = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(repo: FakeOnboardingRepo = FakeOnboardingRepo(), saved: SavedStateHandle = SavedStateHandle()) =
        OnboardingViewModel(repo, clock, { "id-${++n}" }, saved)

    @Test fun startsOnStepOneWithTheCompsTenDefaultCategoriesAndSalaryDay28() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        val s = v.state.value
        assertEquals(1, s.step)
        assertEquals(28, s.salaryDay)
        assertEquals(10, s.selected.size)
        assertEquals(12, s.choices.size)
        assertFalse(s.canContinue) // no income yet
    }

    @Test fun continueIsEnabledOnlyOnceIncomeIsPositive() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.setIncome("0")
        assertFalse(v.state.value.canContinue)
        v.setIncome("26,250")
        assertEquals("26250", v.state.value.incomeText)
        assertTrue(v.state.value.canContinue)
    }

    @Test fun incomeFieldRejectsLettersAndExtraDecimals() = runTest(dispatcher) {
        val v = vm()
        v.setIncome("12ab.345.6")
        assertEquals("12.34", v.state.value.incomeText)
    }

    @Test fun stepTwoNeedsAtLeastOneCategory() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.setIncome("26250")
        v.next()
        assertEquals(2, v.state.value.step)
        OnboardingRules.DEFAULT_SELECTED.forEach(v::toggle)
        assertTrue(v.state.value.selected.isEmpty())
        assertFalse(v.state.value.canContinue)
        v.next()
        assertEquals(2, v.state.value.step)
        v.toggle("food")
        assertTrue(v.state.value.canContinue)
    }

    @Test fun counterReadsHowManyOfTwelveAreChosen() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        assertEquals("10 of 12 chosen", v.state.value.counter)
        v.toggle("emi_loans")
        assertEquals("11 of 12 chosen", v.state.value.counter)
    }

    // S-ON-5
    @Test fun nothingIsWrittenWhileTheUserMovesThroughTheSteps() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.setIncome("26250")
        v.next()
        v.next()
        assertEquals(3, v.state.value.step)
        v.back()
        v.back()
        advanceUntilIdle()
        assertTrue(repo.created.isEmpty())
    }

    @Test fun backingOutOfStepOneEmitsExitAndWritesNothing() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.back()
        assertEquals(OnboardingEvent.Exit, v.eventFlow.first())
        assertTrue(repo.created.isEmpty())
    }

    @Test fun createMyBudgetWritesOnePlanAndHandsOffTheFirstCategory() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.setIncome("26250")
        v.next()
        v.next()
        v.next()
        advanceUntilIdle()
        assertEquals(1, repo.created.size)
        val ev = v.eventFlow.first()
        assertIs<OnboardingEvent.Created>(ev)
        val plan = repo.created.single()
        assertEquals(plan.firstCategoryId, ev.firstCategoryId)
        assertEquals(10, plan.limits.size)
        assertEquals(2_625_000, plan.income.minor)
    }

    @Test fun aDoubleTapOnCreateWritesOnlyOneBudget() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.setIncome("26250")
        v.next()
        v.next()
        v.next()
        v.next()
        v.next()
        advanceUntilIdle()
        assertEquals(1, repo.created.size)
    }

    @Test fun aFailedCreateKeepsTheDraftShowsAMessageAndAllowsARetry() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo(failCreate = true)
        val v = vm(repo)
        advanceUntilIdle()
        v.setIncome("26250")
        v.next()
        v.next()
        v.next()
        advanceUntilIdle()
        val s = v.state.value
        assertNotNull(s.error)
        assertFalse(s.creating)
        assertEquals("26250", s.incomeText)
        repo.failCreate = false
        v.next()
        advanceUntilIdle()
        assertEquals(1, repo.created.size)
    }

    @Test fun theDraftSurvivesProcessDeathThroughSavedStateHandle() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val first = vm(saved = saved)
        advanceUntilIdle()
        first.setIncome("31000")
        first.setSalaryDay(5)
        first.next()
        first.toggle("emi_loans")
        val restored = vm(saved = saved)
        advanceUntilIdle()
        val s = restored.state.value
        assertEquals(2, s.step)
        assertEquals("31000", s.incomeText)
        assertEquals(5, s.salaryDay)
        assertTrue("emi_loans" in s.selected)
    }

    @Test fun salaryDayIsClampedToOneThroughTwentyEight() = runTest(dispatcher) {
        val v = vm()
        v.setSalaryDay(31)
        assertEquals(28, v.state.value.salaryDay)
        v.setSalaryDay(0)
        assertEquals(1, v.state.value.salaryDay)
    }

    @Test fun previewAppearsOnlyOnStepThreeAndMatchesTheCompFigures() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.setIncome("26250")
        assertNull(v.state.value.preview)
        v.next()
        v.next()
        val p = assertNotNull(v.state.value.preview)
        assertEquals(2_100_000, p.allocated.minor)
        assertEquals(525_000, p.unallocated.minor)
    }

    @Test fun choosingADebtCategoryMovesThePreviewTo40_30_20_10() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.setIncome("26250")
        v.toggle("emi_loans")
        v.next()
        v.next()
        assertEquals(10, v.state.value.preview!!.percentages.debt)
    }

    @Test fun categoryTemplatesUsedInTheTestsAreExpenseStarters() {
        val food = DevData.templates.first { it.key == "food" }
        assertEquals(CategoryKind.EXPENSE, food.kind)
        assertEquals(Bucket.WANTS, food.bucket)
    }
}
