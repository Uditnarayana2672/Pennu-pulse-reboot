package app.pennypulse.domain

import app.pennypulse.domain.analysis.BudgetUsage
import app.pennypulse.domain.analysis.UsageTone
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
import kotlin.test.assertTrue

class BudgetUsageTest {
    private val period = PeriodSpan("p", LocalDate.parse("2026-08-01"), LocalDate.parse("2026-08-31"))

    private fun limit(name: String, lim: Long, spent: Long, carried: Long = 0) =
        BoardLimit(name, name, "i", Bucket.WANTS, 3, Money(lim), Money(carried), Money(spent), RolloverMode.NONE)

    private fun board(vararg limits: BoardLimit) =
        BudgetBoardBuilder.build(
            period,
            LocalDate.parse("2026-08-15"),
            Money(10_000_000),
            BucketPercentages(50, 30, 20, 0),
            limits.toList(),
            emptyList(),
            false,
        )

    @Test fun aSmallCategoryNearItsLimitRanksAboveABigCategoryWellUnderIt() {
        val rows = BudgetUsage.rows(board(limit("Rent", 2_500_000, 1_250_000), limit("Coffee", 100_000, 95_000)))
        assertEquals(listOf("Coffee", "Rent"), rows.map { it.name })
        assertEquals(Percent(950), rows[0].used)
    }

    @Test fun tonesFollowEightyAndOneHundredPercent() {
        assertEquals(UsageTone.OK, BudgetUsage.tone(Percent(799)))
        assertEquals(UsageTone.NEAR, BudgetUsage.tone(Percent(800)))
        assertEquals(UsageTone.NEAR, BudgetUsage.tone(Percent(999)))
        assertEquals(UsageTone.OVER, BudgetUsage.tone(Percent(1000)))
        assertEquals(UsageTone.OVER, BudgetUsage.tone(Percent(1500)))
    }

    @Test fun carriedInMoneyCountsTowardsTheLimitAsOnTheBudgetPage() {
        val row = BudgetUsage.rows(board(limit("Food", 1_000, 1_000, carried = 1_000))).single()
        assertEquals(Percent(500), row.used)
        assertEquals(Money(2_000), row.limit)
    }

    @Test fun aZeroLimitIsLeftOut() = assertTrue(BudgetUsage.rows(board(limit("Gifts", 0, 500))).isEmpty())

    @Test fun equalUsageIsOrderedByName() =
        assertEquals(listOf("apple", "Banana"), BudgetUsage.rows(board(limit("Banana", 1_000, 500), limit("apple", 2_000, 1_000))).map { it.name })
}
