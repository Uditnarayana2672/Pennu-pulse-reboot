package app.pennypulse.core.data

import app.pennypulse.core.data.settings.SalaryDateService
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.period.PeriodOverlapException
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.repo.IdGenerator
import kotlin.test.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SalaryDateServiceTest {
    private lateinit var db: PennyDatabase
    private lateinit var service: SalaryDateService

    @Before fun open() {
        db = newDb()
        onboard(db)
        service = SalaryDateService(db, clockOn("2026-08-11"), SeqIds("salary"))
    }

    @After fun close() {
        db.close()
    }

    @Test fun changingSalaryDay_stretchesOpenPeriodCreatesNextAndPreservesClosedPeriod() = runUnit {
        val open = db.budgetPeriodDao().all().single()
        val closed = open.copy(id = "closed", startsOn = "2026-06-28", endsOn = "2026-07-27")
        db.budgetPeriodDao().insert(closed)
        val limits = db.budgetLimitDao().forPeriod(open.id)
        service.updateSalaryDate(28) // same day is a no-op
        assertEquals(2, db.budgetPeriodDao().all().size)
        service.updateSalaryDate(5)
        val periods = db.budgetPeriodDao().all()
        assertEquals(closed, periods.single { it.id == closed.id })
        val stretched = periods.single { it.id == open.id }
        assertEquals("2026-07-28", stretched.startsOn)
        assertEquals("2026-09-04", stretched.endsOn)
        val next = periods.single { it.id != open.id && it.id != closed.id }
        assertEquals("2026-09-05", next.startsOn)
        assertEquals("2026-10-04", next.endsOn)
        // P7 §0.5: the period the new salary day starts is upcoming, so it starts empty and carries nothing.
        assertNull(next.carriedFromBudgetPeriodId)
        assertEquals(limits, db.budgetLimitDao().forPeriod(open.id))
        assertTrue(db.budgetLimitDao().forPeriod(next.id).isEmpty())
        assertEquals(5, db.profileDao().get()!!.monthStartDay)
        assertEquals(next.startsOn, db.profileDao().get()!!.monthStartDayEffectiveFrom)
    }

    @Test fun changingToLastDay_stretchesOpenPeriodToTheMonthsLastDay() = runUnit {
        val open = db.budgetPeriodDao().all().single()
        service.updateSalaryDate(PeriodPlanner.LAST_DAY)
        val periods = db.budgetPeriodDao().all()
        val stretched = periods.single { it.id == open.id }
        assertEquals("2026-07-28", stretched.startsOn)
        assertEquals("2026-08-30", stretched.endsOn)
        val next = periods.single { it.id != open.id }
        assertEquals("2026-08-31", next.startsOn)
        assertEquals("2026-09-29", next.endsOn)
        assertEquals(PeriodPlanner.LAST_DAY, db.profileDao().get()!!.monthStartDay)
    }

    @Test fun salaryDayLaterThisMonth_doesNotShortenTheExistingOpenPeriod() = runUnit {
        val original = db.budgetPeriodDao().all().single()
        service.updateSalaryDate(15)
        val changed = db.budgetPeriodDao().all().single { it.id == original.id }
        assertEquals("2026-09-14", changed.endsOn)
        assertTrue(changed.endsOn >= original.endsOn)
    }

    @Test fun unopenedMonths_areMaterialisedBeforeSalaryChangeWithNoClosedPeriodRewrite() = runUnit {
        val original = db.budgetPeriodDao().all().single()
        val later = SalaryDateService(db, clockOn("2026-10-12"), SeqIds("later-salary"))
        later.updateSalaryDate(5)
        val periods = db.budgetPeriodDao().all()
        assertEquals(original, periods.single { it.id == original.id })
        val current = periods.single { it.startsOn == "2026-09-28" }
        assertEquals("2026-11-04", current.endsOn)
        assertEquals("2026-11-05", periods.last().startsOn)
        assertEquals(5, db.profileDao().get()!!.monthStartDay)
    }

    @Test fun invalidSalaryDays_leaveProfilePeriodsAndLimitsUnchanged() = runUnit {
        val profile = db.profileDao().get()
        val periods = db.budgetPeriodDao().all()
        val limits = db.budgetLimitDao().forPeriod(periods.single().id)
        for (day in listOf(-1, 0, 29, 30, 32)) {
            assertFailsWith<IllegalArgumentException> { service.updateSalaryDate(day) }
            assertEquals(profile, db.profileDao().get())
            assertEquals(periods, db.budgetPeriodDao().all())
            assertEquals(limits, db.budgetLimitDao().forPeriod(periods.single().id))
        }
    }

    @Test fun overlappingLaterPeriod_refusesSalaryChangeWithoutPartialWrites() = runUnit {
        val open = db.budgetPeriodDao().all().single()
        db.budgetPeriodDao().insert(open.copy(id = "later", startsOn = "2026-08-28", endsOn = "2026-09-27"))
        val profile = db.profileDao().get()
        val periods = db.budgetPeriodDao().all()
        val limits = db.budgetLimitDao().forPeriod(open.id)
        assertFailsWith<PeriodOverlapException> { service.updateSalaryDate(5) }
        assertEquals(profile, db.profileDao().get())
        assertEquals(periods, db.budgetPeriodDao().all())
        assertEquals(limits, db.budgetLimitDao().forPeriod(open.id))
        assertTrue(db.budgetLimitDao().forPeriod("later").isEmpty())
    }

    @Test fun failureAfterStretchAndNextInsert_rollsBackAllSalaryChangeWrites() = runUnit {
        val profile = db.profileDao().get()
        val periods = db.budgetPeriodDao().all()
        val limits = db.budgetLimitDao().forPeriod(periods.single().id)
        var calls = 0
        val ids = object : IdGenerator {
            override fun newId(): String {
                calls++
                // The new period reuses the open one's id: its insert fails after the stretch has been written.
                return periods.single().id
            }
        }
        val failing = SalaryDateService(db, clockOn("2026-08-11"), ids)
        assertFailsWith<Exception> { failing.updateSalaryDate(5) }
        assertEquals(profile, db.profileDao().get())
        assertEquals(periods, db.budgetPeriodDao().all())
        assertEquals(limits, db.budgetLimitDao().forPeriod(periods.single().id))
        assertTrue(db.budgetLimitDao().forPeriod("next").isEmpty())
    }
}
