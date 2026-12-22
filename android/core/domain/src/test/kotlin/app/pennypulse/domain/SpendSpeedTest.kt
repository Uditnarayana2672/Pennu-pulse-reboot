package app.pennypulse.domain

import app.pennypulse.domain.analysis.SpendSpeed
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The "Moving too fast" track: a 30-day month looked at on its 10th day. */
class SpendSpeedTest {
    private val period = PeriodSpan("p", LocalDate.parse("2026-09-01"), LocalDate.parse("2026-09-30"))
    private val today = LocalDate.parse("2026-09-10")

    private fun limit(name: String, lim: Long, spent: Long, flexibility: Int = 3) =
        BoardLimit(name, name, "i", Bucket.WANTS, flexibility, Money(lim), Money.ZERO, Money(spent), RolloverMode.NONE)

    private fun track(vararg limits: BoardLimit, on: LocalDate = today) = SpendSpeed.track(
        BudgetBoardBuilder.build(period, on, Money(10_000_000), BucketPercentages(50, 30, 20, 0), limits.toList(), emptyList(), false),
        period,
        on,
    )

    @Test fun aLimitUsedForTwentyDaysByTheTenthIsTenDaysAhead() {
        val lane = assertNotNull(track(limit("Food", 300_000, 200_000))).lanes.single()
        assertEquals(LocalDate.parse("2026-09-20"), lane.lastsUntil)
        assertEquals(10, lane.daysAhead)
        assertEquals(LocalDate.parse("2026-09-15"), lane.runsOutOn) // 200 a day against 1,000 left
        assertEquals(Money(100_000 / 21), lane.perDay)
        assertNull(lane.over)
    }

    @Test fun anOverspentLimitStandsAtTheFinishWithNothingLeft() {
        val lane = assertNotNull(track(limit("Food", 100_000, 130_000))).lanes.single()
        assertEquals(Percent(1000), lane.position)
        assertEquals(Money(30_000), lane.over)
        assertEquals(Money.ZERO, lane.perDay)
        assertNull(lane.runsOutOn)
    }

    @Test fun fastestComesFirstAndAtMostFiveRun() {
        val limits = (1..7).map { limit("c$it", 100_000, 40_000L + it * 5_000) }.toTypedArray()
        assertEquals(listOf("c7", "c6", "c5", "c4", "c3"), assertNotNull(track(*limits)).lanes.map { it.name })
    }

    @Test fun onPaceCommittedAndLessThanADayAheadAreLeftOut() =
        assertNull(track(limit("Even", 300_000, 100_000), limit("Rent", 100_000, 100_000, flexibility = 1), limit("Hair", 300_000, 101_000)))

    @Test fun onlyTheRunningPeriodHasARace() = assertNull(track(limit("Food", 100_000, 90_000), on = LocalDate.parse("2026-10-02")))
}
