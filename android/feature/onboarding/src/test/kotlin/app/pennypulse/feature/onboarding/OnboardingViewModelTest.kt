package app.pennypulse.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.onboarding.CustomNameError
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.onboarding.OnboardingPlan
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.period.PeriodPlanner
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

/** DevData has only starters; the catalogue also holds non-starters that "Others" offers. */
internal val fuel = CategoryTemplate(
    "fuel", CategoryKind.EXPENSE, "Fuel", "Fuel", "tabler:fuel", "#F76B15", Bucket.NEEDS, 3, null, 20, isStarter = false,
)
internal val catalogue = DevData.templates + fuel

private class FakeOnboardingRepo(var failCreate: Boolean = false) : OnboardingRepository {
    val created = mutableListOf<OnboardingPlan>()
    override suspend fun templates(): List<CategoryTemplate> = catalogue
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

    @Test fun startsOnStepOneWithNothingChosenAndSalaryOnTheFirst() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        val s = v.state.value
        assertEquals(1, s.step)
        assertEquals(1, s.salaryDay)
        assertTrue(s.selected.isEmpty())
        assertEquals(11, s.choices.size)
        assertTrue(s.choices.none { it.key == "other" })
        assertFalse(s.canContinue) // no income yet
    }

    /** Income, step 2, the comp's sample selection, step 3. */
    private fun OnboardingViewModel.toStepThree() {
        setIncome("26250")
        next()
        OnboardingRules.COMP_SEED_SELECTION.filter { it != "other" }.forEach(::toggle)
        next()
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
        assertTrue(v.state.value.selected.isEmpty())
        assertFalse(v.state.value.canContinue)
        v.next()
        assertEquals(2, v.state.value.step)
        v.toggle("food")
        assertTrue(v.state.value.canContinue)
    }

    @Test fun counterReadsHowManyAreChosen() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        assertEquals("0 of 11 chosen", v.state.value.counter)
        v.toggle("emi_loans")
        assertEquals("1 of 11 chosen", v.state.value.counter)
    }

    // S-ON-5
    @Test fun nothingIsWrittenWhileTheUserMovesThroughTheSteps() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.toStepThree()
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
        v.toStepThree()
        v.next()
        advanceUntilIdle()
        assertEquals(1, repo.created.size)
        val ev = v.eventFlow.first()
        assertIs<OnboardingEvent.Created>(ev)
        val plan = repo.created.single()
        assertEquals(plan.firstCategoryId, ev.firstCategoryId)
        assertTrue(plan.limits.isEmpty()) // every amount left blank: categories, no limits
        assertEquals(2_625_000, plan.income.minor)
    }

    @Test fun aDoubleTapOnCreateWritesOnlyOneBudget() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.toStepThree()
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
        v.toStepThree()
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

    @Test fun salaryDayIsClampedToOneThroughTwentyEightUnlessItIsTheLastDay() = runTest(dispatcher) {
        val v = vm()
        v.setSalaryDay(30)
        assertEquals(28, v.state.value.salaryDay)
        v.setSalaryDay(0)
        assertEquals(1, v.state.value.salaryDay)
        v.setSalaryDay(PeriodPlanner.LAST_DAY)
        assertEquals(PeriodPlanner.LAST_DAY, v.state.value.salaryDay)
    }

    @Test fun previewAppearsOnlyOnStepThreeAndMatchesTheCompFigures() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.setIncome("26250")
        assertNull(v.state.value.preview)
        v.toStepThree()
        val p = assertNotNull(v.state.value.preview)
        assertEquals(0, p.allocated.minor) // nothing pre-filled
        assertEquals(2_625_000, p.unallocated.minor)
        assertEquals(602_679, v.state.value.suggestion["rent_housing"]?.minor)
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

    @Test fun amountsTheUserTypesBecomeTheLimits() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.toStepThree()
        v.setLimit("food", "8,000")
        v.setLimit("rent_housing", "12000")
        assertEquals(2_000_000, v.state.value.preview!!.allocated.minor)
        v.next()
        advanceUntilIdle()
        assertEquals(setOf(800_000L, 1_200_000L), repo.created.single().limits.map { it.limit.minor }.toSet())
    }

    @Test fun useSuggestedFillsEveryFieldWithTheSplit() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.toStepThree()
        v.useSuggested()
        assertEquals("6026", v.state.value.limitTexts["rent_housing"])
    }

    @Test fun othersAddsACatalogueCategoryAlreadyChosen() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.openMore()
        assertEquals(listOf("fuel"), v.state.value.moreChoices.map { it.key }) // never "other"
        v.addFromCatalogue("fuel")
        assertTrue("fuel" in v.state.value.selected)
        assertTrue(v.state.value.choices.any { it.key == "fuel" })
        assertTrue(v.state.value.moreChoices.isEmpty())
    }

    @Test fun othersCreatesANamedCategoryAndRejectsDuplicates() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.openMore()
        v.setNewName("Food")
        v.createCustom()
        assertEquals(CustomNameError.DUPLICATE, v.state.value.more?.nameError)
        v.setNewName("Chitti")
        v.setNewBucket(Bucket.DEBT)
        v.createCustom()
        val chitti = v.state.value.choices.single { it.name == "Chitti" }
        assertTrue(chitti.isCustom && chitti.key in v.state.value.selected)
        assertEquals(Bucket.DEBT, chitti.bucket)
        assertEquals("", v.state.value.more?.name)
    }

    @Test fun customCategoriesAndAmountsSurviveProcessDeath() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val first = vm(saved = saved)
        advanceUntilIdle()
        first.openMore()
        first.setNewName("Chitti")
        first.createCustom()
        val key = first.state.value.custom.single().key
        first.setLimit(key, "5000")
        val restored = vm(saved = saved)
        advanceUntilIdle()
        assertEquals("Chitti", restored.state.value.custom.single().name)
        assertEquals("5000", restored.state.value.limitTexts[key])
    }

    @Test fun categoryTemplatesUsedInTheTestsAreExpenseStarters() {
        val food = DevData.templates.first { it.key == "food" }
        assertEquals(CategoryKind.EXPENSE, food.kind)
        assertEquals(Bucket.WANTS, food.bucket)
    }

    @Test fun skipOnStepTwoWithNothingChosenCreatesEveryStarterWithNoLimits() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.setIncome("26250")
        v.next()
        v.skip()
        advanceUntilIdle()
        val plan = repo.created.single()
        assertTrue(plan.limits.isEmpty())
        assertEquals(v.state.value.choices.size, plan.categories.count { it.template.kind == CategoryKind.EXPENSE && !it.template.isHidden })
        assertIs<OnboardingEvent.Created>(v.eventFlow.first())
    }

    @Test fun skipOnStepThreeKeepsTheChosenCategoriesAndDropsTheAmounts() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.setIncome("26250")
        v.next()
        v.toggle("food")
        v.next()
        v.setLimit("food", "8000")
        v.skip()
        advanceUntilIdle()
        val plan = repo.created.single()
        assertTrue(plan.limits.isEmpty())
        assertEquals(listOf("food"), plan.categories.filter { it.template.kind == CategoryKind.EXPENSE && !it.template.isHidden }.map { it.template.key })
    }

    @Test fun skipDoesNothingOnStepOne() = runTest(dispatcher) {
        val repo = FakeOnboardingRepo()
        val v = vm(repo)
        advanceUntilIdle()
        v.setIncome("26250")
        v.skip()
        advanceUntilIdle()
        assertTrue(repo.created.isEmpty())
    }
}
