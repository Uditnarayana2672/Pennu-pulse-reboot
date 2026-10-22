package app.pennypulse.domain

import app.pennypulse.domain.budget.FlexInput
import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.budget.SafeToSpend
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SafeToSpendTodayTest {
    private val period = PeriodSpan("p", LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-30"))
    private val clock = PaceCalculator.clock(period, LocalDate.parse("2026-10-11")) // day 11 of 30, 20 days left incl. today

    private fun input(spent: Long, today: Long) = FlexInput(Money(30_000_00), Money(spent), Money(today), committed = false)

    @Test
    fun spendingTodayDoesNotMoveTheAllowanceItIsShownAgainstIt() {
        val before = SafeToSpend.compute(listOf(input(spent = 8_000_00, today = 0)), clock)
        val after = SafeToSpend.compute(listOf(input(spent = 8_400_00, today = 400_00)), clock)
        assertEquals(before.displayed, after.displayed)
        assertEquals(Money(400_00), after.spentToday)
        assertEquals(after.displayed - Money(400_00), after.leftToday)
    }

    @Test
    fun overspendingYesterdayShrinksTodaysAllowance() {
        val onPace = SafeToSpend.compute(listOf(input(spent = 8_000_00, today = 0)), clock)
        val overspent = SafeToSpend.compute(listOf(input(spent = 12_000_00, today = 0)), clock)
        assertTrue(overspent.displayed < onPace.displayed)
    }

    @Test
    fun leftTodayGoesNegativeWhenTodayExceedsTheAllowance() {
        val r = SafeToSpend.compute(listOf(input(spent = 9_000_00, today = 2_000_00)), clock)
        assertTrue(r.leftToday.isNegative)
    }
}
