package app.pennypulse.testdata

import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The test-entry import of test builds: all or nothing on a bad file, never twice, and "Remove" takes only what it made. */
class TestEntryImportTest {
    @get:Rule val folder = TemporaryFolder()

    private val targets = Targets(
        from = LocalDate.parse("2026-11-01"),
        to = LocalDate.parse("2026-11-29"),
        expenseCategories = listOf("food" to "Lunch + Snacks", "travel" to "Transport"),
        incomeCategories = listOf("refund" to "Refund"),
        accounts = listOf("a1" to "hdfc"),
    )

    private fun file(vararg rows: String) = """{"format":"pennypulse-test-entries","version":1,"entries":[${rows.joinToString(",")}]}"""

    private fun row(date: String = "2026-11-02", amount: String = "180", category: String = "Lunch + Snacks", type: String = "expense") =
        """{"date":"$date","type":"$type","amount":$amount,"category":"$category","account":"HDFC","note":"lunch"}"""

    private fun plan(text: String) = TestEntryFile.plan(TestEntryFile.parse(text), targets)

    private fun problems(text: String) = assertFailsWith<TestFileProblem> { plan(text) }.problems

    /** The app's save is idempotent by id, and a removed id stays used. */
    private class FakeLedger : EntryGateway {
        val live = linkedMapOf<String, TransactionDraft>()
        private val used = mutableSetOf<String>()
        var failAt = -1
        private var saves = 0

        override suspend fun save(draft: TransactionDraft): PennyResult<Unit> {
            if (saves++ == failAt) return PennyResult.Err(PennyError.NotFound)
            if (used.add(draft.id)) live[draft.id] = draft
            return PennyResult.Ok(Unit)
        }

        override suspend fun delete(id: String): PennyResult<Unit> {
            live.remove(id)
            return PennyResult.Ok(Unit)
        }

        override suspend fun exists(id: String) = id in live
    }

    private val ledger = FakeLedger()
    private var ids = 0

    private fun importer() = TestEntryImporter(ledger, File(folder.root, "record.json")) { "id-${ids++}" }

    @Test fun amountsAreExactAndNamesMatchWhateverTheirCase() {
        val planned = plan(file(row(amount = "180.50"), row(date = "2026-11-03", amount = "2500", category = "refund", type = "income")))
        assertEquals(listOf(18_050L, 250_000L), planned.map { it.amount.minor })
        assertEquals(listOf(AddMode.EXPENSE, AddMode.INCOME), planned.map { it.mode })
        assertEquals(listOf("food", "refund"), planned.map { it.categoryId })
        assertEquals("a1", planned.first().accountId)
    }

    @Test fun oneBadRowRefusesTheWholeFile() {
        assertTrue(problems(file(row(), row(date = "2026-10-31"))).single().startsWith("Row 2: the date must be"))
        assertTrue(problems(file(row(date = "2026-11-30"))).single().startsWith("Row 1: the date must be"), "after today")
        assertTrue(problems(file(row(category = "Rockets"))).single().contains("no single category"))
        assertTrue(problems(file(row(category = "Refund"))).single().contains("no single category"), "an income category for an expense")
        listOf("0", "-5", "1.234", "\"abc\"").forEach { assertTrue(problems(file(row(amount = it))).single().contains("amount"), it) }
        assertTrue(problems(file("""{"date":"2026-11-02","type":"expense","amount":1,"category":"Transport","limit":9}""")).single().contains("limit"))
        assertTrue(problems("""{"tables":{}}""").single().contains("test-entry file"), "the app's own export isn't one")
        assertTrue(problems("hello").single().contains("JSON"))
    }

    @Test fun theSameFileIsNeverAddedTwiceButTwoEqualRowsAreTwoPayments() = runBlocking<Unit> {
        val planned = plan(file(row(), row(), row(date = "2026-11-03")))
        assertEquals(ImportOutcome(added = 3, skipped = 0), importer().apply(planned))
        assertEquals(ImportOutcome(added = 0, skipped = 3), importer().apply(planned))
        assertEquals(3, ledger.live.size)
    }

    @Test fun removeTakesOnlyImportedEntriesAndTheFileCanBeImportedAgain() = runBlocking<Unit> {
        ledger.save(TransactionDraft("typed-by-hand", AddMode.EXPENSE, plan(file(row())).single().amount))
        val planned = plan(file(row(), row(date = "2026-11-03")))
        importer().apply(planned)
        val first = ledger.live.keys - "typed-by-hand"
        assertEquals(RemoveOutcome(removed = 2), importer().remove())
        assertEquals(setOf("typed-by-hand"), ledger.live.keys)
        assertEquals(2, importer().apply(planned).added)
        assertNotEquals(first, ledger.live.keys - "typed-by-hand")
        assertEquals(2, importer().count())
    }

    @Test fun anEntryDeletedByHandIsAddedAgainAndNotCountedAsRemoved() = runBlocking<Unit> {
        val planned = plan(file(row(), row(date = "2026-11-03")))
        importer().apply(planned)
        ledger.delete(ledger.live.keys.first())
        assertEquals(1, importer().count())
        assertEquals(ImportOutcome(added = 1, skipped = 1), importer().apply(planned))
    }

    @Test fun aFailedSaveStopsAndWhatWasAddedCanStillBeRemoved() = runBlocking<Unit> {
        ledger.failAt = 1
        val outcome = importer().apply(plan(file(row(), row(date = "2026-11-03"), row(date = "2026-11-04"))))
        assertEquals(ImportOutcome(added = 1, skipped = 0, failure = PennyError.NotFound), outcome)
        ledger.failAt = -1
        assertEquals(1, importer().remove().removed)
        assertTrue(ledger.live.isEmpty())
        assertNull(importer().apply(plan(file(row()))).failure)
    }
}
