package app.pennypulse.domain

import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.BoardUnbudgeted
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.IncomeSplit
import app.pennypulse.domain.budget.Rollover
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.ExpressionError
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.KeypadResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun limit(id: String, bucket: Bucket, flex: Int, lim: Long, spent: Long, carried: Long = 0) =
    BoardLimit(id, id, "i", bucket, flex, Money(lim), Money(carried), Money(spent), RolloverMode.NONE)

class RolloverTests {
    @Test fun carryHandsOverThePositiveRemainder() = assertEquals(Money(400), Rollover.carriedIn(RolloverMode.CARRY, null, Money(1000), Money(600)))

    @Test fun carryIncludesWhatThePeriodItselfCarriedIn() = assertEquals(
        Money(700),
        Rollover.carriedIn(RolloverMode.CARRY, null, Money(1000 + 200), Money(500)),
    )

    @Test fun noneCarriesNothing() = assertEquals(Money.ZERO, Rollover.carriedIn(RolloverMode.NONE, null, Money(1000), Money(0)))

    @Test fun anOverspendNeverCarriesANegative() = assertEquals(Money.ZERO, Rollover.carriedIn(RolloverMode.CARRY, null, Money(1000), Money(1500)))

    @Test fun cappedIsBoundedByItsCap() {
        assertEquals(Money(100), Rollover.carriedIn(RolloverMode.CARRY_CAPPED, Money(100), Money(1000), Money(0)))
        assertEquals(Money(50), Rollover.carriedIn(RolloverMode.CARRY_CAPPED, Money(100), Money(1000), Money(950)))
    }

    @Test fun parseRoundTripsAllThreeStoredValues() = RolloverMode.entries.forEach { assertEquals(it, RolloverMode.parse(it.stored)) }
}

class IncomeSplitTests {
    @Test fun fiveSteps() = assertTrue(IncomeSplit.isValid(BucketPercentages(50, 30, 20, 0)))

    @Test fun mustTotalOneHundred() = assertFalse(IncomeSplit.isValid(BucketPercentages(50, 30, 10, 0)))

    @Test fun mustBeInFiveSteps() = assertFalse(IncomeSplit.isValid(BucketPercentages(51, 29, 20, 0)))

    @Test fun stepClampsAtZeroAndAHundred() {
        assertEquals(0, IncomeSplit.step(BucketPercentages(0, 50, 50, 0), Bucket.NEEDS, -1).needs)
        assertEquals(100, IncomeSplit.step(BucketPercentages(100, 0, 0, 0), Bucket.NEEDS, 3).needs)
        assertEquals(55, IncomeSplit.step(BucketPercentages(50, 30, 20, 0), Bucket.NEEDS, 1).needs)
    }
}

class BudgetBoardTests {
    private val period = PeriodSpan("p", d("2026-07-28"), d("2026-08-27"))

    private fun board(limits: List<BoardLimit>, asOf: String = "2026-08-11", unbudgeted: List<BoardUnbudgeted> = emptyList()) = BudgetBoardBuilder.build(
        period,
        d(asOf),
        Money(2_625_000),
        BucketPercentages(50, 30, 20, 0),
        limits,
        unbudgeted,
        carriedFromPrevious = true,
    )

    @Test fun theCompsSeedHeader() {
        val limits = Seed.cats.map { limit(it.key, it.bucket, it.flex, Seed.limits.getValue(it.key), 0) }
        val b = board(limits)
        assertEquals(Money(2_100_000), b.header.allocated)
        assertEquals(Money(525_000), b.header.unallocated)
        assertEquals("45.2", b.header.pace.label)
    }

    @Test fun overAllocatedIsNegative() {
        val b = board(listOf(limit("a", Bucket.NEEDS, 3, 3_000_000, 0)))
        assertTrue(b.header.unallocated.isNegative)
    }

    @Test fun bucketTargetsFloorAndAllocationsSumTheLimitsInThatBucket() {
        val b = board(listOf(limit("a", Bucket.NEEDS, 3, 100, 10), limit("b", Bucket.NEEDS, 3, 200, 20), limit("c", Bucket.WANTS, 3, 50, 5)))
        val needs = b.buckets.first { it.bucket == Bucket.NEEDS }
        assertEquals(Money(1_312_500), needs.target)
        assertEquals(Money(300), needs.allocated)
        assertEquals(Money(30), needs.spent)
        assertEquals(4, b.buckets.size) // EXCLUDED is never a row
    }

