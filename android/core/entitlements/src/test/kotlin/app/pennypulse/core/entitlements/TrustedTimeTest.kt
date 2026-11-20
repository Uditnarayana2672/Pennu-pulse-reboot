package app.pennypulse.core.entitlements

import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class TrustedTimeTest {
    private val clock = MutableClock()
    private val mono = FakeMonotonic()
    private val saved = mutableListOf<TimeAnchor>()

    private fun time(anchor: TimeAnchor = TimeAnchor.NONE) = TrustedTime(clock, mono, anchor) { saved += it }

    private fun TrustedTime.after(d: Duration) = also {
        mono.advance(d)
        clock.now = clock.now.plus(d)
    }

    @Test fun withNoServerWordItIsThePhonesClock() {
        assertEquals(T0, time().now())
    }

    @Test fun movingTheClockBackAfterASyncDoesNotGoBackInTime() {
        val t = time()
        t.sawServerTime(T0)
        t.after(Duration.ofDays(8)) // 8 days really pass
        assertEquals(T0.plusDays(8), t.now())
        clock.now = T0.plusDays(1) // the user sets the date back to when the plan was good
        assertEquals(T0.plusDays(8), t.now(), "still 8 days on: the running time since the server's word is counted")
    }

    @Test fun movingTheClockBackAfterARebootIsHeldByTheHighestDateEverSeen() {
        val first = time()
        first.sawServerTime(T0)
        first.after(Duration.ofDays(8))
        first.now() // the high-water mark is saved
        val reloaded = TimeAnchor(saved.last().serverMillis, saved.last().elapsedMillis, saved.last().bootId, saved.last().highestWallMillis)

        mono.boot = "boot-2"
        mono.elapsed = 5 // elapsed time restarts at boot
        clock.now = T0.plusDays(1)
        assertEquals(T0.plusDays(8), time(reloaded).now())
    }

    @Test fun movingTheClockForwardOnlyMakesThingsExpireSooner() {
        val t = time()
        t.sawServerTime(T0)
        clock.now = T0.plusDays(30)
        assertEquals(T0.plusDays(30), t.now())
    }

    @Test fun aFreshServerWordIsTheTruthEvenIfItIsEarlierThanAWrongForwardClock() {
        val t = time()
        t.sawServerTime(T0)
        clock.now = T0.plusDays(30) // wrong date, set by mistake
        assertEquals(T0.plusDays(30), t.now())
        clock.now = T0.plusDays(1) // fixed again
        t.sawServerTime(T0.plusDays(1)) // the next real sync
        assertEquals(T0.plusDays(1), t.now())
    }

    @Test fun theAnchorIsHandedOutToBeSavedOnASyncAndWhenTheHighWaterMarkMovesByAMinute() {
        val t = time()
        t.sawServerTime(T0)
        assertEquals(1, saved.size)
        t.after(Duration.ofSeconds(30)).now()
        assertEquals(1, saved.size, "no write for every call")
        t.after(Duration.ofSeconds(40)).now()
        assertTrue(saved.size >= 2)
    }

    @Test fun resetForgetsEverything() {
        val t = time()
        t.sawServerTime(T0.plusDays(100))
        t.reset()
        assertEquals(T0, t.now())
    }
}
