package app.pennypulse.core.actions.budget

import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** `only: over_pace` and `category`, shared by the v1 runner and the budget_pace tool card (P17 part A, LLD 23 §11.1). */
class PaceNarrowingTest {
    private val report = BudgetPaceReport(
        Percent(100),
        listOf(
            CategoryPace("EMI & Loans", BudgetStatus.Paid, Percent(1000), fixed = true),
            CategoryPace("Rent", BudgetStatus.Breached, Percent(1100), fixed = true),
            CategoryPace("Food", BudgetStatus.OverPace, Percent(500)),
            CategoryPace("Transport", BudgetStatus.OnPace, Percent(100)),
        ),
    )

    @Test fun overPaceKeepsRunningAheadAndOverPlanButNeverAPaidCommitment() {
        assertEquals(listOf("Rent", "Food"), report.narrow(overOnly = true, category = null).categories.map { it.name })
    }

    @Test fun allKeepsEveryRow() {
        assertEquals(report, report.narrow(overOnly = false, category = null))
    }

    @Test fun categoryMatchesTheNameInAnyCase() {
        assertEquals(listOf("Food"), report.narrow(false, "food").categories.map { it.name })
        assertEquals(emptyList(), report.narrow(true, "transport").categories)
    }

    @Test fun budgetStatusNarrowsToOneCategory() {
        val status = BudgetStatusReport(
            LocalDate.parse("2026-11-01"),
            LocalDate.parse("2026-11-30"),
            Money(1),
            listOf(CategoryBudgetStatus("Food", Money(10), Money(5), Money(5)), CategoryBudgetStatus("Rent", Money(10), Money(10), Money.ZERO)),
        )
        assertEquals(listOf("Rent"), status.forCategory("RENT").categories.map { it.name })
        assertEquals(status, status.forCategory(null))
    }
}
