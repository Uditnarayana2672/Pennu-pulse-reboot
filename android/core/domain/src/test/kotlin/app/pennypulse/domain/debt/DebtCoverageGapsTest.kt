package app.pennypulse.domain.debt

import app.pennypulse.domain.clockAt
import app.pennypulse.domain.d
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P18 test-author: edge cases the Phase 2 suite does not name (February clamps, boundaries, one-day periods, overflow). */
class DebtCoverageGapsTest {
    private val schedule = DebtSchedule(clockAt("2026-12-02"))
    private val emi = Money.rupees(4_200)

    private fun span(
        from: String,
        to: String,
    ) = PeriodSpan("p-$from", d(from), d(to))

    private fun emiDebt(
        dueDay: Int?,
        last: String = "2028-03",
        amount: Money = emi,
    ) = DebtDetail("bike", DebtType.EMI, d("2026-12-02"), emiAmount = amount, lastDueMonth = YearMonth.parse(last), dueDay = dueDay)

    private fun owed(
        total: Long,
        due: String?,
        type: DebtType = DebtType.BORROWED,
    ) = DebtDetail("friend", type, d("2026-12-02"), totalOwed = Money.rupees(total), dueOn = due?.let(::d))

    // ---- due day 29 / 30 in February, leap and not

    @Test fun dueDay29And30_clampToFebruary28InAPlainYear() {
        val feb = span("2027-02-01", "2027-02-28")
        assertEquals(listOf(d("2027-02-28")), schedule.emiDueDates(emiDebt(29), feb))
        assertEquals(listOf(d("2027-02-28")), schedule.emiDueDates(emiDebt(30), feb))
    }

    @Test fun dueDay29And30_inALeapFebruary_29IsThe29thAnd30Clamps() {
        val feb = span("2028-02-01", "2028-02-29")
        assertEquals(listOf(d("2028-02-29")), schedule.emiDueDates(emiDebt(29, "2028-12"), feb))
        assertEquals(listOf(d("2028-02-29")), schedule.emiDueDates(emiDebt(30, "2028-12"), feb))
    }

    @Test fun dueDay30_inAThirtyDayMonthIsNotClamped_andIn31DayMonthsIsThe30th() {
        assertEquals(listOf(d("2027-04-30")), schedule.emiDueDates(emiDebt(30), span("2027-04-01", "2027-04-30")))
        assertEquals(listOf(d("2027-03-30")), schedule.emiDueDates(emiDebt(30), span("2027-03-01", "2027-03-31")))
    }

    @Test fun dueDateIn_clampsOutOfRangeDaysWithoutThrowing() {
        assertEquals(d("2027-02-01"), schedule.dueDateIn(YearMonth.of(2027, 2), 0))
        assertEquals(d("2027-02-28"), schedule.dueDateIn(YearMonth.of(2027, 2), 99))
        assertEquals(d("2027-02-01"), schedule.dueDateIn(YearMonth.of(2027, 2), -5))
    }

    // ---- the last EMI exactly on a period boundary

    @Test fun lastEmiOnTheLastDayOfAPeriod_isInThatPeriod_andTheNextPeriodHasNone() {
        val debt = emiDebt(dueDay = 27, last = "2027-01")
        val first = span("2026-12-28", "2027-01-27")
        val next = span("2027-01-28", "2027-02-27")
        assertEquals(listOf(d("2027-01-27")), schedule.emiDueDates(debt, first))
        assertEquals(emi, schedule.periodLimit(debt, first, Money.ZERO))
        assertNull(schedule.periodLimit(debt, next, Money.ZERO))
    }

    @Test fun lastEmiOnTheFirstDayOfAPeriod_isInThatPeriod() {
        val debt = emiDebt(dueDay = 28, last = "2027-01")
        val period = span("2027-01-28", "2027-02-27")
        assertEquals(listOf(d("2027-01-28")), schedule.emiDueDates(debt, period))
        assertEquals(emi, schedule.periodLimit(debt, period, Money.ZERO))
    }

    @Test fun lastMonthDueDateFallingAfterThePeriodThatStartsInThatMonth_isNotInThePeriodAfterIt() {
        // last month Jan, due 5th: the 5th is in Dec 28 - Jan 27; the period starting Jan 28 sees Feb 5, which is after the last month.
        val debt = emiDebt(dueDay = 5, last = "2027-01")
        assertEquals(listOf(d("2027-01-05")), schedule.emiDueDates(debt, span("2026-12-28", "2027-01-27")))
        assertEquals(emptyList(), schedule.emiDueDates(debt, span("2027-01-28", "2027-02-27")))
    }

