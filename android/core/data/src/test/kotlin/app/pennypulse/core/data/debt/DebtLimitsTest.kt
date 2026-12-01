package app.pennypulse.core.data.debt

import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.boardLimits
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.data.settings.SalaryDateService
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.category.CategoryErrorCode
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtTag
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.NewCategory
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P18 Phase 2: derived debt limits across periods. On 2026-08-11 the onboarded period is 2026-07-28..2026-08-27 (salary day 28);
 * the EMI is ₹4,200 due on the 5th, so Aug 5 is in this period and Sep 5 in the next.
 */
@RunWith(RobolectricTestRunner::class)
class DebtLimitsTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")
    private val emi = Money.rupees(4_200)
    private val stamp = "2026-08-11T06:30:00Z"

    /** One id source for every repository, so ids made by one never collide with another's. */
    private val ids = SeqIds("t")

    private fun categories() = RoomCategoryRepository(db, clock, ids)

    private fun budget() = BudgetRepository(db, clock, ids)

    private fun store() = RoomDebtStore(db, clock, DebtLimitSync(db, clock, ids))

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private fun emiInput(
        amount: Money = emi,
        last: String = "2027-06",
        dueDay: Int? = 5,
    ) = DebtInput(DebtType.EMI, emiAmount = amount, lastDueMonth = YearMonth.parse(last), dueDay = dueDay)

    private suspend fun newDebt(
        name: String = "Bike loan",
        debt: DebtInput? = emiInput(),
    ): String {
        val outcome = categories().create(NewCategory(name, "tabler:dots", CategoryKind.EXPENSE, Bucket.DEBT, 5, false, debt), confirmWarning = true)
        return assertIs<CategoryOutcome.Saved>(outcome).category.id
    }

    private suspend fun currentId() = db.budgetPeriodDao().covering("2026-08-11")!!.id

    private suspend fun limitOf(
        periodId: String,
        categoryId: String,
    ) = db.budgetLimitDao().find(periodId, categoryId)

    private suspend fun addPeriod(
        id: String,
        start: String,
        end: String,
    ): String {
        val template = db.budgetPeriodDao().all().first()
        db.budgetPeriodDao().insert(template.copy(id = id, startsOn = start, endsOn = end, carriedFromBudgetPeriodId = null, metadata = "{}"))
        return id
    }

    @Test fun anEmiPutsItsAmountInTheCurrentPeriodWithFlexibilityOne() = runUnit {
        val id = newDebt()
        val limit = assertNotNull(limitOf(currentId(), id))
        assertEquals(emi.minor, limit.limitMinor)
        assertEquals(1, limit.flexibilityOverride)
        assertEquals(1, db.categoryDao().get(id)!!.flexibility, "asked for 5, stored 1")
    }

    @Test fun aNewEmptyPeriodStillGetsDebtLimits() = runUnit {
        val id = newDebt()
        val next = assertNotNull(budget().nextPeriodId(currentId()))
        assertEquals(emi.minor, limitOf(next, id)!!.limitMinor, "Sep 5 falls in 2026-08-28..2026-09-27")
    }

    @Test fun setBudgetFromLastMonthDoesNotDuplicateDebtLimits() = runUnit {
        val id = newDebt()
        val next = assertNotNull(budget().nextPeriodId(currentId()))
        val copied = budget().copyFromPrevious(next)
        assertEquals(1, db.budgetLimitDao().forPeriod(next).count { it.categoryId == id }, "one row, not two")
        assertEquals(emi.minor, limitOf(next, id)!!.limitMinor)
        assertEquals(db.budgetLimitDao().forPeriod(next).size - 1, copied, "the copy counts the hand-set limits only")
    }

    @Test fun editingTheEmiMidPeriodChangesCurrentAndFutureAndLeavesClosedPeriodsAlone() = runUnit {
        val id = newDebt()
        val closed = addPeriod("closed", "2026-06-28", "2026-07-27")
        db.budgetLimitDao().insert(
            BudgetLimitEntity(
                id = "closed-limit",
                userId = LocalUser.ID,
                budgetPeriodId = closed,
                categoryId = id,
                limitMinor = emi.minor,
                flexibilityOverride = 1,
                createdAt = stamp,
                updatedAt = stamp,
            ),
        )
        val next = assertNotNull(budget().nextPeriodId(currentId()))
        val before = db.budgetLimitDao().forPeriod(closed)
        val detail = store().find(id)!!.detail
        assertIs<app.pennypulse.domain.result.PennyResult.Ok<Unit>>(store().save(detail.copy(emiAmount = Money.rupees(5_000))))
        assertEquals(Money.rupees(5_000).minor, limitOf(currentId(), id)!!.limitMinor)
        assertEquals(Money.rupees(5_000).minor, limitOf(next, id)!!.limitMinor)
        assertEquals(before, db.budgetLimitDao().forPeriod(closed), "a closed period never changes")
    }

    @Test fun theLimitStopsAfterTheLastEmi() = runUnit {
        val september = addPeriod("p-sep", "2026-08-28", "2026-09-27")
        val october = addPeriod("p-oct", "2026-09-28", "2026-10-27")
        val november = addPeriod("p-nov", "2026-10-28", "2026-11-27")
        val id = newDebt(debt = emiInput(last = "2026-10"))
        assertEquals(emi.minor, limitOf(currentId(), id)!!.limitMinor, "Aug 5")
        assertEquals(emi.minor, limitOf(september, id)!!.limitMinor, "Sep 5")
        assertEquals(emi.minor, limitOf(october, id)!!.limitMinor, "Oct 5 is the last EMI")
        assertNull(limitOf(november, id), "the period after the last EMI has no limit")
    }

    @Test fun aSalaryDateChangeMidEmiMovesTheDueDatesIntoTheRightPeriods() = runUnit {
        val id = newDebt()
        SalaryDateService(db, clock, ids).updateSalaryDate(10)
        val periods = db.budgetPeriodDao().all()
        val stretched = periods.single { it.startsOn == "2026-07-28" }
        assertEquals("2026-09-09", stretched.endsOn)
        assertEquals(Money.rupees(8_400).minor, limitOf(stretched.id, id)!!.limitMinor, "Aug 5 and Sep 5 are both inside the stretched period")
        val next = periods.single { it.startsOn == "2026-09-10" }
        assertEquals(emi.minor, limitOf(next.id, id)!!.limitMinor, "Oct 5")
    }

    @Test fun aHandSetDebtLimitIsKeptUntilDetailsExistThenTheScheduleOverwritesIt() = runUnit {
        val id = newDebt(debt = null)
        db.budgetLimitDao().insert(
            BudgetLimitEntity(
                id = "hand",
                userId = LocalUser.ID,
                budgetPeriodId = currentId(),
                categoryId = id,
                limitMinor = 100_000,
                createdAt = stamp,
                updatedAt = stamp,
            ),
        )
        assertEquals(100_000, limitOf(currentId(), id)!!.limitMinor)
        budget().prepareCurrent()
        assertEquals(100_000, limitOf(currentId(), id)!!.limitMinor, "no schedule, nothing derived")
        assertIs<app.pennypulse.domain.result.PennyResult.Ok<Unit>>(store().save(emiInput().toDetail(id, java.time.LocalDate.parse("2026-08-11"))))
        assertEquals(emi.minor, limitOf(currentId(), id)!!.limitMinor)
    }

    @Test fun borrowedMoneyLimitsThePeriodHoldingItsDueDateAndPaymentsDoNotShrinkIt() = runUnit {
        val id = newDebt(
            "Asha",
            DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(20_000), counterparty = "Asha", dueOn = java.time.LocalDate.parse("2026-08-20")),
        )
        assertEquals(Money.rupees(20_000).minor, limitOf(currentId(), id)!!.limitMinor)
        db.txnDao().insert(
            TxnEntity(
                id = "pay", userId = LocalUser.ID, categoryId = id, budgetPeriodId = currentId(), amountMinor = Money.rupees(8_000).minor,
                direction = "out", bucket = "DEBT", occurredAt = stamp, occurredOnLocal = "2026-08-12", createdAt = stamp,
                createdOnLocal = "2026-08-12", updatedAt = stamp,
            ),
        )
        budget().prepareCurrent()
        assertEquals(Money.rupees(20_000).minor, limitOf(currentId(), id)!!.limitMinor, "payments inside the period are compared with the limit")
        val position = store().find(id)!!
        assertEquals(Money.rupees(8_000), position.spentSinceCreated)
    }

    @Test fun needToDebtToNeedRoundTrips() = runUnit {
        val repo = categories()
        val id = assertIs<CategoryOutcome.Saved>(
            repo.create(NewCategory("Gadgets", "tabler:dots", CategoryKind.EXPENSE, Bucket.WANTS, 4, false), confirmWarning = true),
        ).category.id
        // Becoming Debt needs its details.
        val missing = repo.update(id, CategoryEdit("Gadgets", "tabler:dots", Bucket.DEBT, null, false), confirmWarning = true)
        assertEquals(CategoryErrorCode.DEBT_DETAILS_INVALID, assertIs<CategoryValidation.Error>(assertIs<CategoryOutcome.Rejected>(missing).error).code)
        assertIs<CategoryOutcome.Saved>(
            repo.update(id, CategoryEdit("Gadgets", "tabler:dots", Bucket.DEBT, null, false, debt = emiInput()), confirmWarning = true),
        )
        assertEquals(1, db.categoryDao().get(id)!!.flexibility)
        assertEquals(emi.minor, limitOf(currentId(), id)!!.limitMinor)
        assertNotNull(store().find(id))
        // Leaving Debt needs a flexibility.
        val none = repo.update(id, CategoryEdit("Gadgets", "tabler:dots", Bucket.WANTS, null, false), confirmWarning = true)
        assertEquals(CategoryErrorCode.FLEXIBILITY_REQUIRED, assertIs<CategoryValidation.Error>(assertIs<CategoryOutcome.Rejected>(none).error).code)
        assertIs<CategoryOutcome.Saved>(repo.update(id, CategoryEdit("Gadgets", "tabler:dots", Bucket.WANTS, 4, false), confirmWarning = true))
        assertEquals(4, db.categoryDao().get(id)!!.flexibility)
        assertNull(store().find(id), "the schedule is soft-deleted")
        assertNull(limitOf(currentId(), id), "derived limits stop from the current period on")
        val next = assertNotNull(budget().nextPeriodId(currentId()))
        assertNull(limitOf(next, id))
    }

    @Test fun debtFlexibilityIsOneEvenWhenAnOldRowSaysOtherwise() = runUnit {
        val id = newDebt(debt = null)
        db.openHelper.writableDatabase.execSQL("UPDATE category SET flexibility = NULL WHERE id = '$id'")
        db.budgetLimitDao().insert(
            BudgetLimitEntity(
                id = "old",
                userId = LocalUser.ID,
                budgetPeriodId = currentId(),
                categoryId = id,
                limitMinor = 100_000,
                createdAt = stamp,
                updatedAt = stamp,
            ),
        )
        val categories = db.categoryDao().allLive().associateBy { it.id }
        assertEquals(1, db.boardLimits(currentId(), categories).first { it.categoryId == id }.flexibility, "no fallback to 3 for Debt")
        assertEquals(1, OnboardingRules.customTemplate("custom:loan", "Loan", Bucket.DEBT, 20).flexibility, "a custom Debt tile at onboarding")
        assertEquals(3, OnboardingRules.customTemplate("custom:fun", "Fun", Bucket.WANTS, 21).flexibility)
    }

    @Test fun archivingADebtStopsItsLimitsFromNowOnAndRestoringBringsThemBack() = runUnit {
        val id = newDebt()
        val closed = addPeriod("closed", "2026-06-28", "2026-07-27")
        db.budgetLimitDao().insert(
            BudgetLimitEntity(
                id = "old",
                userId = LocalUser.ID,
                budgetPeriodId = closed,
                categoryId = id,
                limitMinor = emi.minor,
                createdAt = stamp,
                updatedAt = stamp,
            ),
        )
        val next = assertNotNull(budget().nextPeriodId(currentId()))
        assertIs<CategoryOutcome.Saved>(categories().archive(id))
        assertNull(limitOf(currentId(), id), "stops from the current period on")
        assertNull(limitOf(next, id))
        assertNotNull(limitOf(closed, id), "past periods are untouched")
        assertNotNull(store().find(id), "the schedule is kept")
        budget().prepareCurrent()
        assertNull(limitOf(currentId(), id), "an archived debt is not derived again")
        assertIs<CategoryOutcome.Saved>(categories().restore(id))
        assertEquals(emi.minor, limitOf(currentId(), id)!!.limitMinor)
    }

    @Test fun aCategoryWithADebtScheduleCannotBeMergedEitherWay() = runUnit {
        val debt = newDebt()
        val other = assertIs<CategoryOutcome.Saved>(
            categories().create(NewCategory("Gadgets", "tabler:dots", CategoryKind.EXPENSE, Bucket.WANTS, 3, false), confirmWarning = true),
        ).category.id
        for ((from, into) in listOf(debt to other, other to debt)) {
            val outcome = assertIs<app.pennypulse.domain.repo.MergeOutcome.Rejected>(categories().merge(from, into))
            assertEquals(CategoryErrorCode.DEBT_CANNOT_MERGE, outcome.code)
        }
        assertNotNull(store().find(debt), "nothing was moved")
    }

    @Test fun deletingAnUnusedDebtCategoryRemovesItsScheduleRow() = runUnit {
        // Borrowed with no due date puts no limit anywhere, so nothing else keeps the category from being deleted.
        val id = newDebt("Asha", DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(5_000), counterparty = "Asha"))
        assertNotNull(db.debtDao().find(id))
        assertIs<CategoryOutcome.Saved>(categories().hardDelete(id))
        assertNull(db.debtDao().find(id))
    }

    @Test fun aDebtCreatedMidPeriodLimitsWhatWasOwedWhenItWasCreated_notEarlierSpending() = runUnit {
        // Money logged to the category before the debt was entered does not reduce what is owed.
        val id = assertIs<CategoryOutcome.Saved>(
            categories().create(NewCategory("Hand loan", "tabler:dots", CategoryKind.EXPENSE, Bucket.DEBT, 1, false), confirmWarning = true),
        ).category.id
        db.txnDao().insert(
            TxnEntity(
                id = "before", userId = LocalUser.ID, categoryId = id, budgetPeriodId = currentId(), amountMinor = Money.rupees(8_000).minor, direction = "out",
                bucket = "DEBT", occurredAt = stamp, occurredOnLocal = "2026-08-02", createdAt = stamp, createdOnLocal = "2026-08-02", updatedAt = stamp,
            ),
        )
        assertIs<app.pennypulse.domain.result.PennyResult.Ok<Unit>>(
            store().save(
                DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(20_000), counterparty = "Asha", dueOn = java.time.LocalDate.parse("2026-08-25"))
                    .toDetail(id, java.time.LocalDate.parse("2026-08-11")),
            ),
        )
        assertEquals(Money.rupees(20_000).minor, limitOf(currentId(), id)!!.limitMinor)
        assertEquals(Money.ZERO, store().find(id)!!.spentSinceCreated)
    }

    @Test fun theBoardListsEveryDebtCategoryWithItsState() = runUnit {
        val withSchedule = newDebt()
        val bare = newDebt(name = "Old card", debt = null)
        val rows = assertNotNull(budget().observeBoard(currentId()).first()).debts.associateBy { it.categoryId }
        assertEquals(DebtTag.NOT_LOGGED, rows.getValue(withSchedule).tag, "Aug 5 has passed on Aug 11 with nothing logged")
        assertEquals(DebtTag.ADD_DETAILS, rows.getValue(bare).tag)
    }
}
