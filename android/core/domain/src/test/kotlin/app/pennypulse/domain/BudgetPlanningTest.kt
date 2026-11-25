package app.pennypulse.domain

import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.budget.plan.Adjustment
import app.pennypulse.domain.budget.plan.BasisChoice
import app.pennypulse.domain.budget.plan.BudgetBasis
import app.pennypulse.domain.budget.plan.LimitSuggester
import app.pennypulse.domain.budget.plan.PlanCategory
import app.pennypulse.domain.budget.plan.PlanEntry
import app.pennypulse.domain.budget.plan.Reason
import app.pennypulse.domain.budget.plan.RecurringDetector
import app.pennypulse.domain.budget.plan.Strategy
import app.pennypulse.domain.budget.plan.Trend
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** LLD 22 §14.3 and BG-01..BG-09: the budget maths, with real values, no model and no floating point. */
class BudgetPlanningTest {
    private val aug = PeriodSpan("p1", LocalDate.parse("2026-08-01"), LocalDate.parse("2026-08-31"))
    private val sep = PeriodSpan("p2", LocalDate.parse("2026-09-01"), LocalDate.parse("2026-09-30"))
    private val oct = PeriodSpan("p3", LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31"))
    private val nov = PeriodSpan("p4", LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"))
    private val periods = listOf(aug, sep, oct, nov)
    private val today = LocalDate.parse("2026-11-18") // day 18 of 30
    private var n = 0

    private fun rupees(r: Long) = Money(r * 100)

    private fun entry(category: String, day: String, r: Long, note: String? = null) = PlanEntry("e${n++}", category, LocalDate.parse(day), rupees(r), note)

    private fun cat(
        id: String,
        bucket: Bucket = Bucket.WANTS,
        limit: Long? = null,
        fixed: Boolean = false,
        rollover: RolloverMode = RolloverMode.NONE,
        spentNow: Long = 0,
    ) = PlanCategory(id, id, bucket, rollover, limit?.let(::rupees), fixed, rupees(spentNow))

    private fun spread(category: String, period: PeriodSpan, count: Int, r: Long, note: String? = null) =
        (0 until count).map { entry(category, period.startsOn.plusDays(it.toLong() * 2).toString(), r, note) }

    @Test fun bg01AnUnfinishedPeriodIsProjectedFromTheDaysUsed() {
        val entries = spread("food", nov, 9, 1_000) // 9,000 in 17 days: entries on days 1..17
        val report = BudgetBasis.compute(BasisChoice.THIS_PERIOD, today, periods, entries, listOf(cat("food")), rupees(80_000))
        assertTrue(report.projected)
        assertEquals(18, report.daysUsed)
        assertEquals(30, report.daysTotal)
        assertEquals(rupees(15_000), report.rows.single().spent) // 9,000 x 30 / 18
    }

    @Test fun aFinishedBasisIsNotProjected() {
        val entries = spread("food", oct, 10, 800)
        val report = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, listOf(cat("food")), null)
        assertFalse(report.projected)
        assertEquals(rupees(8_000), report.rows.single().spent)
        assertNull(report.savings)
    }

    @Test fun bg04AOneOffMoreThanThreeTimesTheMedianIsSetAsideAndNotProjected() {
        val entries = spread("shop", oct, 5, 500) + entry("shop", "2026-10-20", 40_000, "phone")
        val row = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, listOf(cat("shop")), null).rows.single()
        assertEquals(rupees(2_500), row.spent)
        assertEquals(rupees(42_500), row.spentWithSpikes)
        assertEquals(listOf(rupees(40_000)), row.spikes.map { it.amount })
    }

    @Test fun fewerThanThreeEntriesNeverMakeASpike() {
        val spikes = BudgetBasis.spikesOf(listOf(entry("x", "2026-10-01", 100), entry("x", "2026-10-02", 90_000)))
        assertTrue(spikes.isEmpty())
    }

