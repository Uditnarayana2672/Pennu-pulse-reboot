package app.pennypulse.domain.debt

import app.pennypulse.domain.clockAt
import app.pennypulse.domain.d
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P18 Phase 2: the schedule maths, one test per case named in the prompt. */
class DebtScheduleTest {
    private val schedule = DebtSchedule(clockAt("2026-12-02"))
    private val emi = Money.rupees(4_200)

    private fun span(
        from: String,
        to: String,
    ) = PeriodSpan("p-$from", d(from), d(to))

    private fun emiDebt(
        dueDay: Int?,
        last: String = "2028-03",
    ) = DebtDetail("bike", DebtType.EMI, d("2026-12-02"), emiAmount = emi, lastDueMonth = YearMonth.parse(last), dueDay = dueDay)

    private fun owed(
        total: Long,
        due: String? = null,
        type: DebtType = DebtType.BORROWED,
    ) = DebtDetail("friend", type, d("2026-12-02"), totalOwed = Money.rupees(total), dueOn = due?.let(::d), counterparty = "Asha")

    // ---- salary-date periods (28th -> 27th)

    @Test fun salaryDatePeriod28To27_dueDay5_hasOneDueDate() {
        assertEquals(listOf(d("2027-01-05")), schedule.emiDueDates(emiDebt(5), span("2026-12-28", "2027-01-27")))
        assertEquals(emi, schedule.periodLimit(emiDebt(5), span("2026-12-28", "2027-01-27"), Money.ZERO))
    }

    @Test fun salaryDatePeriod28To27_dueDay28_fallsOnTheFirstDayOfThePeriod() {
        assertEquals(listOf(d("2026-12-28")), schedule.emiDueDates(emiDebt(28), span("2026-12-28", "2027-01-27")))
    }

    @Test fun dueDay31_clampsToTheEndOfFebruary_andLandsInThePeriodHoldingIt() {
        val debt = emiDebt(31)
        assertEquals(listOf(d("2027-01-31")), schedule.emiDueDates(debt, span("2027-01-28", "2027-02-27")), "Feb 28 is after the 27th")
        assertEquals(listOf(d("2027-02-28")), schedule.emiDueDates(debt, span("2027-02-28", "2027-03-27")))
        assertEquals(listOf(d("2027-02-28")), schedule.emiDueDates(debt, span("2027-02-01", "2027-02-28")))
        assertEquals(listOf(d("2028-02-29")), schedule.emiDueDates(emiDebt(31, "2028-12"), span("2028-02-01", "2028-02-29")), "leap year")
    }

    @Test fun dueDayNull_assumesOneEmiPerPeriodOnItsFirstDay() {
        val debt = emiDebt(null)
        assertEquals(listOf(d("2026-12-28")), schedule.emiDueDates(debt, span("2026-12-28", "2027-01-27")))
        assertEquals(emi, schedule.periodLimit(debt, span("2027-01-28", "2027-02-27"), Money.ZERO))
    }

    // ---- stretched period

    @Test fun aStretchedPeriodHoldingTwoDueDatesGetsTwoEmis() {
        val stretched = span("2026-12-28", "2027-02-10")
        assertEquals(listOf(d("2027-01-05"), d("2027-02-05")), schedule.emiDueDates(emiDebt(5), stretched))
        assertEquals(Money.rupees(8_400), schedule.periodLimit(emiDebt(5), stretched, Money.ZERO))
    }

    // ---- last EMI

    @Test fun theLastEmiMonthIsInclusive() {
        val debt = emiDebt(5, "2028-03")
        assertEquals(emi, schedule.periodLimit(debt, span("2028-02-28", "2028-03-27"), Money.ZERO), "Mar 5 2028 is the last EMI")
        assertEquals(d("2028-03-05"), schedule.lastEmiDate(debt))
    }

