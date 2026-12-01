package app.pennypulse.domain.debt

import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.LimitMath
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import kotlin.test.Test
import kotlin.test.assertEquals

/** P18, Q5: P17's paid/due function takes an optional due amount; every other committed row keeps "anything spent is paid". */
class DebtPaidDueTest {
    private val emi = Money.rupees(4_200)
    private val pace = Percent.ratio(10, 31)

    private fun status(
        limit: Money,
        spent: Money,
        due: Money?,
    ) = LimitMath.figures(limit, Money.ZERO, spent, pace, fixed = true, dueAmount = due).status

    @Test fun aStretchedPeriodWithTwoEmisIsPartPaidAfterOneAndPaidAfterBoth() {
        val twoEmis = Money.rupees(8_400)
        assertEquals(BudgetStatus.Due, status(twoEmis, Money.ZERO, due = twoEmis))
        assertEquals(BudgetStatus.PartPaid, status(twoEmis, emi, due = twoEmis))
        assertEquals(BudgetStatus.Paid, status(twoEmis, twoEmis, due = twoEmis))
        assertEquals(BudgetStatus.Breached, status(twoEmis, Money.rupees(8_500), due = twoEmis), "paid above the limit stays Breached")
    }

    @Test fun aSingleEmiIsPaidOrDue() {
        assertEquals(BudgetStatus.Due, status(emi, Money.ZERO, due = emi))
        assertEquals(BudgetStatus.Paid, status(emi, emi, due = emi))
    }

    @Test fun otherCommittedRowsStayPaidOnceAnythingIsSpent() {
        assertEquals(BudgetStatus.Paid, status(Money.rupees(15_000), Money.rupees(1), due = null))
        assertEquals(BudgetStatus.Due, status(Money.rupees(15_000), Money.ZERO, due = null))
    }
}
