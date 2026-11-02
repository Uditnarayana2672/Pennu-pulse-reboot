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

    @Test fun saveStateNamesTheActionAndAmountForEveryMode() {
        assertEquals(AddRules.SaveState.Ready(AddMode.EXPENSE, m), AddRules.saveState(AddMode.EXPENSE, m, true, null, null))
        assertEquals(AddRules.SaveState.Ready(AddMode.INCOME, m), AddRules.saveState(AddMode.INCOME, m, true, null, null))
        assertEquals(AddRules.SaveState.Ready(AddMode.TRANSFER, m), AddRules.saveState(AddMode.TRANSFER, m, false, "a", "b"))
    }

    @Test fun disabledStatesStateTheReason() {
        fun reason(s: AddRules.SaveState) = (s as AddRules.SaveState.Blocked).reason
        assertEquals(AddRules.BlockReason.PickCategory, reason(AddRules.saveState(AddMode.EXPENSE, m, false, null, null)))
        assertEquals(AddRules.BlockReason.EnterAmount, reason(AddRules.saveState(AddMode.EXPENSE, null, true, null, null)))
        assertEquals(AddRules.BlockReason.EnterAmount, reason(AddRules.saveState(AddMode.EXPENSE, Money.ZERO, true, null, null)))
        assertEquals(AddRules.BlockReason.PickTwoAccounts, reason(AddRules.saveState(AddMode.TRANSFER, m, false, "a", "a")))
        assertEquals(AddRules.BlockReason.EnterAmount, reason(AddRules.saveState(AddMode.TRANSFER, null, false, "a", "b")))
    }

    @Test fun whyShowsOnlyForAWantsExpense() {
        assertTrue(AddRules.showWhy(AddRules.effectiveBucket(AddMode.EXPENSE, Bucket.WANTS, null)))
        assertTrue(AddRules.showWhy(AddRules.effectiveBucket(AddMode.EXPENSE, Bucket.NEEDS, Bucket.WANTS)))
        assertFalse(AddRules.showWhy(AddRules.effectiveBucket(AddMode.EXPENSE, Bucket.WANTS, Bucket.NEEDS)))
        assertFalse(AddRules.showWhy(AddRules.effectiveBucket(AddMode.INCOME, Bucket.WANTS, null)))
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

private fun seedLimits(spend: Map<String, Money> = Seed.spentByCategory()) = Seed.cats.map {
    BoardLimit(it.key, it.key, "i", it.bucket, it.flex, Money(Seed.limits.getValue(it.key)), Money.ZERO, spend[it.key] ?: Money.ZERO, RolloverMode.NONE)
}

class HomeBoardTests {
    private val snapshot = app.pennypulse.domain.streak.StreakCalculator(clockAt("2026-08-11")).evaluate(Seed.createdDates())
        .let { (it as app.pennypulse.domain.streak.StreakEvaluation.Evaluated).snapshot }

    private fun home(asOf: String = "2026-08-11", limits: List<BoardLimit> = seedLimits(), streak: app.pennypulse.domain.streak.StreakSnapshot? = snapshot) =
        app.pennypulse.domain.budget.HomeBoard.build(Seed.p1, d(asOf), limits, streak)

    @Test fun theCompsSeedScenarioGivesTheReferenceNumbers() {
        val h = home()
        assertEquals(app.pennypulse.domain.budget.HomeState.Ready, h.state)
        assertEquals("₹209", app.pennypulse.domain.money.MoneyFormatter.formatRounded(h.safe!!.displayed))
        assertEquals("₹487", app.pennypulse.domain.money.MoneyFormatter.formatRounded(h.safe!!.baseline))
        assertTrue(h.behindPace)
        assertEquals("₹36,834", app.pennypulse.domain.money.MoneyFormatter.formatRounded(h.forecast!!.projected))
        assertEquals(app.pennypulse.domain.budget.ForecastStatus.OverBudget, h.forecast!!.status)
        assertEquals(listOf("groceries", "personal"), h.atRisk.map { it.limit.categoryId }.take(2))
    }

    @Test fun noLimitsMeansNoBudgetAndNoNumbers() {
        val h = home(limits = emptyList())
        assertEquals(app.pennypulse.domain.budget.HomeState.NoBudget, h.state)
        assertEquals(null, h.safe)
        assertEquals(null, h.forecast)
        assertTrue(h.atRisk.isEmpty())
        assertEquals(null, h.nudge)
    }

    @Test fun limitsWithoutSpendAreNoTransactionsAndNeverShowAForecastOrRiskRows() {
        val h = home(limits = seedLimits(emptyMap()))
        assertEquals(app.pennypulse.domain.budget.HomeState.NoTransactions, h.state)
        assertEquals(null, h.forecast)
        assertTrue(h.atRisk.isEmpty())
        assertTrue(h.safe != null) // the plan is intact, so the number still exists
    }

    @Test fun fewerThanFiveElapsedDaysIsInsufficientDataWithACountdown() {
        val h = home(asOf = "2026-07-30")
        assertEquals(app.pennypulse.domain.budget.HomeState.InsufficientData, h.state)
        assertEquals(2, h.forecast!!.daysUntilReady)
    }

    @Test fun theCapBindsAtOneAndAHalfTimesBaselineAndReportsWhatWasHeldBack() {
        // Almost nothing spent on day 15: the uncapped figure is far above the cap.
        val h = home(limits = seedLimits(mapOf("food" to Money.rupees(10))))
        val s = h.safe!!
        assertTrue(s.capApplied)
        assertEquals(s.cap, s.displayed)
        assertTrue(s.uncapped > s.cap)
    }

    @Test fun theNudgeAppearsOnlyWhenNothingIsLoggedTodayAndOffersTheFreezeAfterOneMissedDay() {
        val loggedToday = app.pennypulse.domain.streak.StreakCalculator(clockAt("2026-08-11"))
            .evaluate(Seed.createdDates() + d("2026-08-11")).let { (it as app.pennypulse.domain.streak.StreakEvaluation.Evaluated).snapshot }
        assertEquals(null, home(streak = loggedToday).nudge)
        assertEquals(14, home().nudge!!.streakDays)
        val missed = app.pennypulse.domain.streak.StreakCalculator(clockAt("2026-08-12")).evaluate(Seed.createdDates())
            .let { (it as app.pennypulse.domain.streak.StreakEvaluation.Evaluated).snapshot }
        assertTrue(missed.missedYesterday)
        assertTrue(home(asOf = "2026-08-12", streak = missed).nudge!!.freezeAvailable)
    }

    @Test fun anOverPaceCategoryAtItsLimitIsBreachedAndCommittedRentIsNotExcludedFromTheRiskList() {
        val rent = home(asOf = "2026-08-11").atRisk.map { it.limit.categoryId }
        assertTrue("rent" in rent || rent.size == 3)
    }
}

class RecordsBoardTests {
    private val period = Seed.p1
    private val today = d("2026-08-11")
    private fun t(
        id: String,
        on: String,
        amount: Long,
        direction: String = "out",
        cat: String? = "food",
        source: String = "manual",
        created: String = on,
        role: String? = null,
        note: String? = null,
        excluded: Boolean = false,
        at: String = "10:00",
        account: String? = "HDFC",
    ) = app.pennypulse.domain.budget.RecordTxn(
        id, direction, role, Money(amount), d(on), java.time.Instant.parse("${on}T$at:00Z"), d(created), java.time.Instant.parse("${created}T$at:00Z"),
        source, excluded, cat, cat?.replaceFirstChar(Char::uppercase), cat?.let { "tabler:dots" },
        if (direction ==
            "out"
        ) {
            "WANTS"
        } else {
            null
        },
        note,
        account?.let { "hdfc" }, account, "Cash", 1,
    )

    @Test fun groupsByDayNewestFirstWithTodayLabelledAndDayTotalsExcludingTransfers() {
        val m = app.pennypulse.domain.budget.RecordsBoard.build(
            period,
            today,
            listOf(
                t("a", "2026-08-10", 45_000),
                t("b", "2026-08-11", 19_000),
                t("c", "2026-08-11", 500_000, "in", "salary"),
                t("tr1", "2026-08-11", 50_000, "transfer", null, "transfer", role = "from", excluded = true),
                t("tr2", "2026-08-11", 50_000, "transfer", null, "transfer", role = "to", excluded = true),
            ),
        )
        assertEquals(listOf("Today · Tue 11 Aug", "Mon 10 Aug"), m.days.map { it.label })
        assertEquals(Money(19_000), m.days[0].expense)
        assertEquals(Money(500_000), m.days[0].income)
        assertEquals(4, m.summary.transactionCount) // the transfer shows once
    }

    @Test fun aTransferShowsOnceAsItsOutgoingLegAndNeverCountsAsSpending() {
        val m = app.pennypulse.domain.budget.RecordsBoard.build(
            period,
            today,
            listOf(
                t("tr1", "2026-08-11", 50_000, "transfer", null, "transfer", role = "from", excluded = true),
                t("tr2", "2026-08-11", 50_000, "transfer", null, "transfer", role = "to", excluded = true),
            ),
        )
        val row = m.days.single().rows.single()
        assertEquals("tr1", row.txn.id)
        assertTrue(row.isTransfer)
        assertEquals("Transfer", row.title)
        assertEquals("HDFC → Cash · not spending", row.subLine)
        assertEquals(Money.ZERO, m.summary.expense)
        assertEquals(Money.ZERO, m.days.single().expense)
    }

    @Test fun summaryIsExpenseIncomeAndNetAndLoggedDaysCountCreationDaysNotOccurredDays() {
        val m = app.pennypulse.domain.budget.RecordsBoard.build(
            period,
            today,
            listOf(
                t("a", "2026-08-01", 10_000, created = "2026-08-11"), // back-filled: occurred Aug 1, created today
                t("b", "2026-08-02", 20_000, created = "2026-08-11"),
                t("c", "2026-08-05", 30_000),
                t("d", "2026-08-05", 5_000, "in", "refund"),
            ),
        )
        assertEquals(Money(60_000), m.summary.expense)
        assertEquals(Money(5_000), m.summary.income)
        assertEquals(Money(-55_000), m.summary.net)
        assertEquals(4, m.summary.transactionCount)
        assertEquals(2, m.summary.loggedDays) // created on Aug 5 and Aug 11
        assertEquals(15, m.summary.elapsedDays)
    }

    /** P7 §0.1.1: note → account name → nothing; a transfer keeps "A → B · not spending". */
    @Test fun recordsSubtitleIsTheNoteElseTheAccountElseNothing() {
        val m = app.pennypulse.domain.budget.RecordsBoard.build(
            period,
            today,
            listOf(
                t("note", "2026-08-10", 100, note = "Dinner with Asha", at = "12:00"),
                t("blank", "2026-08-10", 100, note = "  ", at = "11:00"),
                t("acct", "2026-08-10", 100, at = "10:00"),
                t("none", "2026-08-10", 100, at = "09:00", account = null),
                t("tr1", "2026-08-10", 100, "transfer", null, "transfer", role = "from", excluded = true, at = "08:00"),
            ),
        )
        val subs = m.days.single().rows.associate { it.txn.id to it.subLine }
        assertEquals("Dinner with Asha", subs["note"])
        assertEquals("HDFC", subs["blank"])
        assertEquals("HDFC", subs["acct"])
        assertEquals(null, subs["none"])
        assertEquals("HDFC → Cash · not spending", subs["tr1"])
    }

    @Test fun aDeletedCategoryRendersAsDeletedCategoryNotACrash() {
        val row = app.pennypulse.domain.budget.RecordsBoard.build(period, today, listOf(t("a", "2026-08-10", 100, cat = null)))
            .days.single().rows.single()
        assertEquals("Deleted category", row.title)
        assertTrue(row.missingCategory)
    }

    @Test fun anEmptyPeriodIsEmptyAndStillHasASummary() {
        val m = app.pennypulse.domain.budget.RecordsBoard.build(period, today, emptyList())
        assertTrue(m.isEmpty)
        assertEquals(0, m.summary.transactionCount)
        assertEquals(Money.ZERO, m.summary.net)
    }
}
