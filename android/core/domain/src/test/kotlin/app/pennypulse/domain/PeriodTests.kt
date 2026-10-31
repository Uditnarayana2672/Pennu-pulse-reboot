package app.pennypulse.domain

import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.period.PeriodOverlapException
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodResolution
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.period.TransactionDates
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PeriodPlannerTest {
    private val planner = PeriodPlanner(clockAt("2026-08-11"))
    private var ids = 0

    private fun nextId() = "n${++ids}"

    @Test fun firstPeriodStartsThisMonthWhenTodayHasReachedTheSalaryDay() {
        assertEquals(d("2026-08-05"), planner.firstPeriodStart(5, d("2026-08-11")))
        assertEquals(d("2026-08-11"), planner.firstPeriodStart(11, d("2026-08-11")))
    }

    @Test fun firstPeriodStartsLastMonthWhenTodayIsBeforeTheSalaryDay() {
        assertEquals(d("2026-07-28"), planner.firstPeriodStart(28, d("2026-08-11")))
        assertEquals(d("2025-12-28"), planner.firstPeriodStart(28, d("2026-01-03")))
    }

    @Test fun periodEndsTheDayBeforeTheNextSalaryDay() {
        val p = planner.firstPeriod("p", 28, d("2026-08-11"))
        assertEquals(Seed.p1.startsOn, p.startsOn)
        assertEquals(Seed.p1.endsOn, p.endsOn)
        assertEquals(31, p.lengthInDays)
    }

    @Test fun februaryPeriodIsShorterWhenTheSalaryDayIs28() {
        val p = planner.firstPeriod("p", 28, d("2027-02-10"))
        assertEquals(d("2027-01-28"), p.startsOn)
        assertEquals(d("2027-02-27"), p.endsOn)
    }

    // C-10
    @Test fun salaryDay29And30AreRejectedButLastDayAndRecurringUpTo31AreAllowed() {
        assertFailsWith<IllegalArgumentException> { planner.firstPeriodStart(29, d("2026-08-11")) }
        assertFailsWith<IllegalArgumentException> { planner.firstPeriodStart(30, d("2026-08-11")) }
        assertFailsWith<IllegalArgumentException> { planner.firstPeriodStart(0, d("2026-08-11")) }
        assertTrue(PeriodPlanner.isValidSalaryDay(PeriodPlanner.LAST_DAY))
        assertTrue(31 in PeriodPlanner.RECURRING_DAY_RANGE)
        assertFalse(31 in PeriodPlanner.SALARY_DAY_RANGE)
    }

    @Test fun lastDaySalaryLandsOnEachMonthsFinalDay() {
        val last = PeriodPlanner.LAST_DAY
        assertEquals(d("2026-07-31"), planner.firstPeriodStart(last, d("2026-08-11")))
        assertEquals(d("2026-08-31"), planner.firstPeriodStart(last, d("2026-08-31")))
        assertEquals(d("2026-02-28"), planner.firstPeriodStart(last, d("2026-03-15")))
        assertEquals(d("2028-02-29"), planner.firstPeriodStart(last, d("2028-03-01")))
        val p = planner.firstPeriod("p", last, d("2026-08-11"))
        assertEquals(d("2026-07-31"), p.startsOn)
        assertEquals(d("2026-08-30"), p.endsOn)
    }

    @Test fun lastDayPeriodsChainThroughShortMonthsWithoutGapsOrOverlap() {
        val last = PeriodPlanner.LAST_DAY
        var p = planner.firstPeriod("p0", last, d("2026-01-10"))
        assertEquals(d("2025-12-31"), p.startsOn)
        val starts = mutableListOf(p.startsOn)
        repeat(5) { i ->
            p = planner.periodAfter(p, "p${i + 1}", last)
            starts += p.startsOn
        }
        assertEquals(
            listOf("2025-12-31", "2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31").map(::d),
            starts,
        )
        val back = planner.periodBefore(PeriodSpan("mar", d("2026-03-31"), d("2026-04-29")), "feb", last)
        assertEquals(d("2026-02-28"), back.startsOn)
        assertEquals(d("2026-03-30"), back.endsOn)
    }

    @Test fun periodAfterAndBeforeAreContiguous() {
        val next = planner.periodAfter(Seed.p1, "p2", 28)
        assertEquals(d("2026-08-28"), next.startsOn)
        assertEquals(d("2026-09-27"), next.endsOn)
        val before = planner.periodBefore(Seed.p0, "p-1", 28)
        assertEquals(d("2026-05-28"), before.startsOn)
        assertEquals(d("2026-06-27"), before.endsOn)
    }

    @Test fun dateInsideAnExistingPeriodResolvesToIt() {
        val r = planner.resolve(d("2026-08-01"), listOf(Seed.p0, Seed.p1), 28, ::nextId)
        assertEquals(Seed.p1, assertIs<PeriodResolution.Existing>(r).period)
    }

    // C-08
    @Test fun dateBeforeEveryPeriodMaterialisesBackwardsWithNoLimitsCarried() {
        val r = assertIs<PeriodResolution.Materialise>(planner.resolve(d("2026-04-10"), listOf(Seed.p0, Seed.p1), 28, ::nextId))
        assertEquals(3, r.toCreate.size) // 28 Mar, 28 Apr, 28 May periods
        assertEquals(d("2026-03-28"), r.toCreate.first().startsOn)
        assertEquals(d("2026-06-27"), r.toCreate.last().endsOn)
        assertEquals(null, r.carryLimitsInto)
        assertTrue(d("2026-04-10") in r.toCreate[0])
        planner.assertNoOverlap(r.toCreate + listOf(Seed.p0, Seed.p1))
    }

    @Test fun dateAfterTheLatestPeriodCreatesTheChainAndCarriesLimitsIntoTheFirstOnly() {
        val r = assertIs<PeriodResolution.Materialise>(planner.resolve(d("2026-10-05"), listOf(Seed.p0, Seed.p1), 28, ::nextId))
        assertEquals(2, r.toCreate.size)
        assertEquals(d("2026-08-28"), r.toCreate[0].startsOn)
        assertEquals(r.toCreate[0], r.carryLimitsInto)
        assertTrue(d("2026-10-05") in r.toCreate.last())
    }

    @Test fun neverFallsBackToTheLastPeriodForAnOutOfRangeDate() {
        val r = planner.resolve(d("2026-09-15"), listOf(Seed.p0, Seed.p1), 28, ::nextId)
        assertIs<PeriodResolution.Materialise>(r)
    }

    // C-15
    @Test fun forwardNavigationIsAllowedFromTheCurrentPeriodOnly() {
        val next = PeriodSpan("p2", d("2026-08-28"), d("2026-09-27"))
        val all = listOf(Seed.p0, Seed.p1, next)
        assertTrue(planner.canNavigateForward(Seed.p0, all, Seed.asOf))
        assertTrue(planner.canNavigateForward(Seed.p1, all, Seed.asOf))
        assertFalse(planner.canNavigateForward(next, all, Seed.asOf))
    }

    @Test fun tappingForwardTwentyTimesCreatesAtMostOnePeriodBeyondToday() {
        var periods = listOf(Seed.p0, Seed.p1)
        var viewing = Seed.p1
        repeat(20) {
            if (planner.canNavigateForward(viewing, periods, Seed.asOf)) {
                val existing = periods.firstOrNull { it.startsOn == viewing.endsOn.plusDays(1) }
                viewing = existing ?: planner.periodAfter(viewing, nextId(), 28).also { periods = periods + it }
            }
        }
        assertEquals(3, periods.size)
    }

    // C-09
    @Test fun salaryChangeStretchesTheOpenPeriodAndStartsTheNextOnTheNewDay() {
        val plan = planner.planSalaryChange(Seed.p1, listOf(Seed.p0, Seed.p1), 5, "p2", Seed.asOf)
        assertEquals(Seed.p1.startsOn, plan.stretchedOpen.startsOn)
        assertEquals(d("2026-09-04"), plan.stretchedOpen.endsOn) // stretched from 27 Aug
        assertEquals(d("2026-09-05"), plan.next.startsOn)
        assertEquals(d("2026-10-04"), plan.next.endsOn)
    }

    @Test fun salaryChangeNeverShortensTheOpenPeriod() {
        val plan = planner.planSalaryChange(Seed.p1, listOf(Seed.p0, Seed.p1), 15, "p2", Seed.asOf)
        assertEquals(d("2026-09-14"), plan.stretchedOpen.endsOn)
        assertTrue(plan.stretchedOpen.endsOn >= Seed.p1.endsOn)
        assertTrue(Seed.asOf in plan.stretchedOpen)
    }

    @Test fun salaryChangeLeavesClosedPeriodsUntouched() {
        val plan = planner.planSalaryChange(Seed.p1, listOf(Seed.p0, Seed.p1), 5, "p2", Seed.asOf)
        assertEquals(Seed.p0, listOf(Seed.p0, plan.stretchedOpen, plan.next).first { it.id == "p0" })
    }

    @Test fun overlapIsAssertedBeforeCommit() {
        val a = PeriodSpan("a", d("2026-07-01"), d("2026-07-31"))
        val b = PeriodSpan("b", d("2026-07-31"), d("2026-08-30"))
        assertFailsWith<PeriodOverlapException> { planner.assertNoOverlap(listOf(a, b)) }
        planner.assertNoOverlap(listOf(a, PeriodSpan("b", d("2026-08-01"), d("2026-08-30"))))
    }

    @Test fun salaryChangeThatWouldOverlapALaterPeriodIsRefused() {
        val later = PeriodSpan("later", d("2026-08-28"), d("2026-09-27"))
        assertFailsWith<PeriodOverlapException> {
            planner.planSalaryChange(Seed.p1, listOf(Seed.p0, Seed.p1, later), 5, "p2", Seed.asOf)
        }
    }
}