    @Test fun bucketNotes() {
        val b = board(listOf(limit("a", Bucket.NEEDS, 3, 2_000_000, 100_000), limit("c", Bucket.WANTS, 3, 50, 5)))
        val needs = BudgetBoardBuilder.note(b.buckets.first { it.bucket == Bucket.NEEDS })
        assertIs<BudgetBoardBuilder.BucketNote.Over>(needs)
        assertEquals(Money(2_000_000 - 1_312_500), needs.by)
        assertIs<BudgetBoardBuilder.BucketNote.NothingAllocated>(BudgetBoardBuilder.note(b.buckets.first { it.bucket == Bucket.FUTURE }))
        assertIs<BudgetBoardBuilder.BucketNote.Spent>(BudgetBoardBuilder.note(b.buckets.first { it.bucket == Bucket.WANTS }))
        assertEquals(0, b.buckets.first { it.bucket == Bucket.DEBT }.target.minor.toInt()) // 0% of income
    }

    @Test fun committedRowsSortFirstThenByName() {
        val rows = board(
            listOf(
                limit("zed", Bucket.NEEDS, 1, 100, 0),
                limit("Alpha", Bucket.WANTS, 4, 100, 0),
                limit("loan", Bucket.DEBT, 3, 100, 0),
                limit("beta", Bucket.NEEDS, 2, 100, 0),
            ),
        ).rows.map { it.limit.name }
        assertEquals(listOf("loan", "zed", "Alpha", "beta"), rows)
    }

    @Test fun statusUsesTheEffectiveLimitIncludingCarriedIn() {
        val b = board(listOf(limit("a", Bucket.NEEDS, 3, 1000, 1100, carried = 200)))
        assertEquals(BudgetStatus.OverPace, b.rows.single().figures.status) // 91.7% spent vs 45.2% pace, but still inside 1200
        assertEquals(Money(100), b.rows.single().figures.remaining)
    }

    @Test fun aZeroLimitHasNoPercentAndNoLimitStatus() {
        val r = board(listOf(limit("a", Bucket.NEEDS, 3, 0, 500))).rows.single()
        assertEquals(null, r.figures.spentPct)
        assertEquals(BudgetStatus.NoLimit, r.figures.status)
    }

    @Test fun aClosedPeriodIsJudgedAgainstFullPaceAndAFutureOneAgainstZero() {
        val l = listOf(limit("a", Bucket.NEEDS, 3, 1000, 1000))
        assertEquals("100.0", board(l, asOf = "2026-09-15").header.pace.label)
        assertEquals("0.0", board(l, asOf = "2026-07-01").header.pace.label)
    }

    @Test fun unbudgetedAreSortedByName() {
        val b = board(emptyList(), unbudgeted = listOf(BoardUnbudgeted("2", "Zoo", "i", Money.ZERO), BoardUnbudgeted("1", "Apple", "i", Money(5))))
        assertEquals(listOf("Apple", "Zoo"), b.unbudgeted.map { it.name })
    }

    @Test fun committedMeansFlexOneDebtOrExcluded() {
        assertTrue(BudgetBoardBuilder.isCommitted(Bucket.NEEDS, 1))
        assertTrue(BudgetBoardBuilder.isCommitted(Bucket.DEBT, 4))
        assertTrue(BudgetBoardBuilder.isCommitted(Bucket.EXCLUDED, 4))
        assertFalse(BudgetBoardBuilder.isCommitted(Bucket.WANTS, 2))
    }
}

class AddRulesTests {
    private val m = Money(26_000)

    @Test fun saveLabelsForEveryMode() {
        assertEquals("Save ₹260", (AddRules.saveState(AddMode.EXPENSE, m, true, null, null) as AddRules.SaveState.Ready).label)
        assertEquals("Add income ₹260", (AddRules.saveState(AddMode.INCOME, m, true, null, null) as AddRules.SaveState.Ready).label)
        assertEquals("Transfer ₹260", (AddRules.saveState(AddMode.TRANSFER, m, false, "a", "b") as AddRules.SaveState.Ready).label)
    }

