package app.pennypulse.domain.debt

import app.pennypulse.domain.clockAt
import app.pennypulse.domain.d
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** P18 Phase 3: what each Debt row says, in each state Udit named on 2 Dec. */
class DebtRowsTest {
    private val schedule = DebtSchedule(clockAt("2026-12-10"))
    private val today = d("2026-12-10")
    private val period = PeriodSpan("p", d("2026-11-28"), d("2026-12-27"))
    private val emi = Money.rupees(4_200)

    private fun emiDebt(last: String = "2028-03") = DebtDetail(
        "bike",
        DebtType.EMI,
        d("2026-11-01"),
        emiAmount = emi,
        lastDueMonth = YearMonth.parse(last),
        dueDay = 5,
    )

    private fun owedDebt(
        due: String?,
        type: DebtType = DebtType.BORROWED,
    ) = DebtDetail("hand", type, d("2026-12-01"), totalOwed = Money.rupees(20_000), counterparty = "Asha", dueOn = due?.let(::d))

    private fun facts(
        detail: DebtDetail?,
        spentInPeriod: Money = Money.ZERO,
        spentSince: Money = spentInPeriod,
        hasLimit: Boolean = true,
        id: String = detail?.categoryId ?: "x",
    ) = DebtCategoryFacts(id, "Name $id", "tabler:dots", detail?.let { DebtPosition(it, spentSince) }, spentInPeriod, hasLimit)

    private fun one(
        f: DebtCategoryFacts,
        closed: Boolean = false,
    ) = DebtRows.build(schedule, period, today, closed, listOf(f)).single()

    @Test fun anEmiNotLoggedAfterItsDueDateSaysNotLoggedYetNeverOverdue() {
        val row = one(facts(emiDebt()))
        assertEquals(DebtTag.NOT_LOGGED, row.tag)
        assertEquals(d("2026-12-05"), row.nextDue)
        assertEquals(emi, row.due)
    }

    @Test fun anEmiNotYetDueIsDue() {
        val early = DebtRows.build(DebtSchedule(clockAt("2026-12-02")), period, d("2026-12-02"), false, listOf(facts(emiDebt()))).single()
        assertEquals(DebtTag.DUE, early.tag)
    }

    @Test fun anEmiPaidIsPaidWithItsEmisLeft() {
        val row = one(facts(emiDebt(), spentInPeriod = emi))
        assertEquals(DebtTag.PAID, row.tag)
        assertEquals(15, row.emisLeft, "Jan 2027 .. Mar 2028")
        assertEquals(YearMonth.of(2028, 3), row.lastMonth)
    }

    @Test fun aStretchedPeriodWithOneOfTwoEmisPaidIsPartPaid() {
        val stretched = PeriodSpan("s", d("2026-12-28"), d("2027-02-10"))
        val row = DebtRows.build(schedule, stretched, today, false, listOf(facts(emiDebt(), spentInPeriod = emi))).single()
        assertEquals(DebtTag.PART_PAID, row.tag)
        assertEquals(Money.rupees(8_400), row.due)
        assertEquals(emi, row.paid)
    }

    @Test fun borrowedWithADueDateAheadIsDueAndAfterItOverdue() {
        assertEquals(DebtTag.DUE, one(facts(owedDebt("2026-12-20"))).tag)
        val overdue = one(facts(owedDebt("2026-12-08")))
        assertEquals(DebtTag.OVERDUE, overdue.tag)
        assertEquals("Asha", overdue.counterparty)
    }

    @Test fun borrowedWithNoDueDateOrLimitIsJustWhatIsOwed() {
        val row = one(facts(owedDebt(null), hasLimit = false))
        assertEquals(DebtTag.NONE, row.tag)
        assertEquals(Money.rupees(20_000), row.remaining)
    }

    @Test fun payingBorrowedMoneyLowersWhatIsLeftAndZeroIsFinished() {
        val part = one(facts(owedDebt("2026-12-20"), spentInPeriod = Money.rupees(8_000)))
        assertEquals(DebtTag.PART_PAID, part.tag)
        assertEquals(Money.rupees(12_000), part.remaining)
        assertEquals(DebtTag.FINISHED, one(facts(owedDebt("2026-12-20"), spentInPeriod = Money.rupees(20_000))).tag)
    }

    @Test fun anEmiAfterItsLastMonthIsFinishedOnceTheLastEmiIsLogged_untilThenItStillReadsNotLoggedYet() {
        val later = DebtSchedule(clockAt("2027-01-03"))
        val logged = DebtRows.build(later, period, d("2027-01-03"), false, listOf(facts(emiDebt("2026-12"), spentInPeriod = emi))).single()
        assertEquals(DebtTag.FINISHED, logged.tag)
        val notYet = DebtRows.build(later, period, d("2027-01-03"), false, listOf(facts(emiDebt("2026-12")))).single()
        assertEquals(DebtTag.NOT_LOGGED, notYet.tag, "the bank may have debited it; EMIs left still counts it")
        val after = PeriodSpan("n", d("2026-12-28"), d("2027-01-27"))
        assertEquals(DebtTag.FINISHED, DebtRows.build(later, after, d("2027-01-03"), false, listOf(facts(emiDebt("2026-12")))).single().tag)
    }

    @Test fun aDebtCategoryWithNoScheduleOffersAddDetails() {
        assertEquals(DebtTag.ADD_DETAILS, one(facts(null, hasLimit = false)).tag)
    }

    @Test fun aClosedPeriodListsOnlyTheDebtsThatHadALimitThere_andFinishedRowsSortLast() {
        val closed = DebtRows.build(schedule, period, today, true, listOf(facts(emiDebt()), facts(null, hasLimit = false, id = "none")))
        assertEquals(listOf("bike"), closed.map { it.categoryId })
        val mixed = DebtRows.build(
            schedule,
            period,
            today,
            false,
            listOf(facts(owedDebt("2026-12-20"), spentInPeriod = Money.rupees(20_000), id = "a"), facts(emiDebt(), id = "b")),
        )
        assertTrue(mixed.last().tag == DebtTag.FINISHED)
    }
}
