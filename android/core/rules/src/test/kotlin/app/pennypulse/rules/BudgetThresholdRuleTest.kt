package app.pennypulse.rules

import app.pennypulse.domain.event.TransactionSaved
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.rules.CategoryUse
import app.pennypulse.domain.rules.ThresholdMemory
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

val TODAY: LocalDate = LocalDate.of(2026, 8, 11)

fun saved(
    id: String = "t1",
    amount: Long = 10_000,
    category: String? = "food",
    direction: TxnDirection = TxnDirection.OUT,
    channel: Channel = Channel.MANUAL,
    isEdit: Boolean = false,
    isBackfill: Boolean = false,
) = TransactionSaved(id, direction, amount, category, null, channel, isEdit, isBackfill, TODAY)

fun ctx(event: TransactionSaved = saved(), session: SessionState = SessionState(1, false)) = PostLogContext(event, TODAY, session)

/** A5 for B2 (LLD 06 §4, FC-41), written from the spec: crossing, not crossing, limit changed mid-period, no limit. */
class BudgetThresholdRuleTest {
    private val clock = Clock.fixed(Instant.parse("2026-08-11T06:00:00Z"), ZoneOffset.UTC)

    private class Memory : ThresholdMemory {
        val claimed = mutableListOf<Triple<String, String, Int>>()

        override suspend fun claim(categoryId: String, periodId: String, threshold: Int, at: Instant): Boolean =
            Triple(categoryId, periodId, threshold).let { if (it in claimed) false else claimed.add(it) }
    }

    private var use: CategoryUse? = null
    private val memory = Memory()
    private var thresholds = BudgetWarningLimits.DEFAULT

    private fun rule() = BudgetThresholdRule({ use }, memory, { thresholds }, clock)

    /** A Food limit of ₹1,000 (100,000 minor) with [after] spent once this save of [amount] is in. */
    private fun food(after: Long, limit: Long = 100_000, period: String = "p1") = CategoryUse(period, "Food", limit, after).also { use = it }

    private suspend fun fire(amount: Long) = rule().evaluate(ctx(saved(amount = amount)))

    @Test fun crossingEightyPercentWarns() = runTest {
        food(after = 82_000)
        assertEquals(PostLogCard.Warning("Food", percent = 82, threshold = 80), fire(12_000))
    }

    @Test fun landingExactlyOnTheLineCountsAsCrossing() = runTest {
        food(after = 80_000)
        assertEquals(PostLogCard.Warning("Food", 80, 80), fire(5_000))
    }

    @Test fun justUnderTheLineDoesNot() = runTest {
        food(after = 79_999)
        assertNull(fire(5_000))
        assertEquals(emptyList(), memory.claimed)
    }

    @Test fun aLaterEntryPastTheLineStaysQuiet() = runTest {
        food(after = 85_000)
        assertNull(fire(3_000)) // 82% -> 85%: already over 80
        food(after = 95_000)
        assertNull(fire(10_000))
        assertEquals(emptyList(), memory.claimed)
    }

    @Test fun crossingOneHundredWarnsAgainBecauseItIsAnotherThreshold() = runTest {
        food(after = 82_000)
        fire(12_000)
        food(after = 105_000)
        assertEquals(PostLogCard.Warning("Food", 105, 100), fire(15_000))
    }

    @Test fun oneSaveCrossingBothShowsTheHigherAndRemembersBoth() = runTest {
        food(after = 110_000)
        assertEquals(PostLogCard.Warning("Food", 110, 100), fire(60_000))
        assertEquals(listOf(80, 100), memory.claimed.map { it.third })
    }

    @Test fun aCrossingNeverFiresTwiceInAPeriod() = runTest {
        food(after = 82_000)
        assertEquals(PostLogCard.Warning("Food", 82, 80), fire(12_000))
        assertNull(fire(12_000), "the same crossing again, e.g. the entry was deleted and re-added")
        food(after = 82_000, period = "p2")
        assertEquals(PostLogCard.Warning("Food", 82, 80), fire(12_000), "a new period starts clean")
    }

    @Test fun aLimitRaisedMidPeriodCannotFireTheSameThresholdTwice() = runTest {
        food(after = 82_000) // 82% of ₹1,000
        assertEquals(PostLogCard.Warning("Food", 82, 80), fire(12_000))
        // The limit doubles to ₹2,000; later spending crosses 80% of the new limit, but 80 was already warned for this period.
        food(after = 164_000, limit = 200_000)
        assertNull(fire(80_000))
    }

    @Test fun aLimitLoweredMidPeriodDoesNotWarnForSpendingAlreadyOverTheLine() = runTest {
        food(after = 45_000, limit = 50_000) // 90% of the new ₹500 limit, was 45% of the old one
        assertNull(fire(1_000))
    }

    @Test fun noLimitNoWarning() = runTest {
        use = null
        assertNull(fire(12_000))
        food(after = 82_000, limit = 0)
        assertNull(fire(12_000))
    }

    @Test fun onlyAnExpenseWithACategoryCanWarn() = runTest {
        food(after = 82_000)
        assertNull(rule().evaluate(ctx(saved(direction = TxnDirection.IN))))
        assertNull(rule().evaluate(ctx(saved(category = null))))
    }

    @Test fun thresholdsComeFromConfig() = runTest {
        thresholds = listOf(50)
        food(after = 55_000)
        assertEquals(PostLogCard.Warning("Food", 55, 50), fire(10_000))
    }
}
