package app.pennypulse.rules

import app.pennypulse.domain.rules.AmountStat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A3: median + median absolute deviation, recent entries weigh more (half-life 90 days), whole numbers only. */
class RobustStatsTest {
    @Test fun aWeightHalvesEveryNinetyDays() {
        val today = RobustStats.weight(0)
        assertEquals(today / 2, RobustStats.weight(90))
        assertEquals(today / 4, RobustStats.weight(180))
        assertTrue(RobustStats.weight(45) in (today / 2 + 1) until today)
        assertEquals(today, RobustStats.weight(-3), "a future date counts as today")
        assertEquals(1, RobustStats.weight(100_000), "very old entries still count, a little")
    }

    @Test fun oneOutlierDoesNotMoveTheMedianOrTheSpread() {
        val w = RobustStats.weight(0)
        val stat = RobustStats.summarize(listOf(24_000L, 25_000L, 23_000L, 24_000L, 240_000L).map { it to w })
        assertEquals(AmountStat(medianMinor = 24_000, spreadMinor = 1_000, count = 5), stat)
    }

    @Test fun recentPricesWinOverOldOnes() {
        // Three old entries at ₹30 and two this month at ₹40: the weighted median follows the recent price (FC-39).
        val old = RobustStats.weight(365)
        val recent = RobustStats.weight(5)
        val stat = RobustStats.summarize(listOf(3_000L to old, 3_000L to old, 3_000L to old, 4_000L to recent, 4_000L to recent))
        assertEquals(4_000, stat?.medianMinor)
        assertEquals(5, stat?.count)
    }

    @Test fun nothingToSummarise() = assertNull(RobustStats.summarize(emptyList()))
}
