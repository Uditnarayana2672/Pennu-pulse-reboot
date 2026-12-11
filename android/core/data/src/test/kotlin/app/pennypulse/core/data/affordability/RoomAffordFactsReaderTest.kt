package app.pennypulse.core.data.affordability

import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.debt.DebtLimitSync
import app.pennypulse.core.data.debt.RoomDebtStore
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.affordability.AccountKind
import app.pennypulse.domain.affordability.AffordFacts
import app.pennypulse.domain.affordability.CashProjector
import app.pennypulse.domain.affordability.Commitment
import app.pennypulse.domain.affordability.HeadroomSolver
import app.pennypulse.domain.affordability.StateBuilder
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * LLD 24 N5 over a real in-memory database. On 2026-08-11 the onboarded period is 2026-07-28..2026-08-27 (salary day 28, income ₹26,250).
 */
@RunWith(RobolectricTestRunner::class)
class RoomAffordFactsReaderTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")
    private val ids = SeqIds("t")

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private fun reader() = RoomAffordFactsReader(db, clock, RoomDebtStore(db, clock, DebtLimitSync(db, clock, ids)))

    private suspend fun facts(): AffordFacts = assertIs<PennyResult.Ok<AffordFacts>>(reader().read()).value

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id

    @Test fun theCurrentPeriodComesFirstAndHoldsToday() = runUnit {
        val f = facts()
        assertEquals(LocalDate.parse("2026-08-11"), f.today)
        assertEquals(LocalDate.parse("2026-07-28"), f.periods.first().span.startsOn)
        assertEquals(2_625_000L, f.periods.first().expectedIncome)
        assertEquals(28, f.income.salaryDay)
        assertEquals(2_625_000L, f.income.profileMonthly)
    }

    @Test fun limitsAndSpendComeFromTheBudgetBoard() = runUnit {
        val food = cat("food")
        val limit = db.budgetLimitDao().forPeriod(f().periods.first().span.id).first { it.categoryId == food }
        TransactionRepository(db, clock, ids).save(TransactionDraft("e1", AddMode.EXPENSE, Money(12_300), categoryId = food))
        val f = facts()
        val line = f.periods.first().lines.first { it.categoryId == food }
        assertEquals(limit.limitMinor, line.limit)
        assertEquals(12_300L, f.categories.first { it.id == food }.spentCurrent)
    }

    @Test fun accountsCarryDerivedBalancesAndTheirKind() = runUnit {
        // The accounts are made the day before, so the expense falls after the balance anchor.
        val accounts = AccountRepository(db, clockOn("2026-08-10"), ids)
        val bankId = accounts.save(null, "Bank", "tabler:cash", "bank", 5_000_000)
        accounts.save(null, "Wallet", "tabler:cash", "wallet", 100_000)
        TransactionRepository(db, clock, ids).save(TransactionDraft("e1", AddMode.EXPENSE, Money(250_000), categoryId = cat("food"), accountId = bankId))
        val f = facts()
        val bank = f.accounts.first { it.name == "Bank" }
        assertEquals(AccountKind.BANK, bank.kind)
        assertEquals(4_750_000L, bank.balance)
        assertEquals(AccountKind.WALLET, f.accounts.first { it.name == "Wallet" }.kind)
        assertEquals(LocalDate.parse("2026-08-10"), bank.latestAnchorOn)
    }

    @Test fun aDebtScheduleIsAttachedToItsCategory() = runUnit {
        val outcome = RoomCategoryRepository(db, clock, ids).create(
            NewCategory(
                "Bike loan",
                "tabler:dots",
                CategoryKind.EXPENSE,
                Bucket.DEBT,
                5,
                false,
                DebtInput(DebtType.EMI, emiAmount = Money.rupees(4_200), lastDueMonth = YearMonth.parse("2027-06"), dueDay = 5),
            ),
            confirmWarning = true,
        )
        val id = assertIs<CategoryOutcome.Saved>(outcome).category.id
        val bike = facts().categories.first { it.id == id }
        assertEquals(Bucket.DEBT, bike.bucket)
        assertEquals(1, bike.flexibility)
        assertNotNull(bike.debt)
    }

    @Test fun theSavedCushionIsReadFromProfileMetadata() = runUnit {
        assertNull(facts().savedCushion)
        val profile = db.profileDao().get()!!
        db.profileDao().update(profile.copy(metadata = """{"afford":{"cushionMinor":1500000}}"""))
        assertEquals(1_500_000L, facts().savedCushion)
        db.profileDao().update(profile.copy(metadata = "not json"))
        assertNull(facts().savedCushion)
    }

    @Test fun salaryAlreadyLoggedInThePeriodIsReceived() = runUnit {
        val income = db.categoryDao().allLive().first { it.kind == "income" && it.templateKey == "salary" }.id
        TransactionRepository(db, clock, ids).save(TransactionDraft("s1", AddMode.INCOME, Money(2_625_000), categoryId = income))
        val f = facts()
        assertEquals(2_625_000L, f.income.receivedInCurrent)
        assertEquals(LocalDate.parse("2026-08-11"), f.income.lastConfirmedSalaryOn)
    }

    @Test fun theEngineRunsOnTheseFactsEndToEnd() = runUnit {
        val accounts = AccountRepository(db, clock, ids)
        accounts.save(null, "Bank", "tabler:cash", "bank", 5_000_000)
        RoomCategoryRepository(db, clock, ids).create(
            NewCategory(
                "Bike loan",
                "tabler:dots",
                CategoryKind.EXPENSE,
                Bucket.DEBT,
                5,
                false,
                DebtInput(DebtType.EMI, emiAmount = Money.rupees(4_200), lastDueMonth = YearMonth.parse("2027-06"), dueDay = 5),
            ),
            confirmWarning = true,
        )
        val state = StateBuilder(clock).build(facts())
        assertEquals(5_000_000L, state.opening)
        // The August EMI (5th) is unpaid and past: it leaves today. September's falls on the 5th.
        val emis = state.commitments.filterIsInstance<Commitment.Dated>().filter { it.amount == 420_000L }.map { it.date }
        assertEquals(LocalDate.parse("2026-08-11"), emis.first())
        assertTrue(LocalDate.parse("2026-09-05") in emis)
        assertEquals(LocalDate.parse("2026-08-28"), state.income.first().date)
        val solver = HeadroomSolver(CashProjector(app.pennypulse.domain.affordability.AffordRules()).project(state))
        assertTrue(solver.m().isNotEmpty())
    }

    private suspend fun f() = facts()
}