    @Test fun thePeriodAfterTheLastEmiHasNoLimit() {
        val debt = emiDebt(5, "2028-03")
        assertNull(schedule.periodLimit(debt, span("2028-03-28", "2028-04-27"), Money.ZERO))
        assertNull(schedule.periodLimit(emiDebt(null, "2028-03"), span("2028-04-01", "2028-04-30"), Money.ZERO), "no due day: the month after")
    }

    @Test fun emisLeft14_andTheLastMonth_convertBothWays() {
        val today = d("2026-12-02")
        val last = schedule.lastEmiMonth(14, today)
        assertEquals(YearMonth.of(2028, 1), last)
        assertEquals(14, schedule.emisLeft(emiDebt(null, last.toString()), today))
        // Counted by month: this month's EMI is one of them until it is logged, even with its due day behind us.
        val late = d("2026-12-10")
        assertEquals(YearMonth.of(2028, 1), schedule.lastEmiMonth(14, late))
        assertEquals(14, schedule.emisLeft(emiDebt(5, "2028-01"), late))
        assertEquals(1, schedule.emisLeft(emiDebt(5, "2026-12"), late))
        assertEquals(0, schedule.emisLeft(emiDebt(5, "2026-12"), d("2027-01-03")), "the last month is behind")
    }

    @Test fun theBoardCountsThisPeriodsUnpaidEmisPlusEveryLaterOne_andPayingLowersItByOne() {
        val debt = emiDebt(5, "2028-01")
        val period = span("2026-11-28", "2026-12-27")
        val before = schedule.emiPosition(debt, period, Money.ZERO)
        assertEquals(14, before.left, "entered as 14 left on 10 Dec: Dec 5 is unpaid, Jan 2027 .. Jan 2028 follow")
        assertEquals(d("2026-12-05"), before.nextUnpaid)
        val after = schedule.emiPosition(debt, period, emi)
        assertEquals(13, after.left, "paying this month's EMI lowers it by one")
        assertEquals(null, after.nextUnpaid)
        assertEquals(1, after.paid)
    }

    @Test fun aStretchedPeriodPaysItsEmisOldestFirst() {
        val debt = emiDebt(5, "2027-06")
        val stretched = span("2026-12-28", "2027-02-10")
        val one = schedule.emiPosition(debt, stretched, emi)
        assertEquals(1, one.paid)
        assertEquals(d("2027-02-05"), one.nextUnpaid)
        assertEquals(5, one.left, "Feb 5 unpaid, then Mar, Apr, May, Jun")
        assertEquals(4, schedule.emiPosition(debt, stretched, Money.rupees(8_400)).left)
        assertEquals(2, schedule.emiPosition(debt, stretched, Money.rupees(99_000)).paid, "never more paid than were due")
    }

    // ---- borrowed and one-time

    @Test fun borrowed20000With8000Logged_has12000Left() {
        assertEquals(Money.rupees(12_000), schedule.remainingOwed(owed(20_000), Money.rupees(8_000)))
        assertEquals(Money.ZERO, schedule.remainingOwed(owed(20_000), Money.rupees(25_000)), "never below zero")
    }

    @Test fun borrowedWithADueDate_limitsThePeriodHoldingItToWhatIsLeft() {
        val debt = owed(20_000, due = "2027-01-15")
        assertEquals(Money.rupees(12_000), schedule.periodLimit(debt, span("2026-12-28", "2027-01-27"), Money.rupees(8_000)))
        assertNull(schedule.periodLimit(debt, span("2027-01-28", "2027-02-27"), Money.rupees(8_000)))
    }

    @Test fun borrowedWithNoDueDate_hasNoLimit() {
        assertNull(schedule.periodLimit(owed(20_000), span("2026-12-28", "2027-01-27"), Money.ZERO))
    }

    @Test fun remainingZero_isFinished_andPutsNoLimit() {
        val debt = owed(20_000, due = "2027-01-15")
        assertTrue(schedule.isFinished(debt, Money.rupees(20_000)))
        assertFalse(schedule.isFinished(debt, Money.rupees(19_999)))
        assertNull(schedule.periodLimit(debt, span("2026-12-28", "2027-01-27"), Money.rupees(20_000)))
    }

