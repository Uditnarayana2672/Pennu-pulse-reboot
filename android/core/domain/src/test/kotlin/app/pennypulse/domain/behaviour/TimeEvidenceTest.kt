package app.pennypulse.domain.behaviour

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P17 part B: every row of the LLD 23 §4.1 table, one named test each. Never a made-up time. */
class TimeEvidenceTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.parse("2026-11-24")
    private fun at(date: LocalDate, time: String, zone: ZoneId = ist) = date.atTime(LocalTime.parse(time)).atZone(zone).toInstant()
    private val evening = at(today, "21:15")

    @Test fun singleManualEntryForTodayIsTheSaveTimeAsLogging() {
        val e = TimeEvidenceRules.forCapture(null, null, null, at(today, "13:07"), ist)
        assertEquals(at(today, "13:07"), e.occurredAt)
        assertEquals(TimeBasis.LOGGING, e.basis)
        assertNull(e.daypart, "the save time is not the user's word for the part of the day")
    }

    @Test fun justPaidIsTheSaveTimeAsApproximate() {
        val e = TimeEvidenceRules.forCapture(null, StatedTime.JustNow, null, at(today, "13:07"), ist)
        assertEquals(at(today, "13:07"), e.occurredAt)
        assertEquals(TimeBasis.USER_APPROX to 15, e.basis to e.windowMin)
    }

    @Test fun yesterdayAroundOneLunchIsYesterdayAtOneApproximate() {
        val e = TimeEvidenceRules.forCapture(today.minusDays(1), StatedTime.Approx(LocalTime.of(13, 0)), Daypart.LUNCH, evening, ist)
        assertEquals(at(today.minusDays(1), "13:00"), e.occurredAt)
        assertEquals(TimeBasis.USER_APPROX to 30, e.basis to e.windowMin)
        assertEquals(Daypart.LUNCH, e.daypart)
    }

    @Test fun lunchSaidAtNightIsADaypartNeverTheClock() {
        val e = TimeEvidenceRules.forCapture(null, null, Daypart.LUNCH, evening, ist)
        assertEquals(TimeBasis.DAYPART to 120, e.basis to e.windowMin)
        assertEquals(Daypart.LUNCH, e.daypart)
        assertFalse(e.basis.hasClock, "21:15 is only the sort key")
        assertEquals(evening, e.occurredAt, "today keeps the save time as its sort key so a morning balance anchor still counts it")
    }

    @Test fun aPastDatePickedWithNoTimeIsUnknownAtTheStartOfTheDayNotNoon() {
        val e = TimeEvidenceRules.forCapture(today.minusDays(3), null, null, evening, ist)
        assertEquals(TimeBasis.UNKNOWN, e.basis)
        assertEquals(today.minusDays(3).atStartOfDay(ist).toInstant(), e.occurredAt)
        assertNull(e.windowMin)
    }

    @Test fun aBatchLoggedAtNightKeepsEachEntrysOwnPartOfDay() {
        val lunch = TimeEvidenceRules.forCapture(null, null, Daypart.LUNCH, evening, ist)
        val auto = TimeEvidenceRules.forCapture(null, null, null, evening, ist)
        val dinner = TimeEvidenceRules.forCapture(null, null, Daypart.DINNER, evening, ist)
        assertEquals(listOf(TimeBasis.DAYPART, TimeBasis.LOGGING, TimeBasis.DAYPART), listOf(lunch, auto, dinner).map { it.basis })
        assertEquals(listOf(Daypart.LUNCH, null, Daypart.DINNER), listOf(lunch, auto, dinner).map { it.daypart })
    }

    @Test fun anSmsWithTheBanksTimeIsSourceExact() {
        val e = TimeEvidenceRules.forSms(SmsTiming(today, LocalTime.of(13, 5), at(today, "13:08")), ist)
        assertEquals(at(today, "13:05"), e.occurredAt)
        assertEquals(TimeBasis.SOURCE_EXACT, e.basis)
        assertEquals(at(today, "13:08"), e.sourceAt)
    }

    @Test fun anSmsWithoutATimeOnTheDayItArrivesIsTheArrivalEstimate() {
        val e = TimeEvidenceRules.forSms(SmsTiming(null, null, at(today, "13:08")), ist)
        assertEquals(at(today, "13:08"), e.occurredAt)
        assertEquals(TimeBasis.ALERT_ARRIVAL to 15, e.basis to e.windowMin)
    }

    @Test fun aMidnightAlertKeepsTheBanksDateAndHasNoTime() {
        // DS-17: "30 Nov" arriving at 00:03 on 1 Dec belongs to November, once.
        val nov30 = LocalDate.parse("2026-11-30")
        val e = TimeEvidenceRules.forSms(SmsTiming(nov30, null, at(nov30.plusDays(1), "00:03")), ist)
        assertEquals(nov30, e.occurredOn)
        assertEquals(TimeBasis.UNKNOWN, e.basis)
        assertEquals(nov30.atStartOfDay(ist).toInstant(), e.occurredAt)
    }

    @Test fun aLateBankTimeBeforeMidnightStaysOnItsDay() {
        val nov30 = LocalDate.parse("2026-11-30")
        val e = TimeEvidenceRules.forSms(SmsTiming(nov30, LocalTime.of(23, 58), at(nov30.plusDays(1), "00:03")), ist)
        assertEquals(nov30, e.occurredOn)
        assertEquals(TimeBasis.SOURCE_EXACT, e.basis)
    }

    @Test fun aTimeTheUserSetsIsExactAndAuthoritative() {
        val logged = TimeEvidenceRules.forCapture(null, null, null, evening, ist)
        val e = TimeEvidenceRules.forEdit(logged, today, TimeChange.Set(LocalTime.of(13, 5)), evening, ist)
        assertEquals(at(today, "13:05"), e.occurredAt)
        assertEquals(TimeBasis.USER_EXACT to 1, e.basis to e.windowMin)
        assertEquals(Daypart.LUNCH, e.daypart)
    }

    @Test fun movingTheDateDropsALoggingTimeButKeepsTheUsersTime() {
        val logged = TimeEvidenceRules.forCapture(null, null, null, evening, ist)
        val moved = TimeEvidenceRules.forEdit(logged, today.minusDays(1), TimeChange.Keep, evening, ist)
        assertEquals(TimeBasis.UNKNOWN, moved.basis)
        assertEquals(today.minusDays(1).atStartOfDay(ist).toInstant(), moved.occurredAt, "no more 12:00 on a date edit")

        val said = TimeEvidenceRules.forCapture(null, StatedTime.Exact(LocalTime.of(13, 5)), null, evening, ist)
        val kept = TimeEvidenceRules.forEdit(said, today.minusDays(1), TimeChange.Keep, evening, ist)
        assertEquals(at(today.minusDays(1), "13:05"), kept.occurredAt)
        assertEquals(TimeBasis.USER_EXACT, kept.basis)
    }

    @Test fun timeUnknownClearsTheTime() {
        val said = TimeEvidenceRules.forCapture(today.minusDays(2), StatedTime.Exact(LocalTime.of(9, 0)), null, evening, ist)
        val e = TimeEvidenceRules.forEdit(said, said.occurredOn, TimeChange.Clear, evening, ist)
        assertEquals(TimeBasis.UNKNOWN, e.basis)
        assertNull(e.daypart)
    }

    @Test fun anUnchangedEditKeepsEverything() {
        val sms = TimeEvidenceRules.forSms(SmsTiming(today, LocalTime.of(13, 5), at(today, "13:08")), ist)
        assertEquals(sms, TimeEvidenceRules.forEdit(sms, today, TimeChange.Keep, evening, ist))
    }

    @Test fun aClockIsShownOnlyWhenTheBasisHasOne() {
        assertTrue(TimeBasis.entries.filter { it.hasClock }.none { it == TimeBasis.DAYPART || it == TimeBasis.UNKNOWN })
        assertEquals(TimeBasis.UNKNOWN, TimeBasis.parse("bogus"))
        assertEquals(Daypart.NIGHT, Daypart.of(LocalTime.of(23, 50)))
        assertEquals(Daypart.MORNING, Daypart.of(LocalTime.of(8, 0)))
    }
}
