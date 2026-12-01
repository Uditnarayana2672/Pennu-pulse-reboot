package app.pennypulse.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** P18: the "EMI & Loans" tile's mini-form adds Debt categories without adding a step (Udit's answer to Q3). */
@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingDebtTest {
    private val dispatcher = StandardTestDispatcher()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = Clock.fixed(LocalDate.parse("2026-08-11").atTime(LocalTime.NOON).atZone(zone).toInstant(), zone)
    private var n = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(saved: SavedStateHandle = SavedStateHandle()) = OnboardingViewModel(FakeRepo(), clock, { "id-${++n}" }, saved)

    private fun OnboardingViewModel.addEmi(
        name: String,
        another: Boolean = false,
    ) {
        setDebtName(name)
        changeDebt(DebtDraft(amount = "4200", emisLeft = "14", dueDay = "5"))
        addDebt(another)
    }

    @Test fun theStepCountDoesNotChange() {
        assertEquals(3, OnboardingUiState.STEP_COUNT_VISIBLE)
        assertEquals(4, OnboardingUiState.STEP_COUNT_TOTAL)
    }

    @Test fun addingAnEmiMakesADebtCategoryAndKeepsItOutOfTheTilesAndStepThree() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.openDebt()
        v.addEmi("Bike loan")
        val s = v.state.value
        assertEquals(null, s.debtForm, "Add closes the form")
        assertEquals(1, s.debts.size)
        val key = s.debts.keys.single()
        assertTrue(key in s.selected)
        assertTrue(s.choices.none { it.key == key }, "a debt added here is not a tile of its own")
        val template = s.custom.single()
        assertEquals(Bucket.DEBT, template.bucket)
        assertEquals(1, template.flexibility, "DT-C3")
        assertEquals(Money.rupees(4_200), s.debts.getValue(key).emiAmount)
        assertEquals(YearMonth.of(2027, 9), s.debts.getValue(key).lastDueMonth, "14 EMIs from Aug 2026")
    }

    @Test fun addAnotherKeepsTheFormOpenAndEmpty_andSeveralDebtsAreAllowed() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.openDebt()
        v.addEmi("Bike loan", another = true)
        assertNotNull(v.state.value.debtForm)
        assertEquals("", v.state.value.debtForm!!.name)
        v.setDebtName("Hand loan")
        v.changeDebt(DebtDraft(DebtType.BORROWED, amount = "20000", counterparty = "Asha"))
        v.addDebt(another = false)
        assertEquals(2, v.state.value.debts.size)
    }

    @Test fun aMissingFieldOrADuplicateNameAddsNothing() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.openDebt()
        v.setDebtName("Bike loan")
        v.changeDebt(DebtDraft(amount = "4200")) // EMIs left missing
        v.addDebt(another = false)
        assertTrue(v.state.value.debts.isEmpty())
        assertTrue(v.state.value.debtForm!!.tried)
        v.setDebtName("")
        v.changeDebt(DebtDraft(amount = "4200", emisLeft = "3"))
        v.addDebt(another = false)
        assertTrue(v.state.value.debts.isEmpty(), "a blank name is refused")
        v.setDebtName("Groceries")
        v.addDebt(another = false)
        assertTrue(v.state.value.debts.isEmpty(), "a name already on offer is refused")
    }

    @Test fun removingADebtTakesItOutOfTheDraft() = runTest(dispatcher) {
        val v = vm()
        advanceUntilIdle()
        v.openDebt()
        v.addEmi("Bike loan")
        v.removeDebt(v.state.value.debts.keys.single())
        assertTrue(v.state.value.debts.isEmpty())
        assertTrue(v.state.value.custom.isEmpty())
        assertFalse(v.state.value.selected.any { it.startsWith("custom:") })
    }

    @Test fun debtsSurviveProcessDeath() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val v = vm(saved)
        advanceUntilIdle()
        v.openDebt()
        v.addEmi("Bike loan")
        val back = vm(saved)
        advanceUntilIdle()
        assertEquals(v.state.value.debts, back.state.value.debts)
    }

    private class FakeRepo : app.pennypulse.domain.repo.OnboardingRepository {
        override suspend fun templates() = catalogue

        override suspend fun counts() = app.pennypulse.domain.onboarding.DataCounts(0, 0, 0, 0)

        override suspend fun profileExists() = false

        override suspend fun create(plan: app.pennypulse.domain.onboarding.OnboardingPlan) = Unit

        override suspend fun deleteAllData() = Unit
    }
}
