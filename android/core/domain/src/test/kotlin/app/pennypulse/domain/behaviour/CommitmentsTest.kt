package app.pennypulse.domain.behaviour

import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.LimitMath
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part A, LLD 23 §4.3 / §5.11 / SB6: committed spend is paid or due, never "over pace". */
class CommitmentsTest {
    private val rules = BehaviourRules()
    private val period = PeriodSpan("nov", LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"))

    private fun limit(name: String, bucket: Bucket, flex: Int, lim: Long, spent: Long, fixed: Boolean) =
        BoardLimit(name, name, "i", bucket, flex, Money(lim), Money.ZERO, Money(spent), RolloverMode.NONE, fixed = fixed)

    private fun board(asOf: String, vararg limits: BoardLimit) =
        BudgetBoardBuilder.build(period, LocalDate.parse(asOf), Money(5_000_000), BucketPercentages(50, 30, 20, 0), limits.toList(), emptyList(), false)

    @Test fun theSeededCommitmentTemplatesAreTheApprovedSix() {
        assertEquals(setOf("emi_loans", "rent_housing", "bills", "insurance", "subscriptions", "mobile_internet"), rules.commitmentTemplates)
    }

    @Test fun aCategoryIsFixedByTemplateFlexibilityOneOrARecurringRow() {
        assertTrue(Commitments.isFixed("emi_loans", 3, hasRecurring = false, rules))
        assertTrue(Commitments.isFixed("subscriptions", 4, hasRecurring = false, rules), "subscriptions stay committed despite default flexibility 4")
        assertTrue(Commitments.isFixed(null, 1, hasRecurring = false, rules), "the user's flexibility 1")
        assertTrue(Commitments.isFixed("food", 4, hasRecurring = true, rules), "linked to a recurring payment")
        assertFalse(Commitments.isFixed("food", 4, hasRecurring = false, rules))
        assertFalse(Commitments.isFixed(null, 3, hasRecurring = false, rules), "a custom category without a template is not fixed")
        assertFalse(Commitments.isFixed("emi_loans", 3, hasRecurring = false, BehaviourRules(commitmentTemplates = setOf("rent_housing"))))
    }

    @Test fun emiPaidOnDayOneIsPaidNotOverPace() {
        val b = board("2026-11-01", limit("EMI & Loans", Bucket.DEBT, 1, 1_200_000, 1_200_000, fixed = true))
        val row = b.rows.single()
        assertEquals(BudgetStatus.Paid, row.figures.status)
        assertTrue(row.fixed)
    }

    @Test fun anUnpaidCommitmentIsDue() {
        val b = board("2026-11-20", limit("Rent", Bucket.NEEDS, 2, 2_000_000, 0, fixed = true))
        assertEquals(BudgetStatus.Due, b.rows.single().figures.status)
    }

    @Test fun aCommitmentPaidAboveItsLimitIsOverPlan() {
        // A raised rent: over plan (Breached), the one way a commitment can be "over" (§4.3).
        assertEquals(
            BudgetStatus.Breached,
            board("2026-11-03", limit("Rent", Bucket.NEEDS, 2, 2_000_000, 2_200_000, fixed = true)).rows.single().figures.status,
        )
    }

    @Test fun aPartPaidCommitmentIsPaidWithTheRestLeft() {
        val row = board("2026-11-05", limit("Bills", Bucket.NEEDS, 2, 300_000, 150_000, fixed = true)).rows.single()
        assertEquals(BudgetStatus.Paid, row.figures.status)
        assertEquals(Money(150_000), row.figures.remaining)
    }

    @Test fun anExistingCommittedRowIsFixedEvenWithoutTheFlag() {
        // flexibility 1 / DEBT were "committed" on the Budget screen already; they never show a pace verdict now either.
        val row = board("2026-11-01", limit("Loan", Bucket.DEBT, 4, 500_000, 500_000, fixed = false)).rows.single()
        assertTrue(row.committed)
        assertEquals(BudgetStatus.Paid, row.figures.status)
    }

    @Test fun ordinarySpendKeepsThePaceVerdict() {
        val row = board("2026-11-01", limit("Food", Bucket.WANTS, 4, 800_000, 400_000, fixed = false)).rows.single()
        assertFalse(row.fixed)
        assertEquals(BudgetStatus.OverPace, row.figures.status)
    }

    @Test fun aZeroLimitCommitmentStillHasNoLimitAndNoPercent() {
        val f = LimitMath.figures(Money.ZERO, Money.ZERO, Money(100), Percent(0), fixed = true)
        assertEquals(BudgetStatus.NoLimit, f.status)
        assertNull(f.spentPct)
    }
}