    /** With no payment day a period counts as the month it ENDS in, so "N left" is N periods (QA, 2 Dec). */
    @Test fun noDueDay_aPeriodCountsAsTheMonthItEndsIn_oneThatEndsAfterTheLastMonthDoesNot() {
        val debt = emiDebt(dueDay = null, last = "2027-01")
        assertEquals(listOf(d("2026-12-28")), schedule.emiDueDates(debt, span("2026-12-28", "2027-01-27")))
        assertEquals(emptyList(), schedule.emiDueDates(debt, span("2027-01-28", "2027-02-27")))
    }

    @Test fun noDueDay_aPeriodThatStartsBeforeTheLastMonthButEndsInItCountsOnce() {
        val debt = emiDebt(dueDay = null, last = "2027-01")
        assertEquals(1, schedule.emiDueDates(debt, span("2026-12-28", "2027-01-27")).size)
    }

    // ---- a period of one day

    @Test fun aOneDayPeriod_holdsADueDateOnThatDayOnly() {
        val debt = emiDebt(5)
        assertEquals(listOf(d("2027-01-05")), schedule.emiDueDates(debt, span("2027-01-05", "2027-01-05")))
        assertEquals(emptyList(), schedule.emiDueDates(debt, span("2027-01-04", "2027-01-04")))
        assertEquals(emptyList(), schedule.emiDueDates(debt, span("2027-01-06", "2027-01-06")))
    }

    @Test fun aOneDayPeriod_noDueDay_countsItsOnlyDay() {
        assertEquals(emi, schedule.periodLimit(emiDebt(null), span("2027-01-17", "2027-01-17"), Money.ZERO))
    }

    @Test fun aOneDayPeriod_holdsBorrowedDueDateOnThatDay() {
        val debt = owed(1_000, "2027-01-10")
        assertEquals(Money.rupees(1_000), schedule.periodLimit(debt, span("2027-01-10", "2027-01-10"), Money.ZERO))
        assertNull(schedule.periodLimit(debt, span("2027-01-09", "2027-01-09"), Money.ZERO))
    }

    // ---- month-end salary-day periods: every month's EMI lands in exactly one period

    @Test fun anySalaryDayAndPaymentDay_everyEmiDateLandsInExactlyOnePeriod() {
        val months = 26
        for (salaryDay in 1..28) {
            val starts = (0..months).map { YearMonth.of(2026, 12).plusMonths(it.toLong()).atDay(salaryDay) }
            val periods = starts.zipWithNext { a, b -> PeriodSpan("p-$a", a, b.minusDays(1)) }
            for (dueDay in 1..31) {
                val debt = emiDebt(dueDay, last = "2029-01")
                val found = periods.flatMap { schedule.emiDueDates(debt, it) }
                val expected = generateSequence(YearMonth.from(starts.first())) { it.plusMonths(1) }
                    .takeWhile { it <= YearMonth.of(2029, 1) }
                    .map { schedule.dueDateIn(it, dueDay) }
                    .filter { it >= starts.first() && it < starts.last() }
                    .toList()
                assertEquals(expected, found, "salary day $salaryDay, due day $dueDay: nothing dropped, nothing counted twice")
            }
        }
    }

    @Test fun noDueDay_everyContiguousPeriodUntilTheLastMonthGetsExactlyOneEmi() {
        for (salaryDay in listOf(1, 15, 28)) {
            val starts = (0..14).map { YearMonth.of(2026, 12).plusMonths(it.toLong()).atDay(salaryDay) }
            val debt = emiDebt(null, last = "2027-06")
            val counts = starts.zipWithNext { a, b -> schedule.emiDueDates(debt, PeriodSpan("p", a, b.minusDays(1))).size }
            val expected = starts.zipWithNext { _, b -> if (YearMonth.from(b.minusDays(1)) <= YearMonth.of(2027, 6)) 1 else 0 }
            assertEquals(expected, counts, "salary day $salaryDay")
        }
    }

    @Test fun aPeriodStretchedOverFebruary_withDueDay31_countsJanAndFebOnceEach() {
        // Salary day 29 -> period 29 Jan to 28 Feb holds Jan 31 and the clamped Feb 28.
        val dates = schedule.emiDueDates(emiDebt(31), span("2027-01-29", "2027-02-28"))
        assertEquals(listOf(d("2027-01-31"), d("2027-02-28")), dates)
        assertEquals(Money.rupees(8_400), schedule.periodLimit(emiDebt(31), span("2027-01-29", "2027-02-28"), Money.ZERO))
    }

