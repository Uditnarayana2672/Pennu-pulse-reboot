package app.pennypulse.core.data.accounts

import app.pennypulse.core.data.newDb
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.accounts.AccountProblem
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountRepositoryTest {
    private lateinit var db: PennyDatabase
    private val at = Instant.parse("2026-10-12T20:00:00Z")
    private var serial = 0

    private fun repo(
        time: Instant = at,
        ids: IdGenerator = IdGenerator { "account-test-${++serial}" },
    ) = AccountRepository(db, Clock.fixed(time, ZoneId.of("Asia/Kolkata")), ids)

    @Before fun open() {
        db = newDb()
    }

    @After fun close() {
        db.close()
    }

    private suspend fun create(
        name: String = "Bank",
        balance: Long = 1000,
    ) = repo().save(null, name, "tabler:wallet", "bank", balance)

    private fun txn(
        id: String,
        account: String?,
        time: Instant,
        deleted: Boolean = false,
    ) = TxnEntity(
        id = id,
        userId = LocalUser.ID,
        accountId = account,
        amountMinor = 100,
        direction = "transfer",
        transferRole = "from",
        isExcluded = true,
        occurredAt = time.toString(),
        occurredOnLocal = "2026-10-13",
        createdAt = at.toString(),
        createdOnLocal = "2026-10-13",
        updatedAt = at.toString(),
        deletedAt = if (deleted) at.toString() else null,
    )

    @Test fun creationHasOneOpeningAndRollsBackWhenAnchorInsertFails() =
        runBlocking<Unit> {
            val id = create()
            val opening = db.balanceAnchorDao().forAccount(id).single()
            assertTrue(opening.isOpening)
            assertEquals("2026-10-13", opening.observedOnLocal)
            assertNull(opening.estimatedAtTimeMinor)
            assertEquals(0, db.txnDao().count())
            var calls = 0
            val failing = repo(ids = IdGenerator { if (++calls == 1) "rollback-account" else opening.id })
            assertFails { failing.save(null, "Other", "tabler:wallet", "cash", 50) }
            assertNull(db.accountDao().get("rollback-account"))
            assertEquals(1, db.balanceAnchorDao().count())
        }

    @Test fun correctionFreezesGapWithNoAdjustmentAndWinsEqualTimeTie() =
        runBlocking<Unit> {
            val id = create()
            val opening = db.balanceAnchorDao().forAccount(id).single()
            db.txnDao().insert(txn("spend", id, at.plusSeconds(1)))
            repo(at.plusSeconds(2)).save(id, "Bank", "tabler:wallet", "bank", 800)
            val correction = db.balanceAnchorDao().forAccount(id).last()
            assertEquals(900L, correction.estimatedAtTimeMinor)
            assertEquals(-100L, correction.gapMinor)
            assertEquals("manual", correction.source)
            assertNull(correction.adjustmentTxnId)
            assertEquals(1, db.txnDao().count())
            assertEquals(opening, db.balanceAnchorDao().forAccount(id).first())
            repo(at.plusSeconds(2)).save(id, "Bank", "tabler:wallet", "bank", 700)
            assertEquals(700L, repo(at.plusSeconds(2)).getDerivedBalance(id))
            assertEquals(1000L, repo().getDerivedBalance(id, at))
        }

    @Test fun cutoffUsesInstantsAndIgnoresNullAccountsAndDeletedMovements() =
        runBlocking<Unit> {
            val id = create()
            db.txnDao().insertAll(
                listOf(
                    txn("boundary", id, at),
                    txn("fraction", id, at.plusNanos(1)),
                    txn("cutoff", id, at.plusSeconds(1)),
                    txn("future", id, at.plusSeconds(2)),
                    txn("deleted", id, at.plusNanos(2), true),
                    txn("unassigned", null, at.plusNanos(3)),
                ),
            )
            assertEquals(800L, repo().getDerivedBalance(id, at.plusSeconds(1)))
            assertEquals(1000L, repo().getDerivedBalance(id, at))
            assertFailsWith<IllegalArgumentException> { repo().getDerivedBalance(id, at.minusNanos(1)) }
        }

    @Test fun deletionBlocksDeletedReferencesAndOtherwiseKeepsAnchor() =
        runBlocking<Unit> {
            val id = create()
            db.txnDao().insert(txn("deleted-ref", id, at.plusSeconds(1), true))
            val error = assertFailsWith<IllegalStateException> { repo().deleteAccount(id) }
            assertTrue(error.message!!.contains("including deleted"))
            repo().archiveAccount(id)
            assertTrue(db.accountDao().get(id)!!.isArchived)
            repo().restoreAccount(id)
            assertFalse(db.accountDao().get(id)!!.isArchived)
            val other = create("Cash")
            repo().deleteAccount(other)
            assertNotNull(db.accountDao().get(other)!!.deletedAt)
            assertEquals(1, db.balanceAnchorDao().forAccount(other).size)
        }

    @Test fun normalizedDuplicatesRestoreGuardAndLegacyTypes() =
        runBlocking<Unit> {
            val id = create("Cafe   &\tchai")
            assertEquals("cafe & chai", db.accountDao().get(id)!!.nameNormalized)
            assertFailsWith<IllegalArgumentException> { create("CAFE & chai") }
            assertFailsWith<IllegalArgumentException> { repo().save(null, "Card", "", "credit_card", 0) }
            db.accountDao().update(db.accountDao().get(id)!!.copy(type = "credit_card"))
            repo().save(id, "Cafe & chai", "", "credit_card", null)
            repo().archiveAccount(id)
            create("Cafe & chai")
            assertFailsWith<IllegalArgumentException> { repo().restoreAccount(id) }
        }

    @Test fun flowInvalidatesForAccountsAnchorsAndTransactions() =
        runBlocking<Unit> {
            val id = create()
            val values = Channel<List<AccountWithBalance>>(Channel.UNLIMITED)
            val collector =
                launch(Dispatchers.Default) { repo(at.plusSeconds(10)).observeAccountsWithBalances().collect { values.send(it) } }

            suspend fun awaitValue(predicate: (List<AccountWithBalance>) -> Boolean): List<AccountWithBalance> =
                withTimeout(10000) {
                    var rows = values.receive()
                    while (!predicate(rows)) rows = values.receive()
                    rows
                }
            try {
                assertEquals(1000L, awaitValue { it.isNotEmpty() }.single().balanceMinor)
                db.txnDao().insert(txn("reactive", id, at.plusSeconds(1)))
                assertEquals(1, awaitValue { it.single().balanceMinor == 900L }.single().transactionCount)
                repo(at.plusSeconds(2)).save(id, "Bank", "", "bank", 700)
                awaitValue { it.single().balanceMinor == 700L }
                repo().archiveAccount(id)
                awaitValue { it.single().account.isArchived }
                db.txnDao().insert(txn("null-account", null, at.plusSeconds(3)))
                assertEquals(700L, repo(at.plusSeconds(10)).getDerivedBalance(id))
            } finally {
                collector.cancelAndJoin()
                values.close()
            }
        }

    @Test fun allAccountWriteTimestampsUseCanonicalSeconds() = runBlocking<Unit> {
        val fractional = repo(at.plusNanos(987_654_321))
        val id = fractional.save(null, "Bank", "", "bank", 1000)
        val stamp = at.toString()
        val opening = db.balanceAnchorDao().forAccount(id).single()
        assertEquals(stamp, opening.observedAt)
        assertEquals(stamp, opening.createdAt)
        assertEquals(stamp, db.accountDao().get(id)!!.createdAt)
        assertEquals(stamp, db.accountDao().get(id)!!.updatedAt)
        fractional.save(id, "Renamed", "", "bank", 900)
        val correction = db.balanceAnchorDao().forAccount(id).last()
        assertEquals(stamp, correction.observedAt)
        assertEquals(stamp, correction.createdAt)
        assertEquals(1000L, correction.estimatedAtTimeMinor)
        assertEquals(900L, fractional.getDerivedBalance(id))
        fractional.archiveAccount(id)
        assertEquals(stamp, db.accountDao().get(id)!!.archivedAt)
        fractional.restoreAccount(id)
        assertEquals(stamp, db.accountDao().get(id)!!.updatedAt)
        fractional.deleteAccount(id)
        assertEquals(stamp, db.accountDao().get(id)!!.deletedAt)
    }

    @Test fun correctionUsesItsCanonicalObservationCutoff() = runBlocking<Unit> {
        val id = create()
        db.txnDao().insert(txn("fractional-spend", id, at.plusNanos(100_000_000)))
        repo(at.plusNanos(900_000_000)).save(id, "Bank", "", "bank", 800)
        val correction = db.balanceAnchorDao().forAccount(id).last()
        assertEquals(1000L, correction.estimatedAtTimeMinor)
        assertEquals(-200L, correction.gapMinor)
        assertEquals(700L, repo(at.plusSeconds(1)).getDerivedBalance(id))
    }

    @Test fun metadataEditLeavesAnchorsAloneAndFailedCorrectionRollsBackEdit() = runBlocking<Unit> {
        val id = create()
        val opening = db.balanceAnchorDao().forAccount(id).single()
        repo().save(id, "Renamed", "new-icon", "wallet", null)
        assertEquals(listOf(opening), db.balanceAnchorDao().forAccount(id))
        val before = db.accountDao().get(id)!!
        val failing = repo(ids = IdGenerator { opening.id })
        assertFails { failing.save(id, "Must roll back", "bad-icon", "cash", 2000) }
        assertEquals(before, db.accountDao().get(id))
        assertEquals(listOf(opening), db.balanceAnchorDao().forAccount(id))
    }

    @Test fun invalidCreationAndMissingAccountsLeaveNoRows() = runBlocking<Unit> {
        assertFailsWith<IllegalArgumentException> { repo().save(null, "Bank", "", "bank", null) }
        assertFailsWith<IllegalArgumentException> { repo().save(null, "  ", "", "bank", 0) }
        assertFailsWith<IllegalArgumentException> { repo().save(null, "Unknown", "", "invalid", 0) }
        assertFailsWith<IllegalStateException> { repo().save("missing", "Bank", "", "bank", null) }
        assertFailsWith<IllegalStateException> { repo().archiveAccount("missing") }
        assertFailsWith<IllegalStateException> { repo().restoreAccount("missing") }
        assertFailsWith<IllegalStateException> { repo().deleteAccount("missing") }
        assertEquals(0, db.accountDao().count())
        assertEquals(0, db.balanceAnchorDao().count())
    }

    @Test fun correctionEvidenceSurvivesLaterTransactionChanges() = runBlocking<Unit> {
        val id = create()
        db.txnDao().insert(txn("later-deleted", id, at.plusSeconds(1)))
        repo(at.plusSeconds(2)).save(id, "Bank", "", "bank", 800)
        val correction = db.balanceAnchorDao().forAccount(id).last()
        db.openHelper.writableDatabase.execSQL("UPDATE txn SET deleted_at = ? WHERE id = ?", arrayOf(at.toString(), "later-deleted"))
        assertEquals(correction, db.balanceAnchorDao().forAccount(id).last())
        assertEquals(900L, correction.estimatedAtTimeMinor)
        assertEquals(-100L, correction.gapMinor)
        assertEquals(800L, repo(at.plusSeconds(3)).getDerivedBalance(id))
    }

    /** S1-C5: through the port, refusals come back as keyed errors with their arguments, and nothing is written. */
    @Test fun thePortReturnsRefusalsAsKeyedErrors() =
        runBlocking<Unit> {
            val id = create()
            db.txnDao().insert(txn("ref", id, at.plusSeconds(1)))
            assertEquals(
                PennyResult.Err(PennyError.Validation(mapOf("account" to AccountProblem.IN_USE.key, "account.0" to "1"))),
                repo().delete(id),
            )
            assertNull(db.accountDao().get(id)!!.deletedAt)
            assertEquals(
                PennyResult.Err(PennyError.Validation(mapOf("account" to AccountProblem.NAME_TAKEN.key, "account.0" to "bank"))),
                repo().saveAccount(AccountDraft(null, "BANK", "tabler:wallet", "bank", 0)),
            )
            assertEquals(
                PennyResult.Err(PennyError.Validation(mapOf("account" to AccountProblem.NOT_FOUND.key, "account.0" to "missing"))),
                repo().archive("missing"),
            )
            assertEquals(1, db.accountDao().allLive().size)
        }

    @Test fun thePortCreatesAndReturnsTheId() =
        runBlocking<Unit> {
            val result = repo().saveAccount(AccountDraft(null, "Cash", "tabler:cash", "cash", 5_000))
            val id = (result as PennyResult.Ok).value
            assertEquals("Cash", db.accountDao().get(id)!!.name)
            assertEquals(PennyResult.Ok(Unit), repo().archive(id))
            assertTrue(db.accountDao().get(id)!!.isArchived)
        }

    /** Charan's home item 12: one primary account; making another primary moves it, and archiving clears it. */
    @Test fun primaryAccountMovesAndArchivingClearsIt() = runBlocking {
        val a = create("Cash")
        val b = create("Bank")
        repo().save(a, "Cash", "tabler:wallet", "bank", null, primary = true)
        suspend fun primaries() = db.accountDao().allLive().filter { it.isDefault }.map { it.id }
        assertEquals(listOf(a), primaries())
        repo().save(b, "Bank", "tabler:wallet", "bank", null, primary = true)
        assertEquals(listOf(b), primaries())
        repo().save(b, "Bank", "tabler:wallet", "bank", null, primary = null)
        assertEquals(listOf(b), primaries(), "null leaves it as it was")
        repo().archiveAccount(b)
        assertEquals(emptyList(), primaries())
    }
}
