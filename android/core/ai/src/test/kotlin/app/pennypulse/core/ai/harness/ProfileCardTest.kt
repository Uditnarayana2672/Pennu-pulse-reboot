package app.pennypulse.core.ai.harness

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import org.junit.Test

/** The profile card of an explanation (LLD 21 §11.1): three approved fields, worked out from what the phone already knows. */
class ProfileCardTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.parse("2026-11-22")

    private fun months(since: String?) = ProfileCard.of(false, 0, since?.let(Instant::parse), today, ist).monthsUsing

    @Test fun monthsAreWholeMonthsSinceTheProfileWasMade() {
        assertEquals(0, months("2026-11-22T05:00:00Z"), "made today")
        assertEquals(0, months("2026-10-23T05:00:00Z"), "a day short of a month is not a month")
        assertEquals(1, months("2026-10-22T05:00:00Z"))
        assertEquals(12, months("2025-11-22T05:00:00Z"))
        assertEquals(14, months("2025-09-01T05:00:00Z"))
    }

    @Test fun theDayIsReadInThePhonesTimeZoneNotUtc() {
        // 21 Oct 20:00 UTC is already 22 Oct in India, so a month has passed by 22 Nov.
        assertEquals(1, months("2026-10-21T20:00:00Z"))
    }

    @Test fun anUnknownOrFutureDateIsZeroNeverNegative() {
        assertEquals(0, months(null))
        assertEquals(0, months("2027-03-01T00:00:00Z"))
    }

    @Test fun theStreakAndTheToneAreCarriedAndAStreakIsNeverNegative() {
        assertEquals(ProfileCard(encouragingOnly = true, streakDays = 45, monthsUsing = 0), ProfileCard.of(true, 45, null, today, ist))
        assertEquals(0, ProfileCard.of(false, -3, null, today, ist).streakDays)
    }
}