    // ---- overflow

    @Test fun anEmiAtTheMaximumTimesOneDueDate_doesNotOverflow() {
        val debt = emiDebt(5, amount = Money(Long.MAX_VALUE))
        assertEquals(Money(Long.MAX_VALUE), schedule.periodLimit(debt, span("2027-01-01", "2027-01-31"), Money.ZERO))
    }

    /** Was a defect, fixed 2 Dec: Math.multiplyExact throws ArithmeticException for a huge EMI in a two-EMI period, and the validator does not cap the EMI. */
    @Test fun anEmiTooBigToMultiplyByTwoDueDates_mustNotCrashTheSync() {
        val debt = emiDebt(31, amount = Money(Long.MAX_VALUE / 2 + 1))
        val validator = DebtValidator.validate(debt, schedule)
        val limit = runCatching { schedule.periodLimit(debt, span("2027-01-29", "2027-02-28"), Money.ZERO) }
        assertTrue(
            validator.isNotEmpty() || limit.isSuccess,
            "the validator accepted the EMI, then periodLimit threw ${limit.exceptionOrNull()}; a save would crash inside the sync transaction",
        )
    }

    // ---- EMIs left boundaries

    @Test fun emisLeft_isOneOnTheFirstAndTheLastDayOfTheLastMonth_andZeroTheDayAfter() {
        val debt = emiDebt(5, last = "2027-03")
        assertEquals(1, schedule.emisLeft(debt, d("2027-03-01")))
        assertEquals(1, schedule.emisLeft(debt, d("2027-03-31")))
        assertEquals(0, schedule.emisLeft(debt, d("2027-04-01")))
        assertEquals(0, schedule.emisLeft(debt, d("2030-01-01")))
    }

    @Test fun emisLeft_countsByMonth_notByDay_acrossMonthEndAndNewYear() {
        val debt = emiDebt(5, last = "2027-02")
        assertEquals(2, schedule.emisLeft(debt, d("2027-01-31")))
        assertEquals(3, schedule.emisLeft(debt, d("2026-12-31")))
        assertEquals(3, schedule.emisLeft(debt, d("2026-12-01")))
    }

    @Test fun emisLeft_isZeroForNonEmiDebts_andForAnEmiWithoutALastMonth() {
        assertEquals(0, schedule.emisLeft(owed(1, null)))
        assertEquals(0, schedule.emisLeft(DebtDetail("x", DebtType.EMI, d("2026-12-02"), emiAmount = emi)))
    }

    @Test fun lastEmiMonth_andEmisLeft_areInverseForEveryCountAcrossYearBoundaries() {
        for (today in listOf(d("2026-12-31"), d("2027-02-28"), d("2028-02-29"), d("2026-01-01"))) {
            for (left in 1..72) {
                val last = schedule.lastEmiMonth(left, today)
                assertEquals(left, schedule.emisLeft(emiDebt(5, last = last.toString()), today), "$left from $today")
            }
        }
    }

    @Test fun lastEmiMonth_forOneEmiLeft_isThisMonth_andFor14FromDec2026IsFeb2028() {
        assertEquals(YearMonth.of(2026, 12), schedule.lastEmiMonth(1, d("2026-12-31")))
        assertEquals(YearMonth.of(2028, 1), schedule.lastEmiMonth(14, d("2026-12-02")))
    }

    @Test fun lastEmiMonth_rejectsZeroOrNegative() {
        for (bad in listOf(0, -1)) {
            val failure = runCatching { schedule.lastEmiMonth(bad) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException, "emisLeft $bad must be refused, got $failure")
        }
    }

    // ---- finished state

    @Test fun anEmiOnAClampedLastDay_isNotFinishedOnThatDay_andIsTheDayAfter() {
        val debt = emiDebt(dueDay = 31, last = "2027-02")
        assertEquals(d("2027-02-28"), schedule.lastEmiDate(debt))
        assertFalse(schedule.isFinished(debt, Money.ZERO, d("2027-02-28")))
        assertTrue(schedule.isFinished(debt, Money.ZERO, d("2027-03-01")))
    }

    @Test fun anEmiWithNoDueDay_finishesAfterTheEndOfItsLastMonth() {
        val debt = emiDebt(dueDay = null, last = "2027-02")
        assertFalse(schedule.isFinished(debt, Money.ZERO, d("2027-02-28")))
        assertTrue(schedule.isFinished(debt, Money.ZERO, d("2027-03-01")))
    }

