package app.pennypulse.core.data.budget

import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.dao.RuleViolationException
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.BudgetProblem
import app.pennypulse.domain.budget.CLOSED_PERIOD
import app.pennypulse.domain.budget.IncomeSplitChange
import app.pennypulse.domain.budget.LimitChange
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.category.LimitErrorCode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetRepositoryTest {
    private lateinit var db: PennyDatabase
    private var clock: Clock = clockOn("2026-08-11")
    private fun budget() = BudgetRepository(db, clock, SeqIds("b"))
    private val txnIds = SeqIds("t")
    private fun txns() = TransactionRepository(db, clock, txnIds)

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id
    private suspend fun currentId() = db.budgetPeriodDao().covering("2026-08-11")!!.id

    /** Inserts a fully closed period before the current one, with copies of every current limit and one spend. */
    private suspend fun closedPeriod(): BudgetPeriodEntity {
        val current = db.budgetPeriodDao().all().single()
        val closed = current.copy(id = "closed", startsOn = "2026-06-28", endsOn = "2026-07-27", carriedFromBudgetPeriodId = null)
        db.budgetPeriodDao().insert(closed)
        db.budgetLimitDao().forPeriod(current.id).forEach {
            db.budgetLimitDao().insert(it.copy(id = "closed-${it.categoryId}", budgetPeriodId = "closed"))
        }
        txns().save(TransactionDraft("old", AddMode.EXPENSE, Money(70_000), categoryId = cat("food"), date = LocalDate.parse("2026-07-10")))
        return closed
    }

    private suspend fun snapshotOf(periodId: String): Triple<BudgetPeriodEntity?, List<BudgetLimitEntity>, List<Any>> = Triple(
        db.budgetPeriodDao().get(periodId),
        db.budgetLimitDao().forPeriod(periodId).sortedBy { it.id },
        db.txnDao().between("2000-01-01", "2100-01-01").filter { it.budgetPeriodId == periodId },
    )

    /** P7 §0.5: the upcoming period starts empty; these tests copy the plan into it the way the user does. */
    private suspend fun nextWithPlan(): String {
        val next = budget().nextPeriodId(currentId())!!
        budget().copyFromPrevious(next)
        return next
    }

    @Test fun theBoardMatchesTheCompsSeedNumbers() = runUnit {
        val data = budget().observeBoard(currentId()).first()!!
        val h = data.model.header
        assertEquals(Money(2_625_000), h.expectedIncome)
        assertEquals(Money(2_100_000), h.allocated)
        assertEquals(Money(525_000), h.unallocated)
        assertEquals(10, data.model.rows.size)
        assertTrue(data.isCurrent && data.hasNext && !data.hasPrevious)
        assertFalse(data.closed)
    }

    @Test fun editingTheCurrentLimitLeavesEveryClosedPeriodByteIdentical() = runUnit {
        val closed = closedPeriod()
        val before = snapshotOf(closed.id)
        val food = cat("food")
        budget().saveLimit(currentId(), food, Money(400_000), RolloverMode.CARRY, 5)
        budget().saveLimit(currentId(), cat("groceries"), Money(1), null, null)
        budget().removeLimit(currentId(), cat("rent_housing"))
        budget().saveIncomeSplit(currentId(), Money(3_000_000), BucketPercentages(40, 30, 20, 10))
        assertEquals(before, snapshotOf(closed.id))
        assertEquals(400_000L, db.budgetLimitDao().find(currentId(), food)!!.limitMinor)
    }

    @Test fun everyWriteToAClosedPeriodIsRefused() = runUnit {
        val closed = closedPeriod()
        val food = cat("food")
        assertFailsWith<ClosedPeriodException> { budget().saveLimit(closed.id, food, Money(1), null, null) }
        assertFailsWith<ClosedPeriodException> { budget().removeLimit(closed.id, food) }
        assertFailsWith<ClosedPeriodException> { budget().saveIncomeSplit(closed.id, Money(1_000), BucketPercentages(50, 30, 20, 0)) }
    }

    /** S1-C5: through the port, the same refusals come back as results, and nothing is written. */
    @Test fun thePortReturnsRefusalsAsErrors() = runUnit {
        val closed = closedPeriod()
        val food = cat("food")
        val before = snapshotOf(closed.id)
        val closedConflict = PennyResult.Err(PennyError.Conflict(CLOSED_PERIOD))
        assertEquals(closedConflict, budget().setLimit(LimitChange(LimitKey(closed.id, food), Money(1), null, null)))
        assertEquals(closedConflict, budget().clearLimit(LimitKey(closed.id, food)))
        assertEquals(closedConflict, budget().setIncomeSplit(IncomeSplitChange(closed.id, Money(1_000), BucketPercentages(50, 30, 20, 0))))
        assertEquals(before, snapshotOf(closed.id))
        assertEquals(
            PennyResult.Err(PennyError.Conflict(LimitErrorCode.INCOME_CATEGORY_NOT_BUDGETABLE.name)),
            budget().setLimit(LimitChange(LimitKey(currentId(), cat("salary")), Money(1_000), null, null)),
        )
        assertEquals(
            PennyResult.Err(PennyError.Validation(mapOf(BudgetProblem.FIELD to BudgetProblem.ALREADY_HAS_LIMITS.key))),
            budget().copyPlanFromPrevious(currentId()),
        )
        assertNull(budget().limitSeed(LimitKey(currentId(), "gone")))
    }

    @Test fun thePortSavesALimitAndReturnsOk() = runUnit {
        val food = cat("food")
        assertEquals(PennyResult.Ok(Unit), budget().setLimit(LimitChange(LimitKey(currentId(), food), Money(410_000), null, null)))
        assertEquals(410_000L, db.budgetLimitDao().find(currentId(), food)!!.limitMinor)
        assertEquals(410_000L, budget().limitSeed(LimitKey(currentId(), food))!!.limit!!.minor)
    }

    @Test fun aLimitCannotBeSetOnAnIncomeCategory() = runUnit {
        val e = assertFailsWith<RuleViolationException> { budget().saveLimit(currentId(), cat("salary"), Money(1_000), null, null) }
        assertEquals(LimitErrorCode.INCOME_CATEGORY_NOT_BUDGETABLE, e.code)
        assertNull(db.budgetLimitDao().find(currentId(), cat("salary")))
    }

    @Test fun theFlexibilityControlWritesTheOverrideAndNeverTheCategory() = runUnit {
        val food = cat("food")
        val categoryFlexBefore = db.categoryDao().get(food)!!.flexibility
        budget().saveLimit(currentId(), food, Money(300_000), null, 2)
        assertEquals(2, db.budgetLimitDao().find(currentId(), food)!!.flexibilityOverride)
        assertEquals(categoryFlexBefore, db.categoryDao().get(food)!!.flexibility)
        // An untouched control (same as the category default) stores nothing.
        budget().saveLimit(currentId(), food, Money(300_000), null, categoryFlexBefore)
        assertNull(db.budgetLimitDao().find(currentId(), food)!!.flexibilityOverride)
    }

    @Test fun editingACategoryFlexibilityAndBucketDoesNotRescoreClosedPeriods() = runUnit {
        closedPeriod()
        val food = cat("food")
        val categories = RoomCategoryRepository(db, clock, SeqIds("c"))
        val before = db.categoryDao().get(food)!!
        val result = categories.update(
            food,
            CategoryEdit(before.name, before.icon, Bucket.NEEDS, 1, before.isPinned),
        )
        assertIs<CategoryOutcome.Saved>(result)
        val frozen = db.budgetLimitDao().find("closed", food)!!
        assertEquals(before.flexibility, frozen.flexibilityOverride)
        val board = budget().observeBoard("closed").first()!!
        val row = board.model.rows.first { it.limit.categoryId == food }
        assertEquals(before.flexibility, row.limit.flexibility)
        assertEquals(Bucket.WANTS, row.limit.bucket)
        // The current period follows the new defaults.
        val now = budget().observeBoard(currentId()).first()!!.model.rows.first { it.limit.categoryId == food }
        assertEquals(1, now.limit.flexibility)
        assertEquals(Bucket.NEEDS, now.limit.bucket)
    }

    @Test fun carryLeftoversCarryThePositiveRemainderIntoTheNextPeriodAndNoneCarriesNothing() = runUnit {
        val food = cat("food")
        val groceries = cat("groceries")
        val limit = db.budgetLimitDao().find(currentId(), food)!!.limitMinor
        budget().saveLimit(currentId(), food, Money(limit), RolloverMode.CARRY, null)
        txns().save(TransactionDraft("s", AddMode.EXPENSE, Money(100_000), categoryId = food))
        val next = nextWithPlan()
        assertEquals(limit - 100_000, db.budgetLimitDao().find(next, food)!!.carriedInMinor)
        assertEquals(0L, db.budgetLimitDao().find(next, groceries)!!.carriedInMinor)
    }

    @Test fun anOverspentCarryLimitCarriesZeroNotANegative() = runUnit {
        val food = cat("food")
        budget().saveLimit(currentId(), food, Money(50_000), RolloverMode.CARRY, null)
        txns().save(TransactionDraft("s", AddMode.EXPENSE, Money(90_000), categoryId = food))
        val next = nextWithPlan()
        assertEquals(0L, db.budgetLimitDao().find(next, food)!!.carriedInMinor)
    }

    @Test fun aCappedRolloverIsNeverFlattenedByASaveThatDoesNotTouchTheChips() = runUnit {
        val food = cat("food")
        val limit = db.budgetLimitDao().find(currentId(), food)!!
        db.budgetLimitDao().update(limit.copy(rollover = "carry_capped", rolloverCapMinor = 10_000))
        budget().saveLimit(currentId(), food, Money(limit.limitMinor + 5), null, null)
        val after = db.budgetLimitDao().find(currentId(), food)!!
        assertEquals("carry_capped", after.rollover)
        assertEquals(10_000L, after.rolloverCapMinor)
        val next = nextWithPlan()
        assertEquals(10_000L, db.budgetLimitDao().find(next, food)!!.carriedInMinor)
        budget().saveLimit(currentId(), food, Money(limit.limitMinor), RolloverMode.NONE, null)
        assertNull(db.budgetLimitDao().find(currentId(), food)!!.rolloverCapMinor)
    }

    @Test fun forwardNavigationCreatesAtMostOnePeriodBeyondTheCurrentOne() = runUnit {
        val b = budget()
        val next = b.nextPeriodId(currentId())
        assertNotNull(next)
        repeat(20) { assertNull(b.nextPeriodId(next)) }
        assertEquals(2, db.budgetPeriodDao().all().size)
        assertEquals(next, b.nextPeriodId(currentId()))
        assertEquals(2, db.budgetPeriodDao().all().size)
        val board = b.observeBoard(next).first()!!
        assertFalse(board.hasNext)
        assertTrue(board.hasPrevious)
    }

    @Test fun aProvisionalCarryFollowsLaterSpendUntilThePreviousPeriodClosesThenFreezes() = runUnit {
        val food = cat("food")
        val limit = db.budgetLimitDao().find(currentId(), food)!!.limitMinor
        budget().saveLimit(currentId(), food, Money(limit), RolloverMode.CARRY, null)
        val next = nextWithPlan()
        assertEquals(limit, db.budgetLimitDao().find(next, food)!!.carriedInMinor)
        txns().save(TransactionDraft("s", AddMode.EXPENSE, Money(100_000), categoryId = food))
        budget().nextPeriodId(currentId())
        assertEquals(limit - 100_000, db.budgetLimitDao().find(next, food)!!.carriedInMinor)
        // The period ends; the clock moves into the next one and the figure settles.
        clock = clockOn("2026-08-28")
        budget().prepareCurrent()
        assertEquals(limit - 100_000, db.budgetLimitDao().find(next, food)!!.carriedInMinor)
        assertTrue(db.budgetPeriodDao().get(next)!!.metadata.contains("carry_settled"))
        // A late back-dated edit into the closed period can no longer move it.
        txns().save(TransactionDraft("late", AddMode.EXPENSE, Money(10_000), categoryId = food, date = LocalDate.parse("2026-08-20")))
        budget().prepareCurrent()
        assertEquals(limit - 100_000, db.budgetLimitDao().find(next, food)!!.carriedInMinor)
    }

    @Test fun comingBackAfterMonthsAwayTheCurrentPeriodStillHasTheLimits() = runUnit {
        val before = db.budgetLimitDao().forPeriod(currentId()).size
        clock = clockOn("2026-11-20") // three periods later; the app was never opened in between
        val id = budget().prepareCurrent()
        val limits = db.budgetLimitDao().forPeriod(id)
        assertEquals(before, limits.size)
        assertTrue(limits.all { it.carriedInMinor == 0L })
        assertEquals("2026-10-28", db.budgetPeriodDao().get(id)!!.startsOn)
        assertTrue(db.budgetPeriodDao().all().size >= 4)
    }

    /** P7 §0.5.1: a future period is created with no limits; every active expense category is "not budgeted" there. */
    @Test fun aNewFuturePeriodHasZeroLimitsAndOffersTheCopy() = runUnit {
        val next = budget().nextPeriodId(currentId())!!
        assertTrue(db.budgetLimitDao().forPeriod(next).isEmpty())
        val board = budget().observeBoard(next).first()!!
        assertTrue(board.isUpcoming)
        assertTrue(board.canCopyPrevious)
        assertTrue(board.model.rows.isEmpty())
        assertEquals(0L, board.model.header.allocated.minor)
        val active = db.categoryDao().allLive().count { it.kind == "expense" && !it.isArchived && !(it.templateKey ?: "").startsWith("unaccounted_") }
        assertEquals(active, board.model.unbudgeted.size)
    }

    /** P7 §0.5.2: amount, flexibility and rollover come across; carried_in is not copied (the rollover rules compute it). */
    @Test fun copyBringsAmountFlexibilityAndRolloverButNotTheCarriedAmount() = runUnit {
        val food = cat("food")
        budget().saveLimit(currentId(), food, Money(400_000), RolloverMode.CARRY, 5)
        val source = db.budgetLimitDao().find(currentId(), food)!!
        db.budgetLimitDao().update(source.copy(carriedInMinor = 77_700)) // what the current period itself carried in
        val count = db.budgetLimitDao().forPeriod(currentId()).size
        val next = budget().nextPeriodId(currentId())!!
        assertEquals(count, budget().copyFromPrevious(next))
        val copy = db.budgetLimitDao().find(next, food)!!
        assertEquals(400_000L, copy.limitMinor)
        assertEquals(5, copy.flexibilityOverride)
        assertEquals("carry", copy.rollover)
        // Not 77_700: the carry is this period's unspent food limit, by the rollover rule.
        assertEquals(400_000L + 77_700L, copy.carriedInMinor)
        val board = budget().observeBoard(next).first()!!
        assertTrue(board.copiedFromPrevious)
        assertFalse(board.canCopyPrevious)
    }

    @Test fun theCopyIsHiddenWhenThePeriodHasLimitsOrThePreviousHasNoneAndNeverOverwrites() = runUnit {
        assertFalse(budget().observeBoard(currentId()).first()!!.canCopyPrevious) // the current period already has limits
        val next = budget().nextPeriodId(currentId())!!
        budget().saveLimit(next, cat("food"), Money(1_000), null, null)
        assertFalse(budget().observeBoard(next).first()!!.canCopyPrevious)
        assertFailsWith<IllegalArgumentException> { budget().copyFromPrevious(next) }
        assertEquals(1, db.budgetLimitDao().forPeriod(next).size)
        // A previous period with nothing in it offers nothing to copy.
        db.budgetLimitDao().forPeriod(currentId()).forEach { budget().removeLimit(currentId(), it.categoryId) }
        db.budgetLimitDao().forPeriod(next).forEach { budget().removeLimit(next, it.categoryId) }
        assertFalse(budget().observeBoard(next).first()!!.canCopyPrevious)
    }

    /** ADR-02 / P7 §0.4.4: flexibility set in Set limit for one period never changes another period's. */
    @Test fun flexibilitySavedOnOnePeriodDoesNotChangeAnother() = runUnit {
        val food = cat("food")
        val next = nextWithPlan()
        val before = db.budgetLimitDao().find(currentId(), food)!!.flexibilityOverride
        budget().saveLimit(next, food, Money(10_000), null, 1)
        assertEquals(1, db.budgetLimitDao().find(next, food)!!.flexibilityOverride)
        assertEquals(before, db.budgetLimitDao().find(currentId(), food)!!.flexibilityOverride)
        assertEquals(4, db.categoryDao().get(food)!!.flexibility) // the category default is untouched
    }

    @Test fun copyingIntoTheUpcomingPeriodLeavesTheCurrentBudgetUntouched() = runUnit {
        val before = db.budgetLimitDao().forPeriod(currentId()).sortedBy { it.id }
        nextWithPlan()
        assertEquals(before, db.budgetLimitDao().forPeriod(currentId()).sortedBy { it.id })
    }

    /** Owner's answer to Q1: a period that begins still empty takes the plan once; removing everything later is respected. */
    @Test fun aPeriodThatBeginsEmptyTakesThePreviousPlanOnce() = runUnit {
        val count = db.budgetLimitDao().forPeriod(currentId()).size
        val next = budget().nextPeriodId(currentId())!! // browsed ahead: empty
        assertTrue(db.budgetLimitDao().forPeriod(next).isEmpty())
        clock = clockOn("2026-08-28")
        assertEquals(next, budget().prepareCurrent())
        assertEquals(count, db.budgetLimitDao().forPeriod(next).size)
        db.budgetLimitDao().forPeriod(next).forEach { budget().removeLimit(next, it.categoryId) }
        budget().prepareCurrent()
        assertTrue(db.budgetLimitDao().forPeriod(next).isEmpty())
    }

    @Test fun theIncomeSplitMustTotalExactlyOneHundredInFivePercentSteps() = runUnit {
        val id = currentId()
        assertFailsWith<IllegalArgumentException> { budget().saveIncomeSplit(id, Money(1_000_000), BucketPercentages(50, 30, 10, 0)) }
        assertFailsWith<IllegalArgumentException> { budget().saveIncomeSplit(id, Money(1_000_000), BucketPercentages(51, 29, 20, 0)) }
        assertFailsWith<IllegalArgumentException> { budget().saveIncomeSplit(id, Money(0), BucketPercentages(50, 30, 20, 0)) }
        budget().saveIncomeSplit(id, Money(1_000_000), BucketPercentages(60, 20, 10, 10))
        val p = db.budgetPeriodDao().get(id)!!
        assertEquals(1_000_000L, p.expectedIncomeMinor)
        assertEquals(listOf(60, 20, 10, 10), listOf(p.pctNeeds, p.pctWants, p.pctFuture, p.pctDebt))
        assertEquals(2_625_000L, db.profileDao().get()!!.monthlyIncomeMinor) // the baseline is untouched
    }

    @Test fun removingALimitMovesTheCategoryToNotBudgetedAndItCanBeSetAgain() = runUnit {
        val food = cat("food")
        budget().removeLimit(currentId(), food)
        var board = budget().observeBoard(currentId()).first()!!
        assertTrue(board.model.unbudgeted.any { it.categoryId == food })
        budget().saveLimit(currentId(), food, Money(1_000), null, null)
        board = budget().observeBoard(currentId()).first()!!
        assertTrue(board.model.rows.any { it.limit.categoryId == food })
    }

    @Test fun spendAppearsInTheBoardAndATransferNeverDoes() = runUnit {
        val food = cat("food")
        txns().save(TransactionDraft("s", AddMode.EXPENSE, Money(100_000), categoryId = food))
        val a = app.pennypulse.core.data.accounts.AccountRepository(db, clock, SeqIds("a")).let {
            it.save(null, "A", "x", "bank", 0L) to it.save(null, "B", "x", "bank", 0L)
        }
        txns().save(TransactionDraft("tr", AddMode.TRANSFER, Money(999_999), fromAccountId = a.first, toAccountId = a.second))
        val board = budget().observeBoard(currentId()).first()!!
        assertEquals(Money(100_000), board.model.header.spent)
    }
}