    @Test fun theAverageIsOverUpToThreeFinishedPeriodsAndTrendComparesToIt() {
        val entries = spread("food", aug, 6, 1_000) + spread("food", sep, 6, 1_000) + spread("food", oct, 6, 2_000)
        val row = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, listOf(cat("food")), null).rows.single()
        assertEquals(rupees(8_000), row.average3) // (6,000 + 6,000 + 12,000) / 3
        assertEquals(Trend.UP, row.trend)
    }

    @Test fun bg02UnderTenDaysOfDataIsThinData() {
        val entries = (1..9).map { entry("food", "2026-11-%02d".format(it), 100) }
        assertTrue(BudgetBasis.compute(BasisChoice.THIS_PERIOD, today, periods, entries, listOf(cat("food")), null).thinData)
        val more = entries + entry("food", "2026-11-10", 100)
        assertFalse(BudgetBasis.compute(BasisChoice.THIS_PERIOD, today, periods, more, listOf(cat("food")), null).thinData)
    }

    @Test fun recurringBillsAreDetectedAndMakeTheirCategoryFixed() {
        val rent = listOf(aug, sep, oct).map { entry("rent", it.startsOn.plusDays(1).toString(), 15_000, "Rent Nov") }
        val groceries = spread("groceries", aug, 3, 700) + spread("groceries", sep, 4, 900) + spread("groceries", oct, 3, 400)
        val found = RecurringDetector.detect(periods, rent + groceries)
        assertEquals(listOf("rent"), found.map { it.categoryId })
        assertEquals(setOf("rent"), RecurringDetector.fixedCategories(periods, rent + groceries))
    }

    @Test fun sameAsBasisRoundsToOneHundredBelowFiveThousandAndFiveHundredAbove() {
        val entries = spread("a", oct, 3, 1_030) + spread("b", oct, 4, 2_130) // a 3,090 -> 3,100; b 8,520 -> 8,500
        val cats = listOf(cat("a"), cat("b"))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        val out = LimitSuggester.suggest(Strategy.SAME_AS_BASIS, emptyList(), basis, cats)
        assertEquals(listOf(rupees(3_100), rupees(8_500)), out.rows.map { it.limit })
    }

    @Test fun trimOverspendBringsAnOverLimitCategoryBackToItsLimit() {
        val entries = spread("food", oct, 10, 1_500) + spread("fun", oct, 4, 500) // food 15,000 vs limit 10,000
        val cats = listOf(cat("food", limit = 10_000), cat("fun", limit = 4_000))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        val out = LimitSuggester.suggest(Strategy.TRIM_OVERSPEND, emptyList(), basis, cats).rows.associateBy { it.categoryId }
        assertEquals(rupees(10_000), out.getValue("food").limit)
        assertEquals(Reason.TRIMMED, out.getValue("food").reason)
        assertEquals(rupees(2_000), out.getValue("fun").limit) // under its limit: the basis
    }

    @Test fun averageUsesThePeriodAverage() {
        val entries = spread("food", aug, 4, 1_000) + spread("food", sep, 4, 2_000) + spread("food", oct, 4, 3_000)
        val cats = listOf(cat("food"))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        assertEquals(rupees(8_000), LimitSuggester.suggest(Strategy.AVERAGE, emptyList(), basis, cats).rows.single().limit)
    }

    @Test fun saveMoreCutsFlexibleCategoriesProportionallyAndLeavesFixedOnesAlone() {
        val entries = spread("rent", oct, 1, 20_000) + spread("food", oct, 10, 1_000) + spread("fun", oct, 10, 500)
        val cats = listOf(cat("rent", Bucket.NEEDS, fixed = true), cat("food"), cat("fun"))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        val out = LimitSuggester.suggest(Strategy.SAVE_MORE, listOf(Adjustment.SaveMore(rupees(3_000))), basis, cats)
        val rows = out.rows.associateBy { it.categoryId }
        assertEquals(rupees(20_000), rows.getValue("rent").limit)
        assertEquals(rupees(8_000), rows.getValue("food").limit) // 10,000 less two thirds of the 3,000
        assertEquals(rupees(4_000), rows.getValue("fun").limit)
        assertEquals(rupees(3_000), out.freed)
        assertEquals(rupees(0), out.shortfall)
    }

    @Test fun bg08SavingMoreThanTheFlexibleCategoriesHoldSaysHowMuchWasFreed() {
        val entries = spread("rent", oct, 1, 20_000) + spread("fun", oct, 4, 500)
        val cats = listOf(cat("rent", Bucket.NEEDS, fixed = true), cat("fun"))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        val out = LimitSuggester.suggest(Strategy.SAVE_MORE, listOf(Adjustment.SaveMore(rupees(9_000))), basis, cats)
        assertEquals(rupees(2_000), out.freed)
        assertEquals(rupees(7_000), out.shortfall)
        assertEquals(rupees(0), out.rows.first { it.categoryId == "fun" }.limit)
    }

    @Test fun bg05ATotalAboveIncomeScalesOnlyTheFlexibleCategories() {
        val entries = spread("rent", oct, 1, 30_000) + spread("food", oct, 10, 3_000) + spread("fun", oct, 10, 2_000)
        val cats = listOf(cat("rent", Bucket.NEEDS, fixed = true), cat("food"), cat("fun"))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, rupees(60_000))
        val out = LimitSuggester.suggest(Strategy.SAME_AS_BASIS, emptyList(), basis, cats, savingsGoal = rupees(5_000))
        assertTrue(out.scaledToIncome)
        assertTrue(out.total.minor <= rupees(55_000).minor)
        assertEquals(rupees(30_000), out.rows.first { it.categoryId == "rent" }.limit)
        assertTrue(out.rows.filter { it.categoryId != "rent" }.all { it.reason == Reason.SCALED_TO_INCOME })
    }

    @Test fun excludedBucketAndCategoriesWithoutHistoryGetNoLimit() {
        val entries = spread("food", oct, 4, 500)
        val cats = listOf(cat("food"), cat("transfers", Bucket.EXCLUDED), cat("newcat"))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        val out = LimitSuggester.suggest(Strategy.SAME_AS_BASIS, emptyList(), basis, cats)
        assertEquals(listOf("food"), out.rows.map { it.categoryId })
        assertEquals(listOf("newcat"), out.noHistory)
    }

    @Test fun aLimitIsNeverBelowWhatIsAlreadySpentInTheTargetPeriod() {
        val entries = spread("food", oct, 2, 500)
        val cats = listOf(cat("food", spentNow = 4_230))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        val row = LimitSuggester.suggest(Strategy.SAME_AS_BASIS, emptyList(), basis, cats).rows.single()
        assertEquals(rupees(4_300), row.limit)
        assertEquals(Reason.SPENT_FLOOR, row.reason)
    }

    @Test fun bg09ACarryOverCategoryKeepsItsCurrentLimit() {
        val entries = spread("travel", oct, 3, 700)
        val cats = listOf(cat("travel", limit = 5_000, rollover = RolloverMode.CARRY))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        val row = LimitSuggester.suggest(Strategy.SAME_AS_BASIS, emptyList(), basis, cats).rows.single()
        assertEquals(rupees(5_000), row.limit)
        assertEquals(Reason.ROLLOVER_KEPT, row.reason)
    }

    @Test fun cutAndKeepAdjustmentsApplyToTheirCategoryOnly() {
        val entries = spread("food", oct, 10, 1_000) + spread("fun", oct, 10, 1_000)
        val cats = listOf(cat("food", limit = 9_000), cat("fun", limit = 9_000))
        val basis = BudgetBasis.compute(BasisChoice.LAST_PERIOD, today, periods, entries, cats, null)
        val rows = LimitSuggester.suggest(
            Strategy.SAME_AS_BASIS,
            listOf(Adjustment.Cut("food", 20), Adjustment.Keep("fun")),
            basis,
            cats,
        ).rows.associateBy { it.categoryId }
        assertEquals(rupees(8_000), rows.getValue("food").limit)
        assertEquals(rupees(9_000), rows.getValue("fun").limit)
    }
}
