package app.pennypulse.core.data.review

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.event.DomainEvent
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.BudgetPreview
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposedEntry
import app.pennypulse.domain.review.ReviewReason
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Step 5 on a real database: a reviewed batch saves as one transaction and tells the bus only after it commits. */
@RunWith(RobolectricTestRunner::class)
class ReviewRepositoriesTest {
    private lateinit var db: PennyDatabase
    private val bus = DomainEventBus()
    private val clock = clockOn("2026-08-11")
    private lateinit var txns: TransactionRepository
    private lateinit var atomic: RoomAtomicWrites

    @Before fun open() {
        db = newDb()
        onboard(db)
        txns = TransactionRepository(db, clock, SeqIds("t"), bus)
        atomic = RoomAtomicWrites(db)
    }

    @After fun close() = db.close()

    private suspend fun food() = db.categoryDao().allLive().first { it.templateKey == "food" }.id

    private fun heard(block: suspend () -> Unit): List<DomainEvent> = runBlocking {
        val seen = mutableListOf<DomainEvent>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { bus.events.collect { seen += it } }
        withTimeout(10_000) { block() }
        repeat(5) { yield() }
        job.cancel()
        seen
    }

    @Test fun aBatchCommitsTogetherAndTheBusHearsOnlyAfterTheCommit() = runBlocking {
        val seen = mutableListOf<DomainEvent>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { bus.events.collect { seen += it } }
        val food = food()
        var heardInside = -1
        val result = withTimeout(10_000) {
            atomic.run {
                txns.saveTransaction(TransactionDraft("a", AddMode.EXPENSE, Money(45_000), categoryId = food))
                txns.saveTransaction(TransactionDraft("b", AddMode.EXPENSE, Money(12_000), categoryId = food)).also {
                    repeat(5) { yield() }
                    heardInside = seen.size
                }
            }
        }
        repeat(5) { yield() }
        job.cancel()
        assertIs<PennyResult.Ok<*>>(result)
        assertEquals(0, heardInside, "nothing is told inside the transaction")
        assertEquals(2, db.txnDao().count())
        assertEquals(2, seen.size)
    }

    @Test fun aRefusalInsideTheBatchRollsEverythingBackWithoutDeadlockAndTellsNothing() {
        val events = heard {
            val food = food()
            val result = atomic.run {
                txns.saveTransaction(TransactionDraft("a", AddMode.EXPENSE, Money(45_000), categoryId = food))
                txns.saveTransaction(TransactionDraft("b", AddMode.EXPENSE, Money(12_000), categoryId = null))
            }
            assertIs<PennyResult.Err>(result)
        }
        assertEquals(0, runBlocking { db.txnDao().count() })
        assertTrue(events.isEmpty())
    }

    @Test fun aBatchRoundTripsAndClosingClearsTheTranscript() = runBlocking {
        val store = RoomProposalStore(db, clock)
        val entry = ProposedEntry(
            "p1", AddMode.EXPENSE, Money(12_000), null, null, LocalDate.parse("2026-08-10"), "Rapido",
            newCategoryName = "Pet care", words = "rapido 120", flags = mapOf(EntryField.CATEGORY to FieldFlag.NEW_CATEGORY),
            possibleDuplicate = true, preview = BudgetPreview("Food", 82), edited = setOf(EntryField.AMOUNT),
        )
        store.insert(ProposalBatch("b1", ProposalOrigin.VOICE, BatchStatus.OPEN, "rapido 120", Instant.parse("2026-08-11T05:00:00Z"), listOf(entry)))
        assertEquals(entry, store.observeOpen().first().single().entries.single())
        store.replaceEntries("b1", listOf(entry.copy(amount = null), entry.copy(id = "p2")))
        assertEquals(listOf("p1", "p2"), store.get("b1")!!.entries.map { it.id })
        assertNull(store.get("b1")!!.entries.first().amount)
        store.close("b1", BatchStatus.CONFIRMED)
        assertNull(store.get("b1")!!.transcript)
        assertTrue(store.observeOpen().first().isEmpty())
        store.delete("b1")
        assertNull(store.get("b1"))
    }

    @Test fun aMarkShowsUntilTheRowIsEditedAndADeletedRowNeverCounts() = runBlocking {
        val marks = RoomReviewMarks(db, clock)
        val food = food()
        txns.save(TransactionDraft("a", AddMode.EXPENSE, Money(45_000), categoryId = food))
        txns.save(TransactionDraft("b", AddMode.EXPENSE, Money(1_000), categoryId = food))
        marks.mark("a", ReviewReason.CATEGORY_GUESSED)
        marks.mark("b", ReviewReason.POSSIBLE_DUPLICATE)
        assertEquals(setOf("a", "b"), marks.observe().first().keys)
        txns.edit("a", TxnEdit(Money(45_000), food, LocalDate.parse("2026-08-11"), null, null))
        txns.delete("b")
        assertTrue(marks.observe().first().isEmpty())
    }

    @Test fun aRepeatedAnswerAddsAConfirmationAndADifferentOneReplacesIt() = runBlocking {
        val learned = RoomLearnedPreferences(db, clock, SeqIds("l"))
        learned.record(PreferenceKind.WORD_TO_CATEGORY, "Rapido", "transport")
        learned.record(PreferenceKind.WORD_TO_CATEGORY, "rapido", "transport")
        assertEquals(2, learned.relevant(setOf("rapido")).single().confirmations)
        learned.record(PreferenceKind.WORD_TO_CATEGORY, "rapido", "food")
        val now = learned.relevant(setOf("rapido")).single()
        assertEquals("food" to 1, now.valueId to now.confirmations)
        learned.clear()
        assertTrue(learned.observeAll().first().isEmpty())
    }

    @Test fun theFactsSeeLimitsAndRecentLookalikes() = runBlocking {
        val facts = RoomReviewFacts(db)
        val food = food()
        txns.save(TransactionDraft("a", AddMode.EXPENSE, Money(45_000), categoryId = food))
        assertTrue(facts.similarSince(Money(45_000), food, LocalDate.parse("2026-08-08")))
        assertTrue(!facts.similarSince(Money(45_001), food, LocalDate.parse("2026-08-08")))
        assertTrue(facts.categories().any { it.id == food && !it.isIncome })
    }
}
