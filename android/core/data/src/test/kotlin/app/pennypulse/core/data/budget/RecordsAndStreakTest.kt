package app.pennypulse.core.data.budget

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecordsAndStreakTest {
    private lateinit var db: PennyDatabase
    private var clock: Clock = clockOn("2026-08-11")
    private val ids = SeqIds("r")

    private fun txns() = TransactionRepository(db, clock, ids)
    private fun streaks() = StreakService(db, clock, SeqIds("s"))

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id
    private suspend fun expense(id: String, key: String, amount: Long, date: String? = null, account: String? = null) =
        txns().save(TransactionDraft(id, AddMode.EXPENSE, Money(amount), categoryId = cat(key), accountId = account, date = date?.let(LocalDate::parse)))

    private fun edit(row: app.pennypulse.core.database.entity.TxnEntity, categoryId: String?, date: String = row.occurredOnLocal) = TxnEdit(
        Money(row.amountMinor),
        categoryId,
        LocalDate.parse(date),
        row.note,
        row.merchant,
        row.bucket?.let(Bucket::parse),
        row.why?.let { w -> Why.entries.first { it.stored == w } },
        row.accountId,
    )

    @Test fun editChangesTheFieldsAndRederivesBucketAndWhy() = runUnit {
        expense("e", "food", 10_000)
        val row = db.txnDao().get("e")!!
        txns().edit(
            "e",
            edit(row, cat("groceries")).copy(amount = Money(15_050), note = "weekly", merchant = " BigBasket ", bucket = Bucket.NEEDS, why = Why.IMPULSE),
        )
        val after = db.txnDao().get("e")!!
        assertEquals(15_050L, after.amountMinor)
        assertEquals("NEEDS", after.bucket)
        assertNull(after.why) // why is kept only for a WANTS bucket
        assertEquals("BigBasket", after.merchant)
        assertEquals("weekly", after.note)
        assertEquals(row.version + 1, after.version)
        assertEquals(row.createdOnLocal, after.createdOnLocal) // "logged on" never changes
    }

    @Test fun editRefusesAWrongKindAndAnEmptyAmount() = runUnit {
        expense("e", "food", 10_000)
        val row = db.txnDao().get("e")!!
        assertFailsWith<IllegalArgumentException> { txns().edit("e", edit(row, cat("salary"))) }
        assertFailsWith<IllegalArgumentException> { txns().edit("e", edit(row, cat("food")).copy(amount = Money.ZERO)) }
        assertEquals(10_000L, db.txnDao().get("e")!!.amountMinor)
    }

    @Test fun aDateEditAcrossAPeriodBoundaryKeepsBothPeriodsReconciled() = runUnit {
        val food = cat("food")
        expense("a", "food", 40_000)
        expense("b", "food", 25_000)
        val current = db.budgetPeriodDao().all().single()
        val row = db.txnDao().get("a")!!
        txns().edit("a", edit(row, food, "2026-07-20"))
        val periods = db.budgetPeriodDao().all()
        assertEquals(2, periods.size)
        val older = periods.first()
        assertEquals(older.id, db.txnDao().get("a")!!.budgetPeriodId)
        assertEquals(25_000L, db.txnDao().spentByCategory(current.id).single().spentMinor)
        assertEquals(40_000L, db.txnDao().spentByCategory(older.id).single().spentMinor)
        // Nothing was lost or double counted: the two periods still add up to everything logged.
        val total = periods.sumOf { p -> db.txnDao().spentByCategory(p.id).sumOf { it.spentMinor } }
        assertEquals(65_000L, total)
        assertEquals("2026-08-11", db.txnDao().get("a")!!.createdOnLocal)
    }

    @Test fun editingATransferAmountMovesBothLegsAndTheDerivedBalances() = runUnit {
        val accounts = AccountRepository(db, clock, SeqIds("a"))
        val a = accounts.save(null, "A", "x", "bank", 1_000_000)
        val b = accounts.save(null, "B", "x", "bank", 0)
        val later = TransactionRepository(db, Clock.offset(clock, Duration.ofMinutes(5)), ids)
        later.save(TransactionDraft("tr", AddMode.TRANSFER, Money(100_000), fromAccountId = a, toAccountId = b))
        val row = db.txnDao().get("tr")!!
        later.edit("tr", TxnEdit(Money(250_000), null, LocalDate.parse("2026-08-11"), "rent split", null, null, null, null))
        val legs = listOf(db.txnDao().get("tr")!!, db.txnDao().get(row.transferPeerTxnId!!)!!)
        assertEquals(setOf(250_000L), legs.map { it.amountMinor }.toSet())
        assertEquals(setOf("rent split"), legs.map { it.note }.toSet())
        val view = AccountRepository(db, Clock.offset(clock, Duration.ofMinutes(10)), SeqIds("a2"))
        assertEquals(750_000L, view.getDerivedBalance(a))
        assertEquals(250_000L, view.getDerivedBalance(b))
    }

    @Test fun duplicateCopiesTheRowDatedTodayThroughTheOrdinarySavePath() = runUnit {
        expense("old", "food", 10_000, date = "2026-07-20")
        val summary = txns().duplicate("old")
        assertFalse(summary.duplicate)
        val copy = db.txnDao().between("2026-08-11", "2026-08-11").single()
        assertNotEquals("old", copy.id)
        assertEquals("2026-08-11", copy.occurredOnLocal)
        assertEquals(10_000L, copy.amountMinor)
        assertEquals("WANTS", copy.bucket)
        assertEquals("2026-08-11", copy.createdOnLocal)
        assertNotNull(db.habitLogDao().get(LocalUser.ID, "2026-08-11"))
    }

    @Test fun aTransferCanNotBeDuplicated() = runUnit {
        val accounts = AccountRepository(db, clock, SeqIds("a"))
        val a = accounts.save(null, "A", "x", "bank", 1_000)
        val b = accounts.save(null, "B", "x", "bank", 0)
        txns().save(TransactionDraft("tr", AddMode.TRANSFER, Money(100), fromAccountId = a, toAccountId = b))
        assertFailsWith<IllegalArgumentException> { txns().duplicate("tr") }
        assertFailsWith<IllegalArgumentException> { txns().duplicate(db.txnDao().get("tr")!!.transferPeerTxnId!!) }
        assertEquals(2, db.txnDao().count()) // still exactly the pair
    }

    @Test fun deletingEitherLegOfATransferRemovesBoth() = runUnit {
        val accounts = AccountRepository(db, clock, SeqIds("a"))
        val a = accounts.save(null, "A", "x", "bank", 1_000)
        val b = accounts.save(null, "B", "x", "bank", 0)
        txns().save(TransactionDraft("tr", AddMode.TRANSFER, Money(100), fromAccountId = a, toAccountId = b))
        val peer = db.txnDao().get("tr")!!.transferPeerTxnId!!
        txns().delete(peer) // the incoming leg
        assertNotNull(db.txnDao().get("tr")!!.deletedAt)
        assertNotNull(db.txnDao().get(peer)!!.deletedAt)
        assertEquals(2, db.txnDao().count()) // soft delete: the rows remain
        assertFailsWith<IllegalStateException> { txns().delete("tr") }
    }

    @Test fun deleteIsSoftRecomputesBalancesAndNeverClearsAStreakDay() = runUnit {
        val accounts = AccountRepository(db, clock, SeqIds("a"))
        val a = accounts.save(null, "A", "x", "bank", 500_000)
        val later = Clock.offset(clock, Duration.ofMinutes(5))
        val repo = TransactionRepository(db, later, ids)
        repo.save(TransactionDraft("e", AddMode.EXPENSE, Money(120_000), categoryId = cat("food"), accountId = a))
        val view = AccountRepository(db, Clock.offset(clock, Duration.ofMinutes(10)), SeqIds("a2"))
        assertEquals(380_000L, view.getDerivedBalance(a))
        val habitBefore = db.habitLogDao().get(LocalUser.ID, "2026-08-11")
        repo.delete("e")
        assertNotNull(db.txnDao().get("e")!!.deletedAt)
        assertEquals(500_000L, view.getDerivedBalance(a)) // no repair step: the figure just recomputes
        assertEquals(habitBefore, db.habitLogDao().get(LocalUser.ID, "2026-08-11"))
        assertTrue(db.txnDao().manualCreatedDates().contains("2026-08-11"))
        assertEquals(0, db.txnDao().spentByCategory(db.budgetPeriodDao().all().single().id).size)
    }

    @Test fun anIncomeRowEditsLikeAnExpenseButKeepsItsKind() = runUnit {
        txns().save(TransactionDraft("i", AddMode.INCOME, Money(2_000_000), categoryId = cat("salary")))
        val row = db.txnDao().get("i")!!
        txns().edit("i", edit(row, cat("freelance")).copy(amount = Money(2_100_000)))
        assertEquals(cat("freelance"), db.txnDao().get("i")!!.categoryId)
        assertNull(db.txnDao().get("i")!!.bucket)
        assertFailsWith<IllegalArgumentException> { txns().edit("i", edit(row, cat("food"))) }
    }

    // ---- streak persistence (C-13, C-14, S-HO-10, S-HO-11) ----

    private suspend fun logOn(date: String, id: String) {
        clock = clockOn(date)
        expense(id, "food", 1_000)
    }

    @Test fun rolloverIsIdempotentAndPersistsTheCache() = runUnit {
        logOn("2026-08-09", "a")
        logOn("2026-08-10", "b")
        clock = clockOn("2026-08-11")
        val first = streaks().rollover()!!
        val row1 = db.streakDao().get()
        val second = streaks().rollover()!!
        assertEquals(first, second)
        assertEquals(row1, db.streakDao().get())
        assertEquals(2, row1!!.current)
        assertEquals(2, db.habitLogDao().freezeDays(LocalUser.ID).size + 2) // two logged days, no freeze needed yet
    }

    @Test fun anElevenDayAbsenceWalksEveryMissedDayConsumingFreezesThenBreaking() = runUnit {
        listOf("2026-08-01", "2026-08-02", "2026-08-03").forEachIndexed { i, d -> logOn(d, "x$i") }
        clock = clockOn("2026-08-14") // 10 days later: Aug 4..13 missed
        val snap = streaks().rollover()!!
        val freezes = db.habitLogDao().freezeDays(LocalUser.ID).map { it.localDate }
        assertEquals(listOf("2026-08-04", "2026-08-05"), freezes) // two automatic freezes, in order
        assertEquals(0, snap.current)
        assertEquals(3, snap.longest) // frozen days keep a streak alive but never add to it
        assertEquals(0, snap.freezesLeft)
        assertTrue(db.habitLogDao().freezeDays(LocalUser.ID).all { it.txnCount == 0 && !it.zeroSpendConfirmed })
        // Running again changes nothing.
        streaks().rollover()
        assertEquals(freezes, db.habitLogDao().freezeDays(LocalUser.ID).map { it.localDate })
    }

    @Test fun freezesResetOnTheFirstDayOfTheMonthAndNeverAccumulate() = runUnit {
        logOn("2026-08-29", "a")
        clock = clockOn("2026-09-02") // misses Aug 30 and 31 (August's two freezes) then Sep 1 (a fresh one)
        val snap = streaks().rollover()!!
        assertEquals(listOf("2026-08-30", "2026-08-31", "2026-09-01"), db.habitLogDao().freezeDays(LocalUser.ID).map { it.localDate })
        assertEquals(1, snap.freezesLeft)
        assertEquals("2026-09-01", snap.freezesResetOn.toString())
        assertTrue(snap.currentThroughYesterday >= 1) // alive: the freezes covered the gap
    }

    @Test fun aBackwardsClockWritesNothing() = runUnit {
        logOn("2026-08-09", "a")
        clock = clockOn("2026-08-11")
        streaks().rollover()
        val before = db.streakDao().get()
        val freezeBefore = db.habitLogDao().freezeDays(LocalUser.ID)
        clock = clockOn("2026-08-05") // the phone's date was moved back
        assertNull(streaks().rollover())
        assertEquals(before, db.streakDao().get())
        assertEquals(freezeBefore, db.habitLogDao().freezeDays(LocalUser.ID))
    }

    @Test fun backfillingAPastDateDoesNotEarnThatDay() = runUnit {
        clock = clockOn("2026-08-11")
        expense("b", "food", 1_000, date = "2026-08-05")
        val snap = streaks().snapshot()!!
        assertTrue(snap.loggedToday) // created today
        assertEquals(1, snap.current)
        assertEquals(0, snap.currentThroughYesterday)
    }

    @Test fun missedExactlyOneDayOffersTheCatchUp() = runUnit {
        logOn("2026-08-08", "a")
        logOn("2026-08-09", "b")
        clock = clockOn("2026-08-11") // Aug 10 missed
        assertTrue(streaks().snapshot()!!.missedYesterday)
        logOn("2026-08-11", "c")
        // logging today does not erase the fact that yesterday was missed, but a freeze covers it automatically
        assertEquals(listOf("2026-08-10"), streaks().rollover()!!.freezeDays.map { it.toString() })
    }
}