class TransactionDatesTest {
    // C-11: saved at 00:02 IST after logging at 23:58 — the chosen date and the created date differ.
    @Test fun createdOnLocalIsTheClockDayEvenWhenTheUserChoseYesterday() {
        val savedAt = Instant.parse("2026-08-11T18:32:00Z") // 00:02 IST on 12 Aug
        val dates = TransactionDates.forNewTransaction(d("2026-08-11"), savedAt, IST)
        assertEquals(d("2026-08-11"), dates.occurredOnLocal)
        assertEquals(d("2026-08-12"), dates.createdOnLocal)
    }

    @Test fun occurredDefaultsToTheCreatedDayWhenTheUserPicksNothing() {
        val dates = TransactionDates.forNewTransaction(null, Instant.parse("2026-08-11T18:28:00Z"), IST)
        assertEquals(d("2026-08-11"), dates.createdOnLocal) // 23:58 IST
        assertEquals(dates.createdOnLocal, dates.occurredOnLocal)
    }

    // C-12
    @Test fun sameInstantGivesDifferentLocalDatesInDifferentZonesSoTheDateMustBeFrozenAtWriteTime() {
        val t = Instant.parse("2026-08-11T20:00:00Z")
        assertEquals(d("2026-08-12"), TransactionDates.forNewTransaction(null, t, IST).createdOnLocal)
        assertEquals(d("2026-08-11"), TransactionDates.forNewTransaction(null, t, ZoneId.of("America/New_York")).createdOnLocal)
    }

    @Test fun periodLengthIsCountedInLocalDatesSoDaylightSavingDoesNotChangeIt() {
        val march = PeriodSpan("us", d("2026-02-28"), d("2026-03-27")) // spans the US spring-forward on 8 Mar
        assertEquals(28, march.lengthInDays)
        val clock = clockAt("2026-03-09", "01:00:00", ZoneId.of("America/New_York"))
        assertEquals(10, PaceCalculator.clock(march, java.time.LocalDate.now(clock)).elapsed)
    }
}