    @Test fun overpayingBorrowedMoney_isFinished_andRemainingNeverGoesNegative() {
        val debt = owed(1_000, null)
        assertEquals(Money.ZERO, schedule.remainingOwed(debt, Money.rupees(1_500)))
        assertTrue(schedule.isFinished(debt, Money.rupees(1_500)))
        assertFalse(schedule.isFinished(debt, Money.rupees(999)))
        assertTrue(schedule.isFinished(debt, Money.rupees(1_000)))
    }

    @Test fun anEmiIsNeverFinishedByPayingMoney() {
        assertFalse(schedule.isFinished(emiDebt(5), Money.rupees(1_000_000), d("2026-12-02")))
    }

    // ---- borrowed / one-time limits

    @Test fun borrowedLimit_isWhatWasOwedAtTheStart_andIsNullOnceTheStartBalanceIsZero() {
        val debt = owed(20_000, "2027-01-20")
        val period = span("2027-01-01", "2027-01-31")
        assertEquals(Money.rupees(12_000), schedule.periodLimit(debt, period, Money.rupees(8_000)))
        assertNull(schedule.periodLimit(debt, period, Money.rupees(20_000)))
        assertNull(schedule.periodLimit(debt, period, Money.rupees(25_000)))
    }

    @Test fun borrowedDueOnTheFirstAndLastDayOfAPeriod_isLimitedThere_andDueAfterOrBeforeIsNot() {
        val period = span("2027-01-01", "2027-01-31")
        assertEquals(Money.rupees(5), schedule.periodLimit(owed(5, "2027-01-01"), period, Money.ZERO))
        assertEquals(Money.rupees(5), schedule.periodLimit(owed(5, "2027-01-31"), period, Money.ZERO))
        assertNull(schedule.periodLimit(owed(5, "2027-02-01"), period, Money.ZERO))
        assertNull(schedule.periodLimit(owed(5, "2026-12-31"), period, Money.ZERO))
    }

    @Test fun oneTimeDebt_hasALimitOnlyInThePeriodHoldingItsDate() {
        val debt = owed(9_000, "2027-03-15", DebtType.ONE_TIME)
        assertNull(schedule.periodLimit(debt, span("2027-02-01", "2027-02-28"), Money.ZERO))
        assertEquals(Money.rupees(9_000), schedule.periodLimit(debt, span("2027-03-01", "2027-03-31"), Money.ZERO))
        assertNull(schedule.periodLimit(debt, span("2027-04-01", "2027-04-30"), Money.ZERO))
    }

    @Test fun anEmiWithNoAmountPutsNoLimit() {
        val debt = DebtDetail("x", DebtType.EMI, d("2026-12-02"), lastDueMonth = YearMonth.of(2028, 3), dueDay = 5)
        assertNull(schedule.periodLimit(debt, span("2027-01-01", "2027-01-31"), Money.ZERO))
    }

    // ---- the EMI position (board)

    @Test fun emiPosition_partialPaymentDoesNotBuyAWholeEmi_andOverpaymentCapsAtTheDueDates() {
        val debt = emiDebt(31)
        val period = span("2027-01-29", "2027-02-28")
        assertEquals(0, schedule.emiPosition(debt, period, Money.rupees(4_199)).paid)
        assertEquals(1, schedule.emiPosition(debt, period, Money.rupees(6_300)).paid)
        val all = schedule.emiPosition(debt, period, Money.rupees(1_000_000))
        assertEquals(2, all.paid)
        assertNull(all.nextUnpaid)
    }

    @Test fun emiPosition_emisLeft_afterTheLastPeriodIsZero_andIncludesLaterDueDatesBefore() {
        val debt = emiDebt(5, last = "2027-03")
        assertEquals(3, schedule.emiPosition(debt, span("2026-12-28", "2027-01-27"), Money.ZERO).left)
        assertEquals(0, schedule.emiPosition(debt, span("2027-03-28", "2027-04-27"), Money.ZERO).left)
    }

    @Test fun emiPosition_forAZeroEmi_neverDividesByZero() {
        val debt = DebtDetail("x", DebtType.EMI, d("2026-12-02"), emiAmount = Money.ZERO, lastDueMonth = YearMonth.of(2027, 6), dueDay = 5)
        assertEquals(0, schedule.emiPosition(debt, span("2027-01-01", "2027-01-31"), Money.rupees(100)).paid)
    }

    // ---- validation edges

