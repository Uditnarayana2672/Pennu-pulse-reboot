package app.pennypulse.core.data.review

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.ProposalEntity
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtField
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.event.DomainEvent
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.BudgetPreview
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.EntryValues
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ReviewReason
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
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
        val entry = Proposal.Log(
            "p1", AddMode.EXPENSE, Money(12_000), null, null, LocalDate.parse("2026-08-10"), "Rapido",
            newCategoryName = "Pet care", words = "rapido 120", flags = mapOf(EntryField.CATEGORY to FieldFlag.NEW_CATEGORY),
            possibleDuplicate = true, preview = BudgetPreview("Food", 82), edited = setOf(EntryField.AMOUNT),
        )
        store.insert(ProposalBatch("b1", ProposalOrigin.VOICE, BatchStatus.OPEN, "rapido 120", Instant.parse("2026-08-11T05:00:00Z"), listOf(entry)))
        assertEquals(entry, store.observeOpen().first().single().proposals.single())
        store.replaceProposals("b1", listOf(entry.copy(amount = null), entry.copy(id = "p2")))
        assertEquals(listOf("p1", "p2"), store.get("b1")!!.proposals.map { it.id })
        assertNull(store.get("b1")!!.logs.first().amount)
        store.close("b1", BatchStatus.CONFIRMED)
        assertNull(store.get("b1")!!.transcript)
        assertTrue(store.observeOpen().first().isEmpty())
        store.delete("b1")
        assertNull(store.get("b1"))
    }

    /** PP-D103 R5: every kind is stored as its own action name plus input JSON and comes back equal, in the same order. */
    @Test fun everyProposalKindRoundTripsThroughActionNameAndInputJson() = runBlocking {
        val store = RoomProposalStore(db, clock)
        val day = LocalDate.parse("2026-08-10")
        val all = listOf(
            Proposal.Log("p1", AddMode.INCOME, Money(4_500_000), "salary", "acc", day, "Aug", words = "salary aaya"),
            Proposal.CreateCategory("p2", "Gym", income = false, words = "add Gym", alreadyExists = true),
            Proposal.SetLimit("p3", null, Money(800_000), newCategoryName = "Gym", words = "gym 8k", flags = mapOf(EntryField.AMOUNT to FieldFlag.EMPTY)),
            Proposal.SetLimit("p4", "food", null),
            Proposal.CopyBudgets("p5", words = "rest same as last month"),
            Proposal.CreateAccount("p6", "SBI savings", "bank", Money(5_000_000), words = "naya account SBI"),
            Proposal.CreateAccount("p7", "Wallet", "cash", null),
            Proposal.EditEntry(
                "p8",
                "t9",
                before = EntryValues(Money(45_000), "fuel", null, day, "petrol"),
                after = EntryValues(Money(30_000), "fuel", "acc", day.minusDays(1), null),
                words = "make it 300",
            ),
            Proposal.SettingChange("p9", "monthly_income", "6000000", words = "my salary is 60k"),
            Proposal.SettingChange("p10", Proposal.SettingChange.SALARY_DATE, "last", words = null),
            // P17 part B: a row's time words survive the store.
            Proposal.Log(
                "p11", AddMode.EXPENSE,
                Money(
                    18_000,
                ),
                "food", null, day, "lunch", time = StatedTime.Approx(LocalTime.of(13, 0)), daypart = Daypart.LUNCH,
            ),
            Proposal.Log("p12", AddMode.EXPENSE, Money(18_000), "food", null, day, null, time = StatedTime.JustNow),
            Proposal.Log("p13", AddMode.EXPENSE, Money(18_000), "food", null, day, null, time = StatedTime.Exact(LocalTime.of(9, 5))),
        )
        store.insert(ProposalBatch("b1", ProposalOrigin.NL_TEXT, BatchStatus.OPEN, null, Instant.parse("2026-08-11T05:00:00Z"), all))

        assertEquals(all, store.get("b1")!!.proposals)
        val stored = db.reviewDao().get("b1")!!.proposals.sortedBy { it.position }.map { it.actionName }
        assertEquals(
            listOf(
                "log_transaction", "create_category", "set_budget", "set_budget", "copy_budgets_from_last_month",
                "create_account", "create_account", "edit_transaction", "set_preference", "change_salary_date",
                "log_transaction", "log_transaction", "log_transaction",
            ),
            stored,
        )
    }

    @Test fun aDebtProposalRoundTripsWithItsDraftAndProblems() = runBlocking {
        val store = RoomProposalStore(db, clock)
        val emi = Proposal.CreateCategory(
            "d1",
            "Bike loan",
            income = false,
            words = "bike loan 4200 a month 14 left",
            bucket = Bucket.DEBT,
            debt = DebtDraft(DebtType.EMI, amount = "4200", emisLeft = "14", dueDay = "5"),
        )
        val borrowed = Proposal.CreateCategory(
            "d2",
            "Asha",
            income = false,
            bucket = Bucket.DEBT,
            debt = DebtDraft(DebtType.BORROWED, amount = "20000", counterparty = "Asha", dueOn = LocalDate.parse("2027-01-15")),
        )
        val flagged = Proposal.CreateCategory(
            "d3",
            "Fees",
            income = false,
            bucket = Bucket.DEBT,
            debt = DebtDraft(DebtType.ONE_TIME, amount = "9000"),
            debtProblems = listOf(DebtProblem(DebtField.DUE_ON, "due_date_required")),
        )
        val wants = Proposal.CreateCategory("d4", "Gym", income = false, bucket = Bucket.WANTS)
        val all = listOf(emi, borrowed, flagged, wants)
        store.insert(ProposalBatch("b1", ProposalOrigin.NL_TEXT, BatchStatus.OPEN, null, Instant.parse("2026-08-11T05:00:00Z"), all))
        assertEquals(all, store.get("b1")!!.proposals)
        assertTrue(!flagged.isComplete && emi.isComplete)
    }

    @Test fun aCategoryRowStoredBeforeDebtsExistedStillDecodesAsAPlainCategory() = runBlocking {
        val store = RoomProposalStore(db, clock)
        store.insert(
            ProposalBatch("b1", ProposalOrigin.NL_TEXT, BatchStatus.OPEN, null, Instant.parse("2026-08-11T05:00:00Z"), listOf(Proposal.CopyBudgets("p1"))),
        )
        db.reviewDao().insertProposals(
            listOf(ProposalEntity("old", "b1", 1, "create_category", """{"name":"Gym","income":false,"exists":false,"words":"add Gym"}""")),
        )
        val old = store.get("b1")!!.proposals.single { it.id == "old" }
        assertEquals(Proposal.CreateCategory("old", "Gym", income = false, words = "add Gym"), old)
        assertNull((old as Proposal.CreateCategory).debt)
        assertNull(old.bucket)
    }

    @Test fun aRowWithAnUnknownActionNameOrBrokenJsonIsLeftOutNotGuessed() = runBlocking {
        val store = RoomProposalStore(db, clock)
        store.insert(
            ProposalBatch("b1", ProposalOrigin.NL_TEXT, BatchStatus.OPEN, null, Instant.parse("2026-08-11T05:00:00Z"), listOf(Proposal.CopyBudgets("p1"))),
        )
        db.reviewDao().insertProposals(
            listOf(ProposalEntity("p2", "b1", 1, "move_money", "{}"), ProposalEntity("p3", "b1", 2, "create_category", "{broken")),
        )
        assertEquals(listOf("p1"), store.get("b1")!!.proposals.map { it.id })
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
