package app.pennypulse.core.voice

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IdleHolderTest {
    private class Res : AutoCloseable {
        var closed = false
        override fun close() {
            closed = true
        }
    }

    private fun TestScope.holder(loads: MutableList<Res>, available: () -> Boolean = { true }) =
        IdleHolder(this, StandardTestDispatcher(testScheduler), 120_000L) { if (available()) Res().also { loads += it } else null }

    @Test fun nothingLoadsUntilTheMicOpens() = runTest {
        val loads = mutableListOf<Res>()
        val h = holder(loads)
        assertFalse(h.isLoaded)
        assertEquals(0, loads.size)
    }

    @Test fun loadsOnFirstUseAndReusesWithinTwoMinutes() = runTest {
        val loads = mutableListOf<Res>()
        val h = holder(loads)
        h.use { }
        advanceTimeBy(119_000)
        h.use { }
        assertEquals(1, loads.size)
        assertTrue(h.isLoaded)
    }

    @Test fun unloadsTwoMinutesAfterTheLastUse() = runTest {
        val loads = mutableListOf<Res>()
        val h = holder(loads)
        h.use { }
        advanceTimeBy(119_999)
        runCurrent()
        assertTrue(h.isLoaded)
        advanceTimeBy(2)
        runCurrent()
        assertFalse(h.isLoaded)
        assertTrue(loads.single().closed)
        h.use { }
        assertEquals(2, loads.size)
    }

    @Test fun noModelOrNotAllowedMeansNullAndNothingLoaded() = runTest {
        val loads = mutableListOf<Res>()
        var allowed = false
        val h = holder(loads) { allowed }
        assertNull(h.use { 1 })
        allowed = true
        assertEquals(1, h.use { 1 })
    }

    @Test fun releaseUnloadsNowAndTheNextUseLoadsAgain() = runTest {
        val loads = mutableListOf<Res>()
        val h = holder(loads)
        h.use { }
        h.release()
        assertFalse(h.isLoaded)
        assertTrue(loads.single().closed)
        h.use { }
        assertEquals(2, loads.size)
    }

    @Test fun memoryPressureReleaseWaitsForARunningSession() = runTest {
        val loads = mutableListOf<Res>()
        val h = holder(loads)
        val gate = CompletableDeferred<Unit>()
        val running = launch { h.use { gate.await() } }
        runCurrent()
        h.releaseAsync()
        runCurrent()
        assertFalse(loads.single().closed, "never free the model under a running recogniser")
        gate.complete(Unit)
        running.join()
        runCurrent()
        assertTrue(loads.single().closed)
        assertFalse(h.isLoaded)
    }

    @Test fun aNewUseCancelsThePendingUnload() = runTest {
        val loads = mutableListOf<Res>()
        val h = holder(loads)
        h.use { }
        advanceTimeBy(100_000)
        h.use { }
        advanceTimeBy(100_000)
        runCurrent()
        assertTrue(h.isLoaded)
        advanceTimeBy(30_000)
        runCurrent()
        assertFalse(h.isLoaded)
    }
}
