package app.pennypulse.domain.accounts

import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class AccountBalanceCalculatorTest {
    private val at = Instant.parse("2026-10-12T10:00:00Z")

    @Test fun transfersAndSpendingMoveMoney() {
        val rows =
            listOf(
                AccountMovement(100, "out", at.plusSeconds(1)),
                AccountMovement(300, "transfer", at.plusSeconds(2), "to"),
                AccountMovement(50, "transfer", at.plusSeconds(3), "from"),
            )
        assertEquals(1150L, AccountBalanceCalculator.calculateDerivedBalance(BalanceObservation(1000, at), rows))
    }

    @Test fun boundariesAreStrictAfterAnchorAndInclusiveAtCutoff() {
        val rows = listOf(
            AccountMovement(100, "out", at.minusSeconds(1)),
            AccountMovement(100, "out", at),
            AccountMovement(10, "out", at.plusNanos(1)),
            AccountMovement(20, "out", at.plusSeconds(1)),
            AccountMovement(30, "out", at.plusSeconds(2)),
            AccountMovement(40, "out", at.plusSeconds(1), deleted = true),
        )
        assertEquals(970L, AccountBalanceCalculator.calculateAt(listOf(BalanceObservation(1000, at)), rows, at.plusSeconds(1)))
    }

    @Test fun latestEligibleAnchorUsesInstantOrderAndInsertionTieBreak() {
        val anchors =
            listOf(
                BalanceObservation(1000, at),
                BalanceObservation(2000, at.plusSeconds(2)),
                BalanceObservation(1100, at),
                BalanceObservation(1200, at.plusNanos(1)),
            )
        assertEquals(1100L, AccountBalanceCalculator.calculateAt(anchors, emptyList(), at))
        assertEquals(1200L, AccountBalanceCalculator.calculateAt(anchors, emptyList(), at.plusSeconds(1)))
    }

    @Test fun missingAnchorAndMalformedTransfersFailDescriptively() {
        assertFailsWith<IllegalArgumentException> { AccountBalanceCalculator.calculateAt(listOf(BalanceObservation(1000, at)), emptyList(), at.minusNanos(1)) }
        assertFailsWith<IllegalStateException> {
            AccountBalanceCalculator.calculateAt(
                listOf(BalanceObservation(1000, at)),
                listOf(AccountMovement(1, "transfer", at.plusSeconds(1))),
                at.plusSeconds(1),
            )
        }
    }

    @Test fun moneyOverflowCannotSilentlyWrap() {
        assertFailsWith<ArithmeticException> {
            AccountBalanceCalculator.calculateAt(
                listOf(BalanceObservation(Long.MAX_VALUE, at)),
                listOf(AccountMovement(1, "in", at.plusSeconds(1))),
                at.plusSeconds(1),
            )
        }
    }

    @Test fun namesTypesAndDeletionGuards() {
        assertEquals("cafe & chai", AccountRules.normalizedName("  Cafe   &\tchai "))
        assertEquals("fi", AccountRules.normalizedName("ﬁ"))
        assertFailsWith<IllegalArgumentException> { AccountRules.normalizedName("  ") }
        AccountRules.validateType("credit_card", "credit_card")
        assertFailsWith<IllegalArgumentException> { AccountRules.validateType("credit_card", null) }
        assertFailsWith<IllegalArgumentException> { AccountRules.validateType("loan", "bank") }
        assertFailsWith<IllegalStateException> { AccountRules.requireUnreferenced(1) }
        AccountRules.requireUnreferenced(0)
    }

    @Test fun equalObservationTimesAlwaysUseLatestInsertionRatherThanAmountOrListSort() {
        val first = BalanceObservation(9000, at)
        val second = BalanceObservation(100, at)
        val earlierButInsertedLast = BalanceObservation(50000, at.minusSeconds(1))
        assertEquals(100L, AccountBalanceCalculator.calculateAt(listOf(first, second, earlierButInsertedLast), emptyList(), at))
        assertEquals(9000L, AccountBalanceCalculator.calculateAt(listOf(second, first, earlierButInsertedLast), emptyList(), at))
    }
}
