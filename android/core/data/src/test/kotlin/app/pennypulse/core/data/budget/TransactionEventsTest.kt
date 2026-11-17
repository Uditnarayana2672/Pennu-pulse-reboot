package app.pennypulse.core.data.budget

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.event.DomainEvent
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.event.TransactionDeleted
import app.pennypulse.domain.event.TransactionSaved
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A1 / S4-C3 / LLD 03 §4: the save, edit and delete use cases tell the bus only after their transaction committed. */
@RunWith(RobolectricTestRunner::class)
class TransactionEventsTest {
    private lateinit var db: PennyDatabase
    private val bus = DomainEventBus()
    private val clock = clockOn("2026-08-11")
    private lateinit var repo: TransactionRepository

    @Before fun open() {
        db = newDb()
        onboard(db)
        repo = TransactionRepository(db, clock, SeqIds("t"), bus)
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id

    /** Runs [block] while listening, then returns everything the bus said. */
    private fun heard(expected: Int, block: suspend () -> Unit): List<DomainEvent> = runBlocking {
        val seen = mutableListOf<DomainEvent>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { bus.events.collect { seen += it } }
        block()
        withTimeout(5_000) { while (seen.size < expected) yield() }
        repeat(3) { yield() }
        job.cancel()
        seen
    }

    @Test fun aSaveAnEditAndADeleteEachTellTheBusOnce() {
        lateinit var food: String
        val events = heard(4) {
            food = cat("food")
            repo.save(TransactionDraft("e1", AddMode.EXPENSE, Money(26_000), categoryId = food, channel = Channel.WIDGET))
            repo.save(TransactionDraft("e2", AddMode.EXPENSE, Money(5_000), categoryId = food, date = LocalDate.parse("2026-08-09")))
            repo.edit("e1", TxnEdit(Money(27_000), food, LocalDate.parse("2026-08-11"), null, null))
            repo.delete("e2")
        }
        assertEquals(
            listOf(
                TransactionSaved("e1", TxnDirection.OUT, 26_000, food, null, Channel.WIDGET, isEdit = false, isBackfill = false, LocalDate.parse("2026-08-11")),
                TransactionSaved("e2", TxnDirection.OUT, 5_000, food, null, Channel.MANUAL, isEdit = false, isBackfill = true, LocalDate.parse("2026-08-09")),
                TransactionSaved("e1", TxnDirection.OUT, 27_000, food, null, Channel.MANUAL, isEdit = true, isBackfill = false, LocalDate.parse("2026-08-11")),
                TransactionDeleted("e2", food, 5_000),
            ),
            events,
        )
    }

    @Test fun aTransferIsOneEventForTheFromLeg() {
        val events = heard(1) {
            val accounts = AccountRepository(db, clock, SeqIds("a"))
            val a = accounts.save(null, "HDFC", "tabler:cash", "bank", 0)
            val b = accounts.save(null, "Cash", "tabler:cash", "cash", 0)
            repo.save(TransactionDraft("x", AddMode.TRANSFER, Money(500_000), fromAccountId = a, toAccountId = b))
        }
        val e = events.single() as TransactionSaved
        assertEquals("x", e.id)
        assertEquals(TxnDirection.TRANSFER, e.direction)
        assertEquals(null, e.categoryId)
    }

    @Test fun aRolledBackOrRepeatedSaveTellsNothing() {
        val events = heard(1) {
            val food = cat("food")
            val salary = cat("salary")
            // An expense under an income category is refused inside the transaction: it rolls back.
            assertFailsWith<IllegalArgumentException> { repo.save(TransactionDraft("bad", AddMode.EXPENSE, Money(1_000), categoryId = salary)) }
            assertFailsWith<IllegalStateException> { repo.delete("missing") }
            repo.save(TransactionDraft("ok", AddMode.EXPENSE, Money(1_000), categoryId = food))
            // A replay of the same id writes nothing, so it tells nothing (C-30).
            repo.save(TransactionDraft("ok", AddMode.EXPENSE, Money(1_000), categoryId = food))
        }
        assertEquals(listOf("ok"), events.map { (it as TransactionSaved).id })
        assertEquals(null, runBlocking { db.txnDao().get("bad") })
    }

    @Test fun itsRightIsStoredWithTheSave() = runBlocking {
        val food = cat("food")
        repo.save(TransactionDraft("s", AddMode.EXPENSE, Money(240_000), categoryId = food, mistakeSuppressions = listOf("D|f|6", "D|f|6")))
        assertEquals(1, db.ruleDao().suppressionCount())
        assertTrue(db.ruleDao().suppressed(listOf("D|f|6", "other")) == listOf("D|f|6"))
    }
}
