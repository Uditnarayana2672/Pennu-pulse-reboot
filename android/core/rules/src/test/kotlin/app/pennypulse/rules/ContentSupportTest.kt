package app.pennypulse.rules

import app.pennypulse.domain.content.ContentTone
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContentSupportTest {
    @Test fun placeholdersAreFilledAndAnUnknownOneMakesTheWordingUnusable() {
        assertEquals("Food is at 62%.", ContentWording.fill("{category} is at {percent}%.", mapOf("category" to "Food", "percent" to "62")))
        assertEquals("No placeholders.", ContentWording.fill("No placeholders.", emptyMap()))
        assertEquals("12 12", ContentWording.fill("{n} {n}", mapOf("n" to "12")))
        assertNull(ContentWording.fill("{category} and {who}", mapOf("category" to "Food")))
        assertEquals("100% {not a name}", ContentWording.fill("{p}% {not a name}", mapOf("p" to "100")), "braces around words with spaces are plain text")
    }

    private val now = Instant.parse("2026-08-11T06:00:00Z")
    private val today = LocalDate.of(2026, 8, 11)
    private fun item(id: String) = quoteItem(id, "s", ContentTone.REFLECTIVE)

    @Test fun theTieBreakIsTheSameForTheSameDayAndCanChangeFromDayToDay() {
        val items = listOf("a", "b", "c", "d", "e", "f").map(::item)
        val sameDay = (1..5).map { ContentRotation.pick(items, emptyMap(), now, today, 30)!!.id }.toSet()
        assertEquals(1, sameDay.size)
        val acrossDays = (0L..20L).map { ContentRotation.pick(items, emptyMap(), now, today.plusDays(it), 30)!!.id }.toSet()
        assertTrue(acrossDays.size > 1, "never-shown items take turns over the days: $acrossDays")
    }

    @Test fun leastRecentlyShownBeatsTheTieBreakAndTheWindowIsExact() {
        val items = listOf("a", "b", "c").map(::item)
        val shown = mapOf("a" to now.minus(Duration.ofDays(31)), "b" to now.minus(Duration.ofDays(60)), "c" to now.minus(Duration.ofDays(30)))
        // c was shown exactly 30 days ago: inside the window, so not allowed; b is the oldest of the rest.
        assertEquals("b", ContentRotation.pick(items, shown, now, today, 30)!!.id)
        assertNull(ContentRotation.pick(items.filter { it.id == "c" }, shown, now, today, 30))
        assertNull(ContentRotation.pick(emptyList(), emptyMap(), now, today, 30))
    }
}
