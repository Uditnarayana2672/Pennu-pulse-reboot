package app.pennypulse.domain

import app.pennypulse.domain.budget.FlexInput
import app.pennypulse.domain.budget.Forecast
import app.pennypulse.domain.budget.ForecastStatus
import app.pennypulse.domain.budget.HomeMath
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.budget.SafeToSpend
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.records.RecordRow
import app.pennypulse.domain.records.RecordTxn
import app.pennypulse.domain.records.RecordsBuilder
import app.pennypulse.domain.records.TxnActions
import app.pennypulse.domain.records.TxnDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Golden figures from the comp's seed scenario on AS_OF 2026-08-11 (S-HO-3, -4, -7, -8). */
class HomeGoldenTest {
    private val clock = PaceCalculator.clock(Seed.p1, Seed.asOf)
    private val spent = Seed.spentByCategory()

    private fun inputs() = Seed.cats.map {
        FlexInput(
            Money(Seed.limits.getValue(it.key)),
            spent[it.key] ?: Money.ZERO,
            committed = it.flex == 1 || it.bucket == Bucket.DEBT || it.bucket == Bucket.EXCLUDED,
        )
    }

    @Test fun safeToSpendOnTheSeedDayIs209WithA487Baseline() {
        val r = SafeToSpend.compute(inputs(), clock)
        assertEquals("₹209", app.pennypulse.domain.money.MoneyFormatter.formatRounded(r.displayed))
        assertEquals("₹487", app.pennypulse.domain.money.MoneyFormatter.formatRounded(r.baseline))
        assertFalse(r.capApplied)
    }

    @Test fun theSeedDayIs4719BehindPace() {
        val r = SafeToSpend.compute(inputs(), clock)
        assertTrue(r.ahead.isNegative)
        assertEquals(4719, (r.ahead.abs().minor + 50) / 100)
    }

    @Test fun rentIsCommittedSoItNeverEntersTheFlexibleTotal() {
        val r = SafeToSpend.compute(inputs(), clock)
        val all = Seed.limits.values.sum()
        assertEquals(all - Seed.limits.getValue("rent"), r.flexibleTotal.minor)
    }

    @Test fun safeToSpendIsCappedAtOneAndAHalfTimesBaseline() {
        // Nothing spent, last day: everything left would be offered in one day without the cap.
        val last = PaceCalculator.clock(Seed.p1, Seed.p1.endsOn)
        val r = SafeToSpend.compute(listOf(FlexInput(Money(3_100_000), Money.ZERO, committed = false)), last)
        assertTrue(r.capApplied)
        assertEquals(Money(100_000 * 3 / 2), r.displayed)
        assertEquals(Money(150_000), r.cap)
        assertTrue(r.uncapped > r.displayed)
    }

    @Test fun overspentCategoriesNeverMakeSafeToSpendNegative() {
        val r = SafeToSpend.compute(listOf(FlexInput(Money(1_000), Money(5_000), committed = false)), clock)
        assertEquals(Money.ZERO, r.displayed)
    }

    @Test fun forecastProjectsTheSeedSpendTo36834() {
        val total = Money(spent.values.sumOf { it.minor })
        val f = Forecast.compute(total, Money(Seed.limits.values.sum()), clock)
        assertEquals(36834, (f.projected.minor + 50) / 100)
        assertEquals(0, f.daysUntilReady)
    }

    @Test fun forecastStatusIsOnTrackWithinTwoPercent() {
        val c = PaceCalculator.clock(PeriodSpan("p", d("2026-08-01"), d("2026-08-10")), d("2026-08-05"))
        assertEquals(ForecastStatus.OnTrack, Forecast.compute(Money(51_000), Money(100_000), c).status) // projects 102,000
        assertEquals(ForecastStatus.OverBudget, Forecast.compute(Money(52_000), Money(100_000), c).status)
        assertEquals(ForecastStatus.UnderBudget, Forecast.compute(Money(40_000), Money(100_000), c).status)
    }

    @Test fun forecastNeedsFiveDays() {
        val c = PaceCalculator.clock(Seed.p1, d("2026-07-30"))
        assertEquals(2, Forecast.compute(Money(100), Money(1_000), c).daysUntilReady)
    }

    @Test fun homeStatesInOrder() {
        val early = PaceCalculator.clock(Seed.p1, d("2026-07-30"))
        assertEquals(HomeState.NoBudget, HomeMath.state(false, Money(100), clock))
        assertEquals(HomeState.NoTransactions, HomeMath.state(true, Money.ZERO, clock))
        assertEquals(HomeState.InsufficientData, HomeMath.state(true, Money(100), early))
        assertEquals(HomeState.Ready, HomeMath.state(true, Money(100), clock))
    }

    @Test fun movingTooFastListsAtMostThreeLargestGapFirst() {
        val entries = Seed.cats.map { Triple(it.key, Money(Seed.limits.getValue(it.key)), spent[it.key] ?: Money.ZERO) }
        val risk = HomeMath.atRisk(entries, clock)
        assertTrue(risk.size <= 3)
        assertEquals(risk.sortedByDescending { it.gap }, risk)
        assertTrue(risk.all { it.gap.tenths > 0 })
    }

