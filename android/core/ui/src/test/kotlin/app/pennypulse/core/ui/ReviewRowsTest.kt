package app.pennypulse.core.ui

import app.pennypulse.core.ui.components.AmountAttention
import app.pennypulse.core.ui.components.ReviewRowKind
import app.pennypulse.core.ui.components.ReviewRows
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtField
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.review.ChoiceProposal
import app.pennypulse.domain.review.EntryValues
import app.pennypulse.domain.review.Proposal
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** PP-D103 R5: one row contract turns every proposal kind into a form row, and decides when it can be saved. */
class ReviewRowsTest {
    private val day = LocalDate.parse("2026-08-10")
    private val none = emptyMap<String, String>()

    private fun row(p: Proposal, typed: Map<String, String> = none) = ReviewRows.row(p, typed, none, emptyMap(), mapOf("acc" to "HDFC"))

    @Test fun everyKindMapsToItsOwnRowKind() {
        val kinds = listOf(
            Proposal.Log("1", AddMode.EXPENSE, Money(100), null, null, null, null),
            Proposal.CreateCategory("2", "Gym", income = false),
            Proposal.SetLimit("3", null, Money(800_000), newCategoryName = "Gym"),
            Proposal.CopyBudgets("4"),
            Proposal.CreateAccount("5", "SBI", "bank", null),
            Proposal.EditEntry("6", "t", EntryValues(Money(45_000), null, null, day, null), EntryValues(Money(30_000), null, "acc", day, null)),
            Proposal.SettingChange("7", "monthly_income", "6000000"),
            ChoiceProposal.Dismiss("8", "o|2026-08-10|food", "Don't show Food again"),
        ).map { row(it).kind }
        assertEquals(ReviewRowKind.entries.toList(), kinds)
    }

    @Test fun aLimitRowShowsItsAmountAndNeedsOneToBeSaved() {
        val limit = Proposal.SetLimit("l", null, null, newCategoryName = "Gym")
        assertEquals(AmountAttention.EMPTY, row(limit).amountAttention)
        assertFalse(ReviewRows.isReady(limit, none))
        assertTrue(ReviewRows.isReady(limit, mapOf("l" to "8000")))
        assertEquals("8000", row(limit, mapOf("l" to "8000")).amountText)
    }

    @Test fun anEditRowShowsTheNewAmountAndTheOldOneAsItsDetail() {
        val edit = Proposal.EditEntry("e", "t", EntryValues(Money(45_000), null, null, day, null), EntryValues(Money(30_000), null, "acc", day, null))
        val ui = row(edit)
        assertEquals("300", ui.amountText)
        assertEquals("450", ui.detail)
        assertEquals("HDFC", ui.accountLabel)
        assertEquals(Money(30_000), ReviewRows.amountOf(edit, none))
    }

    @Test fun aCategoryThatAlreadyExistsIsNotReady() {
        assertFalse(ReviewRows.isReady(Proposal.CreateCategory("c", "Gym", income = false, alreadyExists = true), none))
        assertTrue(ReviewRows.isReady(Proposal.CreateCategory("c", "Gym", income = false), none))
    }

    @Test fun aDebtRowSaysWhatWillBeCreatedAndAnIncompleteOneIsNotReady() {
        val emi = Proposal.CreateCategory(
            "d",
            "Bike loan",
            income = false,
            bucket = Bucket.DEBT,
            debt = DebtDraft(DebtType.EMI, amount = "4200", emisLeft = "14"),
        )
        val ui = row(emi).debt!!
        assertEquals(DebtType.EMI, ui.type)
        assertEquals("₹4,200", ui.amount)
        assertEquals("14", ui.emisLeft)
        assertTrue(ReviewRows.isReady(emi, none))

        val borrowed = Proposal.CreateCategory(
            "b",
            "Asha",
            income = false,
            bucket = Bucket.DEBT,
            debt = DebtDraft(DebtType.BORROWED, amount = "20000", counterparty = "Asha", dueOn = LocalDate.parse("2027-01-15")),
        )
        val b = row(borrowed).debt!!
        assertEquals(Triple("₹20,000", "15 Jan", "Asha"), Triple(b.amount, b.dueOn, b.counterparty))
        assertEquals(null, b.emisLeft)

        val flagged = Proposal.CreateCategory(
            "f",
            "Fees",
            income = false,
            bucket = Bucket.DEBT,
            debt = DebtDraft(DebtType.ONE_TIME, amount = "9000"),
            debtProblems = listOf(DebtProblem(DebtField.DUE_ON, "due_date_required")),
        )
        assertEquals(listOf(DebtField.DUE_ON), row(flagged).debt!!.problems.map { it.field })
        assertFalse(ReviewRows.isReady(flagged, none))
    }
}