    @Test fun disabledLabelsStateTheReason() {
        assertEquals("Pick a category", (AddRules.saveState(AddMode.EXPENSE, m, false, null, null) as AddRules.SaveState.Blocked).label)
        assertEquals("Enter an amount", (AddRules.saveState(AddMode.EXPENSE, null, true, null, null) as AddRules.SaveState.Blocked).label)
        assertEquals("Enter an amount", (AddRules.saveState(AddMode.EXPENSE, Money.ZERO, true, null, null) as AddRules.SaveState.Blocked).label)
        assertEquals("Pick two different accounts", (AddRules.saveState(AddMode.TRANSFER, m, false, "a", "a") as AddRules.SaveState.Blocked).label)
        assertEquals("Enter an amount", (AddRules.saveState(AddMode.TRANSFER, null, false, "a", "b") as AddRules.SaveState.Blocked).label)
    }

    @Test fun whyShowsOnlyForAWantsExpense() {
        assertTrue(AddRules.showWhy(AddRules.effectiveBucket(AddMode.EXPENSE, Bucket.WANTS, null)))
        assertTrue(AddRules.showWhy(AddRules.effectiveBucket(AddMode.EXPENSE, Bucket.NEEDS, Bucket.WANTS)))
        assertFalse(AddRules.showWhy(AddRules.effectiveBucket(AddMode.EXPENSE, Bucket.WANTS, Bucket.NEEDS)))
        assertFalse(AddRules.showWhy(AddRules.effectiveBucket(AddMode.INCOME, Bucket.WANTS, null)))
    }

    @Test fun theWhenLineUsesTheRealClock() {
        assertEquals("today, 6:10 pm · Food", AddRules.whenLine(d("2026-08-11"), d("2026-08-11"), "6:10 pm", "Food"))
        assertEquals("Mon 3 Aug, 6:10 pm", AddRules.whenLine(d("2026-08-03"), d("2026-08-11"), "6:10 pm", null))
    }

    @Test fun transferBeforeAfter() {
        assertEquals(Money(740_000), AddRules.after(Money(1_240_000), Money(500_000), isFrom = true))
        assertEquals(Money(550_000), AddRules.after(Money(50_000), Money(500_000), isFrom = false))
    }
}

class KeypadDoubleZeroTests {
    @Test fun doubleZeroCannotOverfillThePaise() {
        val one = (Keypad.press("5.", "5") as KeypadResult.Updated).expression // 5.5
        val r = Keypad.press(one, "00")
        assertIs<KeypadResult.Rejected>(r)
        assertEquals(ExpressionError.TooManyDecimals, r.reason)
    }

    @Test fun doubleZeroAfterTheDecimalPointIsExactlyTwoPaise() {
        assertEquals("5.00", (Keypad.press("5.", "00") as KeypadResult.Updated).expression)
    }

    @Test fun doubleZeroOnAWholeNumberMultipliesByOneHundred() {
        assertEquals("1200", (Keypad.press("12", "00") as KeypadResult.Updated).expression)
    }
}

class EntryGridTests {
    private fun cat(id: String, pinned: Boolean = false, order: Int, archived: Boolean = false) = app.pennypulse.domain.model.Category(
        id, id, null, "tabler:dots", "#000", app.pennypulse.domain.model.CategoryKind.EXPENSE, Bucket.NEEDS, 3, pinned, archived, false, null, null, order,
    )

    private fun item(c: app.pennypulse.domain.model.Category, uses: Int) =
        app.pennypulse.domain.model.CategoryWithStats(c, app.pennypulse.domain.model.CategoryStats(uses, Money.ZERO, null))

    @Test fun pinnedThenUsageThenOrderAndArchivedNeverAppear() {
        val items = listOf(
            item(cat("a", order = 3), uses = 5),
            item(cat("b", pinned = true, order = 9), uses = 0),
            item(cat("c", order = 1), uses = 5),
            item(cat("gone", order = 0, archived = true), uses = 99),
            item(cat("d", order = 2), uses = 8),
        )
        assertEquals(listOf("b", "d", "c", "a"), AddRules.entryGrid(items).map { it.id })
    }

    @Test fun theGridShowsAtMostElevenTilesButThePickerListsEverything() {
        val items = (1..14).map { item(cat("c$it", order = it), uses = 0) }
        assertEquals(11, AddRules.entryGrid(items).size)
        assertEquals(14, AddRules.picker(items).size)
    }
}