    @Test fun anOverspentCategoryReportsHowFarOverAndZeroDaysToBreach() {
        val r = HomeMath.atRisk(listOf(Triple("x", Money(1_000), Money(1_500))), clock).single()
        assertEquals(Money(500), r.overBy)
        assertEquals(0, r.daysToBreach)
    }

    @Test fun anUntouchedCategoryIsNeverAtRisk() {
        assertTrue(HomeMath.atRisk(listOf(Triple("x", Money(1_000), Money.ZERO)), clock).isEmpty())
    }
}

class RecordsBuilderTest {
    private val period = Seed.p1
    private val today = Seed.asOf

    private fun txn(
        id: String,
        on: String,
        amount: Long,
        dir: TxnDirection = TxnDirection.OUT,
        created: String = on,
        cat: String? = "Food",
        role: String? = null,
        excluded: Boolean = dir == TxnDirection.TRANSFER,
        merchant: String? = null,
        why: String? = null,
        note: String? = null,
        source: String = if (dir == TxnDirection.TRANSFER) "transfer" else "manual",
        at: String = "${created}T10:00:00Z",
    ) = RecordTxn(
        id, dir, Money(amount), d(on), d(created), at, source, excluded, cat?.let { "c-$it" }, cat, "tabler:x", merchant, why, note,
        accountName = if (role == "to") "Cash" else "HDFC", transferRole = role, peerAccountName = if (role == "from") "Cash" else "HDFC",
    )

    @Test fun daysAreNewestFirstAndTodayIsFlagged() {
        val m = RecordsBuilder.build(period, today, listOf(txn("a", "2026-08-09", 100), txn("b", "2026-08-11", 200), txn("c", "2026-08-10", 300)))
        assertEquals(listOf(d("2026-08-11"), d("2026-08-10"), d("2026-08-09")), m.days.map { it.date })
        assertTrue(m.days.first().isToday)
        assertEquals("Tue 11 Aug", m.days.first().label)
    }

    @Test fun rowsInADayAreNewestCreatedFirst() {
        val m = RecordsBuilder.build(
            period,
            today,
            listOf(txn("old", "2026-08-11", 1, at = "2026-08-11T08:00:00Z"), txn("new", "2026-08-11", 2, at = "2026-08-11T09:00:00Z")),
        )
        assertEquals(listOf("new", "old"), m.days.single().rows.map { it.id })
    }

    @Test fun aTransferShowsOnceAsItsOutgoingLegAndNeverCountsInAnyTotal() {
        val m = RecordsBuilder.build(
            period,
            today,
            listOf(
                txn("t1", "2026-08-11", 5_000, TxnDirection.TRANSFER, cat = null, role = "from"),
                txn("t2", "2026-08-11", 5_000, TxnDirection.TRANSFER, cat = null, role = "to"),
                txn("e", "2026-08-11", 1_000),
            ),
        )
        val day = m.days.single()
        assertEquals(2, day.rows.size)
        val t = assertIs<RecordRow.Transfer>(day.rows.first { it.id == "t1" })
        assertEquals("HDFC", t.from)
        assertEquals("Cash", t.to)
        assertEquals(Money(1_000), day.expense)
        assertEquals(Money(1_000), m.summary.expense)
        assertEquals(2, m.summary.count)
    }

    @Test fun summaryExcludesExcludedRowsAndNetsIncomeAgainstExpense() {
        val m = RecordsBuilder.build(
            period,
            today,
            listOf(
                txn("i", "2026-07-28", 2_625_000, TxnDirection.IN, cat = "Salary"),
                txn("e", "2026-08-01", 100_000),
                txn("x", "2026-08-01", 7, excluded = true),
            ),
        )
        assertEquals(Money(100_000), m.summary.expense)
        assertEquals(Money(2_625_000), m.summary.income)
        assertEquals(Money(2_525_000), m.summary.net)
    }

    @Test fun dayTotalsUseTheTrueMinusAndThreeSpaces() {
        val m = RecordsBuilder.build(period, today, listOf(txn("e", "2026-08-11", 124_000), txn("i", "2026-08-11", 50, TxnDirection.IN)))
        assertEquals("−₹1,240   +₹0.50", m.days.single().totals)
    }

    @Test fun loggedDaysCountCreationDaysOfManualEntriesAgainstDaysSoFar() {
        val m = RecordsBuilder.build(
            period,
            today,
            listOf(txn("a", "2026-08-01", 1, created = "2026-08-02"), txn("b", "2026-08-02", 1), txn("c", "2026-08-03", 1, created = "2026-08-05")),
        )
        assertEquals(2, m.summary.loggedDays)
        assertEquals(15, m.summary.daysSoFar)
    }

    @Test fun aClosedPeriodCountsEveryDay() {
        val m = RecordsBuilder.build(Seed.p0, today, emptyList())
        assertEquals(Seed.p0.lengthInDays, m.summary.daysSoFar)
        assertTrue(m.isEmpty)
    }

