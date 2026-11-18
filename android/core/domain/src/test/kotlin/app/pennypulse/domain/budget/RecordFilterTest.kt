package app.pennypulse.domain.budget

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The Records chips' rules (P8 part A), written from the prompt. */
class RecordFilterTest {
    private val period = PeriodSpan("p", LocalDate.parse("2026-08-01"), LocalDate.parse("2026-08-31"))
    private val today = LocalDate.parse("2026-08-11")

    private fun txn(
        id: String,
        direction: String,
        day: Int,
        rupees: Long,
        role: String? = null,
    ) = RecordTxn(
        id = id, direction = direction, transferRole = role, amount = Money.rupees(rupees),
        occurredOn = LocalDate.of(2026, 8, day), occurredAt = Instant.parse("2026-08-%02dT10:00:00Z".format(day)),
        createdOn = LocalDate.of(2026, 8, day), createdAt = Instant.parse("2026-08-%02dT10:00:00Z".format(day)),
        source = "manual", isExcluded = false, categoryId = "c", categoryName = "Food", categoryIcon = null, bucket = null,
        note = null, accountId = "a", accountName = "Bank", peerAccountName = "Cash", version = 1,
    )

    private val model =
        RecordsBoard.build(
            period,
            today,
            listOf(
                txn("out1", "out", 10, 200),
                txn("in1", "in", 10, 5000),
                txn("out2", "out", 9, 150),
                txn("tr", "transfer", 8, 900, "from"),
                txn("tr2", "transfer", 8, 900, "to"),
            ),
        )

    private fun RecordsModel.ids() = days.flatMap { d -> d.rows.map { it.txn.id } }

    @Test fun allIsTheWholePeriodUnchanged() {
        assertSame(model, model.filtered(RecordFilter.ALL))
        assertEquals(listOf("out1", "in1", "out2", "tr"), model.ids().sortedBy { listOf("out1", "in1", "out2", "tr").indexOf(it) })
    }

    @Test fun expenseKeepsOnlyExpensesAndTransfersOnlyShowUnderAll() {
        val shown = model.filtered(RecordFilter.EXPENSE)
        assertEquals(setOf("out1", "out2"), shown.ids().toSet())
    }

    @Test fun incomeKeepsOnlyIncome() {
        assertEquals(listOf("in1"), model.filtered(RecordFilter.INCOME).ids())
    }

    @Test fun daysLeftEmptyAreHidden() {
        val days = model.filtered(RecordFilter.INCOME).days.map { it.date.dayOfMonth }
        assertEquals(listOf(10), days)
        // The transfer-only day (8th) disappears under Expense too.
        assertEquals(listOf(10, 9), model.filtered(RecordFilter.EXPENSE).days.map { it.date.dayOfMonth })
    }

    @Test fun aDaysHeaderTotalIsTheRowsShown() {
        val tenth = model.filtered(RecordFilter.EXPENSE).days.first()
        assertEquals(Money.rupees(200), tenth.expense)
        assertEquals(Money.ZERO, tenth.income)
        val tenthIncome = model.filtered(RecordFilter.INCOME).days.first()
        assertEquals(Money.ZERO, tenthIncome.expense)
        assertEquals(Money.rupees(5000), tenthIncome.income)
    }

    @Test fun theSummaryCardDoesNotChange() {
        for (f in RecordFilter.entries) assertEquals(model.summary, model.filtered(f).summary)
    }

    @Test fun aChipWithNothingIsEmptyWhileThePeriodIsNot() {
        val onlyExpenses = RecordsBoard.build(period, today, listOf(txn("out1", "out", 10, 200)))
        assertTrue(onlyExpenses.filtered(RecordFilter.INCOME).isEmpty)
        assertTrue(!onlyExpenses.isEmpty)
    }

    @Test fun toReviewKeepsOnlyMarkedRowsTransfersIncludedWithTheirOwnDayTotals() {
        val shown = model.filtered(RecordFilter.TO_REVIEW, setOf("out1", "in1", "tr"))
        assertEquals(setOf("out1", "in1", "tr"), shown.ids().toSet())
        val tenth = shown.days.first()
        assertEquals(Money.rupees(200), tenth.expense)
        assertEquals(Money.rupees(5000), tenth.income)
        assertTrue(model.filtered(RecordFilter.TO_REVIEW).isEmpty, "nothing marked: nothing to review")
    }
}
