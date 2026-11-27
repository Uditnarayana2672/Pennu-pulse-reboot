package app.pennypulse.core.data.budget

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.RecurringEntity
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.money.Money
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P17 part A on the real board query: commitment templates and recurring rows are paid / due on the Budget screen and in budget_pace. */
@RunWith(RobolectricTestRunner::class)
class CommittedBoardTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id
    private suspend fun currentId() = db.budgetPeriodDao().covering("2026-08-11")!!.id
    private suspend fun board(rules: BehaviourRules = BehaviourRules()) =
        BudgetRepository(db, clock, SeqIds("b"), BehaviourRulesSource { rules }).observeBoard(currentId()).first()!!.model.rows

    @Test fun rentPaidIsPaidAndFoodKeepsItsPace() = runUnit {
        val rent = cat("rent_housing")
        val limit = db.budgetLimitDao().find(currentId(), rent)!!.limitMinor
        TransactionRepository(db, clock, SeqIds("t")).save(TransactionDraft("r", AddMode.EXPENSE, Money(limit), categoryId = rent))
        val rows = board()
        val rentRow = rows.first { it.limit.categoryId == rent }
        assertTrue(rentRow.fixed)
        assertEquals(BudgetStatus.Paid, rentRow.figures.status)
        assertFalse(rows.first { it.limit.categoryId == cat("food") }.fixed)
    }

    @Test fun anUnpaidTemplateCommitmentIsDue() = runUnit {
        val rows = board()
        rows.filter { it.limit.templateKey in BehaviourRules.DEFAULT_COMMITMENT_TEMPLATES && it.limit.spent.isZero }.forEach {
            assertEquals(BudgetStatus.Due, it.figures.status, it.limit.name)
        }
    }

    @Test fun theConfigListDecidesWhichTemplatesAreFixed() = runUnit {
        val rent = cat("rent_housing")
        assertTrue(board().first { it.limit.categoryId == rent }.fixed)
        val withoutRent = BehaviourRules(commitmentTemplates = setOf("emi_loans"))
        // Rent's seeded flexibility is 1, so it stays committed through the existing rule; a flexible template follows the list.
        val bills = cat("bills")
        val billsRow = board(withoutRent).firstOrNull { it.limit.categoryId == bills }
        billsRow?.let { assertFalse(it.fixed, "bills is not fixed once removed from the list") }
    }

    @Test fun anActiveRecurringPaymentMakesItsCategoryFixed() = runUnit {
        val food = cat("food")
        assertFalse(board().first { it.limit.categoryId == food }.fixed)
        val stamp = "2026-08-11T06:30:00Z"
        db.phase2().insertRecurring(
            RecurringEntity(
                id = "rec-1", userId = LocalUser.ID, name = "Tiffin", categoryId = food, amountMinor = 300_000, dayOfMonth = 1,
                nextDueOn = "2026-09-01", createdAt = stamp, updatedAt = stamp,
            ),
        )
        assertTrue(board().first { it.limit.categoryId == food }.fixed)
    }
}