    @Test fun aHardDeletedCategoryRendersWithANullNameNotACrash() {
        val m = RecordsBuilder.build(period, today, listOf(txn("a", "2026-08-11", 1, cat = null)))
        val e = assertIs<RecordRow.Entry>(m.days.single().rows.single())
        assertNull(e.categoryName)
    }

    @Test fun subLineJoinsMerchantWhyNoteAndIsNullWhenEmpty() {
        assertEquals("Swiggy · impulse · late", RecordsBuilder.subLine("Swiggy", "impulse", "late"))
        assertEquals("note", RecordsBuilder.subLine(" ", null, "note"))
        assertNull(RecordsBuilder.subLine(null, "", null))
    }

    @Test fun netIsSignedLikeTheRows() {
        assertEquals("−₹500", RecordsBuilder.net(Money(-50_000)))
        assertEquals("₹500", RecordsBuilder.net(Money(50_000)))
        assertEquals("−₹2.50", RecordsBuilder.signed(Money(250), income = false))
    }

    @Test fun duplicatingATransferIsNeverOffered() {
        assertFalse(TxnActions.canDuplicate(TxnDirection.TRANSFER))
        assertTrue(TxnActions.canDuplicate(TxnDirection.OUT))
        assertTrue(TxnActions.canDuplicate(TxnDirection.IN))
    }
}

class HomeBuilderTest {
    private fun streak(today: String, vararg logged: String) =
        (
            app.pennypulse.domain.streak.StreakCalculator(clockAt(today)).evaluate(logged.map(::d).toSet(), null, d(today))
                as app.pennypulse.domain.streak.StreakEvaluation.Evaluated
            ).snapshot

    private val seedLimits = Seed.cats.map {
        app.pennypulse.domain.home.HomeLimit(
            it.key,
            it.key,
            "i",
            it.bucket,
            it.flex,
            Money(Seed.limits.getValue(it.key)),
            Seed.spentByCategory()[it.key] ?: Money.ZERO,
        )
    }
    private val spentTotal = Money(Seed.spentByCategory().values.sumOf { it.minor })

    private fun build(today: String, spent: Money = spentTotal, limits: List<app.pennypulse.domain.home.HomeLimit> = seedLimits, vararg logged: String) =
        app.pennypulse.domain.home.HomeBuilder.build(Seed.p1, d(today), limits, spent, streak(today, *logged))

    @Test fun noLimitsIsNoBudget() {
        val m = build("2026-08-11", limits = emptyList())
        assertEquals(HomeState.NoBudget, m.state)
        assertNull(m.safeToSpend)
        assertNull(m.nudge)
    }

    @Test fun theSeedDayIsReadyAndOverPaceWithAForecast() {
        val m = build("2026-08-11", logged = Seed.createdDates().map { it.toString() }.toTypedArray())
        assertEquals(HomeState.Ready, m.state)
        assertTrue(m.overPace)
        assertEquals(36834, (m.forecast!!.projected.minor + 50) / 100)
        assertTrue(m.atRisk.size in 1..3)
    }

    @Test fun nothingSpentIsNoTransactionsWithNoNudgeAndNoForecast() {
        val m = build("2026-08-11", spent = Money.ZERO)
        assertEquals(HomeState.NoTransactions, m.state)
        assertNull(m.nudge)
        assertNull(m.forecast)
        assertTrue(m.atRisk.isEmpty())
    }

    @Test fun beforeFiveDaysTheForecastIsHiddenAndCountsDown() {
        val m = build("2026-07-30", spent = Money(1_000))
        assertEquals(HomeState.InsufficientData, m.state)
        assertNull(m.forecast)
        assertEquals(2, m.forecastDaysToGo)
    }

    @Test fun theNudgeShowsTheStreakWhenNothingIsLoggedToday() {
        val m = build("2026-08-11", logged = arrayOf("2026-08-09", "2026-08-10"))
        assertEquals(app.pennypulse.domain.home.LogNudge(2, freezeAvailable = false), m.nudge)
        assertFalse(m.catchUp)
    }

    @Test fun loggingTodayHidesTheNudge() {
        assertNull(build("2026-08-11", logged = arrayOf("2026-08-10", "2026-08-11")).nudge)
    }

    @Test fun exactlyOneMissedDayOffersTheCatchUpAndSaysAFreezeIsAvailable() {
        val m = build("2026-08-11", logged = arrayOf("2026-08-08", "2026-08-09"))
        assertTrue(m.catchUp)
        assertTrue(m.nudge!!.freezeAvailable)
    }

    @Test fun twoMissedDaysOfferNoCatchUp() {
        assertFalse(build("2026-08-11", logged = arrayOf("2026-08-08")).catchUp)
    }

    @Test fun committedLimitsAreRentDebtAndExcluded() {
        val l = seedLimits.first()
        assertTrue(l.copy(flexibility = 1).committed)
        assertTrue(l.copy(bucket = Bucket.DEBT).committed)
        assertTrue(l.copy(bucket = Bucket.EXCLUDED).committed)
        assertFalse(l.copy(flexibility = 3, bucket = Bucket.WANTS).committed)
    }
}
