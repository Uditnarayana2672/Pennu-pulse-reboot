package app.pennypulse.domain

import app.pennypulse.domain.reminder.ReminderPlanner
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReminderPlannerTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private fun at(s: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(s), ist)

    @Test fun firesTodayWhenTheTimeIsStillAhead() =
        assertEquals(at("2026-10-23T21:00"), ReminderPlanner.next(at("2026-10-23T20:35"), LocalTime.of(21, 0)))

    @Test fun firesTomorrowOnceTodaysTimeHasPassedOrIsNow() {
        assertEquals(at("2026-10-24T21:00"), ReminderPlanner.next(at("2026-10-23T21:30"), LocalTime.of(21, 0)))
        assertEquals(at("2026-10-24T21:00"), ReminderPlanner.next(at("2026-10-23T21:00"), LocalTime.of(21, 0)))
    }

    @Test fun quietHoursMayWrapPastMidnight() {
        val start = LocalTime.of(22, 0)
        val end = LocalTime.of(7, 0)
        assertTrue(ReminderPlanner.inQuietHours(LocalTime.of(23, 30), start, end))
        assertTrue(ReminderPlanner.inQuietHours(LocalTime.of(6, 59), start, end))
        assertFalse(ReminderPlanner.inQuietHours(LocalTime.of(7, 0), start, end))
        assertFalse(ReminderPlanner.inQuietHours(LocalTime.of(21, 0), start, end))
        assertFalse(ReminderPlanner.inQuietHours(LocalTime.of(23, 0), null, null))
    }

    @Test fun storedAsHourMinuteAndShownOnATwelveHourClock() {
        assertEquals("08:05", ReminderPlanner.store(LocalTime.of(8, 5)))
        assertEquals(LocalTime.of(20, 40), ReminderPlanner.parse("20:40"))
        assertNull(ReminderPlanner.parse("9pm"))
        assertEquals("8:40 PM", ReminderPlanner.label(LocalTime.of(20, 40)))
    }
}
