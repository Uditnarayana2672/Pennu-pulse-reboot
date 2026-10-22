package app.pennypulse.domain

import app.pennypulse.domain.analysis.AccountTotal
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.CategoryTotal
import app.pennypulse.domain.analysis.DayTotal
import app.pennypulse.domain.analysis.Label
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnalysisMathTest {
    private fun label(id: String?) = Label(id.orEmpty().replaceFirstChar { it.uppercase() }, "tabler:dots")

    private fun totals(vararg pairs: Pair<String?, Long>) = pairs.map { CategoryTotal(it.first, Money(it.second)) }

    private fun period(
        start: String,
        end: String,
    ) = PeriodSpan("p", LocalDate.parse(start), LocalDate.parse(end))

    @Test fun anEmptyPeriodHasNoSharesNoSlicesAndAZeroTotal() {
        val r = AnalysisMath.rollup(emptyList(), ::label)
        assertTrue(r.isEmpty)
        assertTrue(r.shares.isEmpty() && r.slices.isEmpty())
        assertEquals(emptyList(), AnalysisMath.hundredths(emptyList()))
        assertEquals(listOf(0, 0), AnalysisMath.hundredths(listOf(0, 0)))
    }

    @Test fun aSingleCategoryIsExactlyOneHundredPercent() {
        val r = AnalysisMath.rollup(totals("food" to 12_345), ::label)
        assertEquals(listOf(10_000), r.shares.map { it.hundredths })
        assertEquals(1, r.slices.size)
    }

    @Test fun twoEqualCategoriesOnAnOddTotalStillSumToExactlyOneHundredPercent() {
        val r = AnalysisMath.rollup(totals("a" to 5_001, "b" to 5_001, "c" to 1), ::label)
        assertEquals(10_000, r.shares.sumOf { it.hundredths })
        val pair = AnalysisMath.hundredths(listOf(1, 1)) // an odd total split in two
        assertEquals(10_000, pair.sum())
        assertEquals(listOf(5_000, 5_000), AnalysisMath.hundredths(listOf(50, 50)))
    }

    @Test fun largestRemainderGivesTheLeftoverToTheBiggestFraction() {
        // 1/3 each: floors are 3333 x3 = 9999, one hundredth is left and goes to the first of the tied remainders.
        assertEquals(listOf(3_334, 3_333, 3_333), AnalysisMath.hundredths(listOf(10, 10, 10)))
        // 2/3 vs 1/3 exactly.
        assertEquals(listOf(6_667, 3_333), AnalysisMath.hundredths(listOf(200, 100)))
    }

    @Test fun twentyCategoriesShowEightSlicesAndOtherTwelve() {
        val r = AnalysisMath.rollup(totals(*(1..20).map { "c$it" to (it * 1_000L) }.toTypedArray()), ::label)
        assertEquals(20, r.shares.size)
        assertEquals(9, r.slices.size)
        val other = r.slices.last()
        assertTrue(other.isOther)
        assertEquals(12, other.otherCount)
        assertEquals(r.shares.drop(8).sumOf { it.amount.minor }, other.amount.minor)
        assertEquals(10_000, r.slices.sumOf { it.hundredths })
        assertEquals("C20", r.shares.first().name)
    }

    @Test fun ranksByAmountDescendingAndBreaksTiesByName() {
        val r = AnalysisMath.rollup(totals("zeta" to 100, "alpha" to 100, "mid" to 300), ::label)
        assertEquals(listOf("Mid", "Alpha", "Zeta"), r.shares.map { it.name })
    }

    @Test fun rowsThatResolveToTheSameCategoryAreSummedOnce() {
        val r = AnalysisMath.rollup(totals("food" to 100, "food" to 250, null to 50), ::label)
        assertEquals(2, r.shares.size)
        assertEquals(350, r.shares.first().amount.minor)
        assertNull(r.shares.last().key)
    }

    @Test fun aThirtyOneDayPeriodHasOneValueForEveryDayIncludingZeroDays() {
        val p = period("2026-08-01", "2026-08-31")
        val s = AnalysisMath.daily(p, listOf(DayTotal(LocalDate.parse("2026-08-10"), Money(500))))
        assertEquals(31, s.size)
        assertEquals(500, s[9].amount.minor)
        assertEquals(500, s.sumOf { it.amount.minor })
        assertEquals(30, s.count { it.amount.isZero })
    }

    @Test fun aTwentyEightDayPeriodLaysOutAsFourFullWeeks() {
        val s = AnalysisMath.daily(period("2026-02-01", "2026-02-28"), emptyList()) // 1 Feb 2026 is a Sunday
        val cells = AnalysisMath.calendar(s)
        assertEquals(28, s.size)
        assertEquals(28, cells.size)
        assertEquals(LocalDate.parse("2026-02-01"), cells.first().day)
    }

    @Test fun aPeriodThatStraddlesTwoMonthsMarksTheMonthChange() {
        val s = AnalysisMath.daily(period("2026-07-28", "2026-08-27"), emptyList())
        val cells = AnalysisMath.calendar(s)
        assertEquals(31, s.size)
        assertEquals(0, cells.size % 7)
        // 28 Jul 2026 is a Tuesday: two leading blanks (Sun, Mon).
        assertEquals(listOf(null, null), cells.take(2).map { it.day })
        assertEquals(listOf("2026-07-28", "2026-08-01"), cells.filter { it.showMonth }.map { it.day.toString() })
        assertTrue(cells.takeLast(cells.count { it.day == null } - 2).all { it.day == null })
    }

    @Test fun aDayWithNoSpendIsAnEmptyCellAndHeatIsRelativeToTheBusiestDay() {
        val s = AnalysisMath.daily(
            period("2026-08-01", "2026-08-05"),
            listOf(DayTotal(LocalDate.parse("2026-08-02"), Money(1_000)), DayTotal(LocalDate.parse("2026-08-03"), Money(100))),
        )
        val byDay = AnalysisMath.calendar(s).filter { it.day != null }.associate { it.day!!.dayOfMonth to it.intensity }
        assertEquals(0, byDay.getValue(1))
        assertEquals(5, byDay.getValue(2))
        assertEquals(1, byDay.getValue(3))
        assertFalse(AnalysisMath.intensity(0, 1_000) > 0)
        assertEquals(5, AnalysisMath.intensity(1_000, 1_000))
        assertEquals(1, AnalysisMath.intensity(1, 1_000))
    }

    @Test fun accountsKeepNoAccountLastAndSkipEmptyOnes() {
        val rows = AnalysisMath.accountRows(
            listOf(
                AccountTotal(null, Money(900), Money.ZERO),
                AccountTotal("bank", Money(100), Money(50)),
                AccountTotal("idle", Money.ZERO, Money.ZERO),
                AccountTotal("cash", Money(500), Money.ZERO),
            ),
            ::label,
        )
        assertEquals(listOf("Cash", "Bank", ""), rows.map { it.name })
    }

    @Test fun axisTicksAreRoundNumbersThatCoverTheMaximum() {
        assertEquals(listOf(0L, 50_000L, 100_000L, 150_000L), AnalysisMath.niceTicks(120_000, 4)) // ₹0, 500, 1,000, 1,500
        assertEquals(listOf(0L, 100L, 200L, 300L), AnalysisMath.niceTicks(0, 4)) // nothing recorded: a ₹1 step, never zero
        val ticks = AnalysisMath.niceTicks(13_149_046, 5)
        assertTrue(ticks.last() >= 13_149_046)
        assertEquals(ticks.size, 5)
    }

    @Test fun abbreviationsKeepACellShort() {
        assertEquals("950", AnalysisMath.abbreviate(Money(95_000)))
        assertEquals("12.4k", AnalysisMath.abbreviate(Money(1_249_900)))
        assertEquals("1k", AnalysisMath.abbreviate(Money(100_000)))
        assertEquals("1.2L", AnalysisMath.abbreviate(Money(12_500_000)))
        assertEquals("3.4Cr", AnalysisMath.abbreviate(Money(3_450_000_000)))
        assertEquals("0", AnalysisMath.abbreviate(Money.ZERO))
    }
}
