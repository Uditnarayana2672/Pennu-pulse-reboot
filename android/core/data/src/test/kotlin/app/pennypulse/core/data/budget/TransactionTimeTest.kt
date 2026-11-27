package app.pennypulse.core.data.budget

import app.pennypulse.core.data.IST
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.SmsTiming
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.behaviour.TimeBasis
import app.pennypulse.domain.behaviour.TimeChange
import app.pennypulse.domain.behaviour.TimeEvidenceRules
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.money.Money
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P17 part B on the real save and edit paths: time basis per LLD 23 §4.1, no 12:00, logging sessions, own time zone. */
@RunWith(RobolectricTestRunner::class)
class TransactionTimeTest {
    private lateinit var db: PennyDatabase
    private val day = LocalDate.parse("2026-08-11")
    private var now: Instant = day.atTime(13, 5).atZone(IST).toInstant()
    private var zone: ZoneId = IST
    private val clock: Clock = object : Clock() {
        override fun getZone(): ZoneId = this@TransactionTimeTest.zone

        override fun withZone(zone: ZoneId?): Clock = this

        override fun instant(): Instant = now
    }

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private fun repo() = TransactionRepository(db, clock, SeqIds("t"))
    private suspend fun food() = db.categoryDao().allLive().first { it.templateKey == "food" }.id
    private suspend fun row(id: String) = db.txnDao().get(id)!!
    private suspend fun log(id: String, date: LocalDate? = null, time: StatedTime? = null, part: Daypart? = null, channel: Channel = Channel.MANUAL) =
        repo().save(TransactionDraft(id, AddMode.EXPENSE, Money(21_500), categoryId = food(), date = date, time = time, daypart = part, channel = channel))

    private fun at(date: LocalDate, hh: Int, mm: Int) = date.atTime(hh, mm).atZone(IST).toInstant().toString()

    @Test fun aKeypadEntryForTodayIsItsLoggingTimeWithItsZone() = runUnit {
        log("a")
        val r = row("a")
        assertEquals("logging", r.timeBasis)
        assertEquals(at(day, 13, 5), r.occurredAt)
        assertEquals("keypad", r.entryMethod)
        assertEquals("Asia/Kolkata", org.json.JSONObject(r.metadata).getString("tz"))
    }

    @Test fun aBackdatedEntryIsUnknownAtTheStartOfItsDayNeverNoon() = runUnit {
        log("b", date = day.minusDays(2))
        val r = row("b")
        assertEquals("unknown", r.timeBasis)
        assertEquals(day.minusDays(2).atStartOfDay(IST).toInstant().toString(), r.occurredAt)
        assertNotEquals(at(day.minusDays(2), 12, 0), r.occurredAt)
    }

    @Test fun voiceAndChatRowsSayHowTheyWereEntered() = runUnit {
        log("v", channel = Channel.VOICE)
        log("c", channel = Channel.CHAT)
        assertEquals(listOf("voice", "nl_text"), listOf(row("v").entryMethod, row("c").entryMethod))
    }

    @Test fun entriesSavedWithinThreeMinutesShareOneLoggingSession() = runUnit {
        log("first")
        now = now.plusSeconds(100)
        log("second")
        now = now.plusSeconds(170)
        log("third")
        now = now.plusSeconds(4 * 60)
        log("later")
        assertEquals(listOf("first", "first", "first", "later"), listOf("first", "second", "third", "later").map { row(it).loggingSessionId })
    }

    @Test fun aTimeTheUserSetsIsExactAndADateMoveWithoutOneDropsTheLoggingTime() = runUnit {
        log("e")
        repo().edit("e", TxnEdit(Money(21_500), food(), day, null, null, time = TimeChange.Set(LocalTime.of(12, 50))))
        assertEquals("user_exact" to at(day, 12, 50), row("e").timeBasis to row("e").occurredAt)

        log("m")
        repo().edit("m", TxnEdit(Money(21_500), food(), day.minusDays(1), null, null))
        assertEquals("unknown" to day.minusDays(1).atStartOfDay(IST).toInstant().toString(), row("m").timeBasis to row("m").occurredAt)
    }

    @Test fun anEditThatTouchesNothingAboutTimeKeepsIt() = runUnit {
        log("k", time = StatedTime.Approx(LocalTime.of(13, 0)), part = Daypart.LUNCH)
        repo().edit("k", TxnEdit(Money(30_000), food(), day, "changed", null))
        val r = row("k")
        assertEquals(Triple("user_approx", 30, "lunch"), Triple(r.timeBasis, r.timeWindowMin, r.daypart))
        assertEquals(at(day, 13, 0), r.occurredAt)
    }

    /** LLD 23 §14 "Same money, three capture paths": ₹215 lands on the right date each time; a clock is claimed only where earned. */
    @Test fun sameMoneyThreeCapturePaths() = runUnit {
        // 1. Logged at lunch time.
        now = day.atTime(13, 5).atZone(IST).toInstant()
        log("lunchtime")
        // 2. Logged in a night batch with the word "lunch".
        now = day.atTime(21, 15).atZone(IST).toInstant()
        log("batch", part = Daypart.LUNCH)
        // 3. A delayed bank alert (no SMS writer yet: the parser contract decides the date and basis).
        val sms = TimeEvidenceRules.forSms(SmsTiming(day, LocalTime.of(13, 4), day.plusDays(1).atTime(0, 2).atZone(IST).toInstant()), IST)

        assertEquals(
            listOf(day, day, day),
            listOf(LocalDate.parse(row("lunchtime").occurredOnLocal), LocalDate.parse(row("batch").occurredOnLocal), sms.occurredOn),
        )
        assertEquals(
            listOf(TimeBasis.LOGGING, TimeBasis.DAYPART, TimeBasis.SOURCE_EXACT),
            listOf(TimeBasis.parse(row("lunchtime").timeBasis), TimeBasis.parse(row("batch").timeBasis), sms.basis),
        )
        // Totals never depend on time: both saved rows count in full.
        assertEquals(43_000L, db.txnDao().spentByCategory(row("batch").budgetPeriodId!!).single { it.categoryId == food() }.spentMinor)
    }

    /** DS-16: the phone moves to UTC; the stored date never moves and the time line keeps the row's own zone. */
    @Test fun aTimeZoneChangeKeepsDatesAndTheRowsOwnTime() = runUnit {
        now = day.atTime(0, 30).atZone(IST).toInstant() // 19:00 UTC the day before
        log("tz", time = StatedTime.Exact(LocalTime.of(0, 30)))
        zone = ZoneOffset.UTC
        now = day.atTime(12, 0).atZone(ZoneOffset.UTC).toInstant()
        repo().edit("tz", TxnEdit(Money(21_500), food(), day, "note only", null))
        val r = row("tz")
        assertEquals(day.toString(), r.occurredOnLocal)
        assertEquals(LocalTime.of(0, 30), repo().prefill("tz")!!.time.clock)
    }
}