    @Test fun oneTimeDueInAFuturePeriod_limitsOnlyThatPeriod() {
        val debt = owed(9_000, due = "2027-03-10", type = DebtType.ONE_TIME)
        assertNull(schedule.periodLimit(debt, span("2026-12-28", "2027-01-27"), Money.ZERO))
        assertNull(schedule.periodLimit(debt, span("2027-01-28", "2027-02-27"), Money.ZERO))
        assertEquals(Money.rupees(9_000), schedule.periodLimit(debt, span("2027-02-28", "2027-03-27"), Money.ZERO))
        assertNull(schedule.periodLimit(debt, span("2027-03-28", "2027-04-27"), Money.ZERO))
    }

    @Test fun anEmiIsFinishedTheDayAfterItsLastEmi() {
        val debt = emiDebt(5, "2028-03")
        assertFalse(schedule.isFinished(debt, Money.ZERO, d("2028-03-05")))
        assertTrue(schedule.isFinished(debt, Money.ZERO, d("2028-03-06")))
        assertFalse(schedule.isFinished(emiDebt(null, "2028-03"), Money.ZERO, d("2028-03-31")))
        assertTrue(schedule.isFinished(emiDebt(null, "2028-03"), Money.ZERO, d("2028-04-01")))
    }

    // ---- type changes and flexibility

    @Test fun needToDebtToNeed_roundTripsThroughTheRules() {
        assertEquals(DebtChange.NEEDS_DETAILS, DebtTypeRules.change(Bucket.NEEDS, Bucket.DEBT))
        assertEquals(DebtChange.DROPS_DETAILS, DebtTypeRules.change(Bucket.DEBT, Bucket.NEEDS))
        assertEquals(DebtChange.NONE, DebtTypeRules.change(Bucket.NEEDS, Bucket.WANTS))
        assertEquals(DebtChange.NONE, DebtTypeRules.change(Bucket.DEBT, Bucket.DEBT))
        assertTrue(DebtTypeRules.needsFlexibilityChoice(DebtChange.DROPS_DETAILS, requested = null))
        assertFalse(DebtTypeRules.needsFlexibilityChoice(DebtChange.DROPS_DETAILS, requested = 4))
        assertEquals(4, DebtTypeRules.flexibilityFor(Bucket.WANTS, 4))
    }

    @Test fun flexibilityIsAlwaysOneForDebt() {
        for (asked in listOf(null, 1, 3, 5)) assertEquals(1, DebtTypeRules.flexibilityFor(Bucket.DEBT, asked))
    }

    // ---- validation

    @Test fun validationRequiresWhatEachDebtTypeNeeds() {
        val today = d("2026-12-02")
        assertTrue(DebtValidator.validate(emiDebt(5), schedule, today).isEmpty())
        assertEquals(listOf(DebtField.EMI_AMOUNT), DebtValidator.validate(emiDebt(5).copy(emiAmount = Money.ZERO), schedule, today).map { it.field })
        assertEquals(listOf(DebtField.EMIS_LEFT), DebtValidator.validate(emiDebt(5, "2026-11"), schedule, today).map { it.field })
        assertEquals(listOf(DebtField.DUE_DAY), DebtValidator.validate(emiDebt(32), schedule, today).map { it.field })
        assertEquals(listOf(DebtField.DUE_DAY), DebtValidator.validate(emiDebt(0), schedule, today).map { it.field })
        assertTrue(DebtValidator.validate(owed(5_000), schedule, today).isEmpty())
        assertEquals(listOf(DebtField.TOTAL_OWED), DebtValidator.validate(owed(0), schedule, today).map { it.field })
        assertEquals(listOf(DebtField.DUE_ON), DebtValidator.validate(owed(5_000, type = DebtType.ONE_TIME), schedule, today).map { it.field })
    }
}
