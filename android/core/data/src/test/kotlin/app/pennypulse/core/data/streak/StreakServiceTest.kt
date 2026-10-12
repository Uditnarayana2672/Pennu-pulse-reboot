package app.pennypulse.core.data.streak

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.budget.TransactionDraft
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.home.HomeRepository
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.money.Money
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StreakServiceTest {
    private lateinit var db: PennyDatabase

    @Before fun open() {
        db = newDb()
        onboard(db, clock = clockOn("2026-08-01"))
    }

    @After fun close() = db.close()

    private suspend fun logOn(day: String, id: String) {
        val food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        TransactionRepository(db, clockOn(day), SeqIds(id)).save(TransactionDraft(id, AddMode.EXPENSE, Money(100), categoryId = food))
    }

    private fun service(day: String) = StreakService(db, clockOn(day), SeqIds("s$day"))

    /** C-13: unopened for days, the rollover walks each missed day in order, spending this month's two freezes, then breaks. */
    @Test fun anElevenDayAbsenceWalksEveryDayUsesBothFreezesAndBreaks() = runUnit {
        listOf("2026-08-01", "2026-08-02", "2026-08-03").forEachIndexed { i, d -> logOn(d, "e$i") }
        val s = service("2026-08-15").rollover()!!
        assertEquals(0, s.current)
        assertEquals(3, s.longest)
        assertEquals(0, s.freezesLeft)
        assertEquals(listOf("2026-08-04", "2026-08-05"), s.freezeDays.map { it.toString() })
        assertTrue(db.habitLogDao().get(LocalUser.ID, "2026-08-04")!!.freezeUsed)
        assertTrue(db.habitLogDao().get(LocalUser.ID, "2026-08-05")!!.freezeUsed)
        assertNull(db.habitLogDao().get(LocalUser.ID, "2026-08-06"))
        assertEquals(0, db.streakDao().get()!!.current)
    }

    /** S-HO-11: idempotent; running twice changes nothing. */
    @Test fun runningTheRolloverTwiceWritesTheSameState() = runUnit {
        logOn("2026-08-01", "a")
        logOn("2026-08-02", "b")
        service("2026-08-04").rollover()
        val first = db.streakDao().get()
        val logs = db.habitLogDao().count()
        service("2026-08-04").rollover()
        assertEquals(first, db.streakDao().get())
        assertEquals(logs, db.habitLogDao().count())
    }

    /** C-14: a clock moved back before the last evaluation writes nothing. */
    @Test fun aBackwardsClockIsIgnoredAndWritesNothing() = runUnit {
        logOn("2026-08-01", "a")
        service("2026-08-10").rollover()
        val before = db.streakDao().get()
        assertNull(service("2026-08-03").rollover())
        assertEquals(before, db.streakDao().get())
    }

    @Test fun freezesResetOnTheFirstOfTheMonth() = runUnit {
        logOn("2026-08-01", "a")
        val s = service("2026-09-01").rollover()!!
        assertEquals(2, s.freezesLeft)
        assertEquals("2026-09-01", db.streakDao().get()!!.freezesResetOn)
    }

    @Test fun homeTurnsFromNoTransactionsToInsufficientDataToReadyAndOffersTheCatchUp() = runUnit {
        // The onboarding period runs 28 Jul - 27 Aug.
        val early = HomeRepository(db, clockOn("2026-07-29"), service("2026-07-29")).observe().first()
        assertEquals(HomeState.NoTransactions, early.state)
        logOn("2026-08-01", "a")
        val ready = HomeRepository(db, clockOn("2026-08-03"), service("2026-08-03")).observe().first()
        assertEquals(HomeState.Ready, ready.state)
        assertTrue(ready.catchUp) // logged on the 1st, missed the 2nd
        assertNotNull(ready.nudge)
        assertNotNull(ready.forecast)
    }
}