    @Test fun validator_rejectsDueDayZeroAndThirtyTwo_acceptsOneAndThirtyOneAndNull() {
        fun codes(day: Int?) = DebtValidator.validate(emiDebt(day), schedule).map { it.code }
        assertEquals(listOf("due_day_1_to_31"), codes(0))
        assertEquals(listOf("due_day_1_to_31"), codes(32))
        assertEquals(emptyList(), codes(1))
        assertEquals(emptyList(), codes(31))
        assertEquals(emptyList(), codes(null))
    }

    @Test fun validator_rejectsAnEmiWhoseLastMonthIsInThePast_andAcceptsThisMonth() {
        val today = d("2026-12-31")
        assertEquals(listOf(DebtField.EMIS_LEFT), DebtValidator.validate(emiDebt(5, last = "2026-11"), schedule, today).map { it.field })
        assertEquals(emptyList(), DebtValidator.validate(emiDebt(5, last = "2026-12"), schedule, today))
    }

    @Test fun validator_rejectsZeroAndNegativeAmounts_andReportsEveryProblemAtOnce() {
        assertEquals(listOf(DebtField.EMI_AMOUNT), DebtValidator.validate(emiDebt(5, amount = Money.ZERO), schedule).map { it.field })
        assertEquals(listOf(DebtField.EMI_AMOUNT), DebtValidator.validate(emiDebt(5, amount = Money(-1)), schedule).map { it.field })
        val empty = DebtDetail("x", DebtType.ONE_TIME, d("2026-12-02"))
        assertEquals(setOf(DebtField.TOTAL_OWED, DebtField.DUE_ON), DebtValidator.validate(empty, schedule).map { it.field }.toSet())
    }

    @Test fun validator_borrowedNeedsNoDate_andOneTimeNeedsBoth() {
        assertEquals(emptyList(), DebtValidator.validate(owed(10, null), schedule))
        assertEquals(listOf(DebtField.DUE_ON), DebtValidator.validate(owed(10, null, DebtType.ONE_TIME), schedule).map { it.field })
    }

    // ---- type-change rules

    @Test fun typeChangeRules_coverEveryBucketPairIncludingFuture() {
        for (from in Bucket.entries) {
            for (to in Bucket.entries) {
                val expected = when {
                    to == Bucket.DEBT && from != Bucket.DEBT -> DebtChange.NEEDS_DETAILS
                    from == Bucket.DEBT && to != Bucket.DEBT -> DebtChange.DROPS_DETAILS
                    else -> DebtChange.NONE
                }
                assertEquals(expected, DebtTypeRules.change(from, to), "$from -> $to")
            }
        }
        assertEquals(DebtChange.NEEDS_DETAILS, DebtTypeRules.change(null, Bucket.DEBT))
        assertEquals(DebtChange.NONE, DebtTypeRules.change(null, Bucket.NEEDS))
    }

    @Test fun flexibilityFor_isOneForDebtWhateverIsAsked_andPassesThroughOtherwise() {
        for (asked in listOf(null, 0, 1, 3, 5, 99, -4)) assertEquals(1, DebtTypeRules.flexibilityFor(Bucket.DEBT, asked))
        for (bucket in Bucket.entries.filter { it != Bucket.DEBT }) {
            assertEquals(4, DebtTypeRules.flexibilityFor(bucket, 4))
            assertNull(DebtTypeRules.flexibilityFor(bucket, null))
        }
    }

    @Test fun needsFlexibilityChoice_onlyWhenLeavingDebtWithoutOne() {
        assertTrue(DebtTypeRules.needsFlexibilityChoice(DebtChange.DROPS_DETAILS, null))
        assertFalse(DebtTypeRules.needsFlexibilityChoice(DebtChange.DROPS_DETAILS, 3))
        assertFalse(DebtTypeRules.needsFlexibilityChoice(DebtChange.NONE, null))
        assertFalse(DebtTypeRules.needsFlexibilityChoice(DebtChange.NEEDS_DETAILS, null))
    }

    @Test fun debtTypeParse_roundTripsEveryStoredName_andRejectsUnknown() {
        DebtType.entries.forEach { assertEquals(it, DebtType.parse(it.stored)) }
        assertNull(DebtType.parse("lease"))
        assertNull(DebtType.parse("EMI"))
    }

    @Test fun debtInputToDetail_carriesEveryField() {
        val input = DebtInput(DebtType.BORROWED, null, null, 7, Money.rupees(5), "Asha", LocalDate.of(2027, 1, 1))
        val detail = input.toDetail("cat", d("2026-12-02"))
        assertEquals(DebtDetail("cat", DebtType.BORROWED, d("2026-12-02"), null, null, 7, Money.rupees(5), "Asha", LocalDate.of(2027, 1, 1)), detail)
    }
}
