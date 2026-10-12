package app.pennypulse.core.data.records

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.TransactionDraft
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.data.streak.StreakService
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.records.RecordRow
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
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
class RecordsRepositoryTest {
    private lateinit var db: PennyDatabase
    private lateinit var txns: TransactionRepository
    private lateinit var repo: RecordsRepository
    private lateinit var accounts: AccountRepository
    private val clock = clockOn("2026-08-11")

    @Before fun open() {
        db = newDb()
        onboard(db)
        txns = TransactionRepository(db, clock, SeqIds("t"))
        repo = RecordsRepository(db, clock, SeqIds("r"), txns)
        accounts = AccountRepository(db, clock, SeqIds("a"))
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id
    private suspend fun period() = db.budgetPeriodDao().covering("2026-08-11")!!.id
    private suspend fun spent(periodId: String, categoryId: String) =
        db.txnDao().spentByCategory(periodId).firstOrNull { it.categoryId == categoryId }?.spentMinor ?: 0L

    private suspend fun expense(id: String, key: String, amount: Long, date: LocalDate? = null, accountId: String? = null) =
        txns.save(TransactionDraft(id, AddMode.EXPENSE, Money(amount), categoryId = cat(key), date = date, accountId = accountId))

    private suspend fun transfer(id: String, amount: Long): Pair<String, String> {
        val a = accounts.save(null, "HDFC", "tabler:cash", "bank", 1_000_000)
        val b = accounts.save(null, "Cash", "tabler:cash", "bank", 0)
        // A moment after the opening anchors, so the derived balances count it (ADR-01).
        TransactionRepository(db, Clock.offset(clock, Duration.ofMinutes(5)), SeqIds("tt"))
            .save(TransactionDraft(id, AddMode.TRANSFER, Money(amount), fromAccountId = a, toAccountId = b))
        return a to b
    }

    @Test fun theListShowsAPeriodGroupedByDayWithATransferOnce() = runUnit {
        expense("e1", "food", 26_000)
        expense("e2", "groceries", 124_000, date = LocalDate.parse("2026-08-09"))
        transfer("tr", 50_000)
        val data = repo.observe(period()).first()!!
        assertEquals(listOf(LocalDate.parse("2026-08-11"), LocalDate.parse("2026-08-09")), data.model.days.map { it.date })
        assertEquals(3, data.model.summary.count)
        assertEquals(Money(150_000), data.model.summary.expense)
        val t = assertIs<RecordRow.Transfer>(data.model.days.first().rows.first { it is RecordRow.Transfer })
        assertEquals("HDFC", t.from)
        assertEquals("Cash", t.to)
    }

    @Test fun aSoftDeletedCategoryKeepsItsNameOnOldRows() = runUnit {
        expense("e1", "food", 1_000)
        val food = db.categoryDao().get(cat("food"))!!
        db.categoryDao().update(food.copy(deletedAt = "2026-08-11T06:00:00Z"))
        val row = assertIs<RecordRow.Entry>(repo.observe(period()).first()!!.model.days.single().rows.single())
        assertEquals(food.name, row.categoryName)
    }

    /** C-07: a date edit across a boundary moves the spend; both periods' figures are right afterwards. */
    @Test fun editingTheDateIntoThePreviousPeriodMovesTheSpendBetweenPeriods() = runUnit {
        expense("e1", "food", 30_000)
        val current = period()
        val food = cat("food")
        repo.update("e1", TxnEdit(date = LocalDate.parse("2026-07-20")))
        val moved = db.txnDao().get("e1")!!
        val previous = db.budgetPeriodDao().covering("2026-07-20")!!.id
        assertEquals(previous, moved.budgetPeriodId)
        assertEquals(0L, spent(current, food))
        assertEquals(30_000L, spent(previous, food))
        assertEquals(2, moved.version)
    }

    @Test fun editingAmountCategoryBucketMerchantAndNoteRewritesOneRow() = runUnit {
        expense("e1", "food", 30_000)
        repo.update("e1", TxnEdit(amount = Money(45_000), categoryId = cat("groceries"), merchant = " DMart ", note = "weekly"))
        val row = db.txnDao().get("e1")!!
        assertEquals(45_000, row.amountMinor)
        assertEquals(cat("groceries"), row.categoryId)
        assertEquals("NEEDS", row.bucket) // the new category's default
        assertEquals("DMart", row.merchant)
        assertEquals("weekly", row.note)
        repo.update("e1", TxnEdit(bucket = Bucket.EXCLUDED))
        assertTrue(db.txnDao().get("e1")!!.isExcluded)
    }

    @Test fun anEditCannotMakeTheAmountZeroOrMoveToAnIncomeCategory() = runUnit {
        expense("e1", "food", 30_000)
        assertFailsWith<IllegalArgumentException> { repo.update("e1", TxnEdit(amount = Money.ZERO)) }
        val salary = db.categoryDao().allLive().first { it.kind == "income" }.id
        assertFailsWith<IllegalArgumentException> { repo.update("e1", TxnEdit(categoryId = salary)) }
        assertEquals(30_000, db.txnDao().get("e1")!!.amountMinor)
    }

    /** C-25: a transfer amount edit updates both legs; the derived balances follow with no repair. */
    @Test fun editingATransfersAmountUpdatesBothLegsAndBothBalancesFollow() = runUnit {
        val (from, to) = transfer("tr", 50_000)
        val peer = db.txnDao().get("tr")!!.transferPeerTxnId!!
        repo.update(peer, TxnEdit(amount = Money(70_000)))
        assertEquals(70_000, db.txnDao().get("tr")!!.amountMinor)
        assertEquals(70_000, db.txnDao().get(peer)!!.amountMinor)
        val view = AccountRepository(db, Clock.offset(clock, Duration.ofMinutes(10)), SeqIds("a2"))
        assertEquals(930_000L, view.getDerivedBalance(from))
        assertEquals(70_000L, view.getDerivedBalance(to))
    }

    /** C-24: deleting either leg removes both, softly. */
    @Test fun deletingEitherLegOfATransferSoftDeletesBoth() = runUnit {
        transfer("tr", 50_000)
        val peer = db.txnDao().get("tr")!!.transferPeerTxnId!!
        assertEquals(2, repo.delete(peer))
        assertNotNull(db.txnDao().get("tr")!!.deletedAt)
        assertNotNull(db.txnDao().get(peer)!!.deletedAt)
        assertEquals(2, db.txnDao().count()) // rows remain: soft delete
    }

    /** C-24: duplicating a transfer is blocked. */
    @Test fun duplicatingATransferIsRefusedAndWritesNothing() = runUnit {
        transfer("tr", 50_000)
        assertFailsWith<IllegalArgumentException> { repo.duplicate("tr", "copy") }
        assertNull(db.txnDao().get("copy"))
        assertEquals(false, repo.detail("tr")!!.canDuplicate)
    }

    @Test fun duplicatingAnExpenseFilesAFreshCopyDatedTodayInTodaysPeriod() = runUnit {
        expense("e1", "food", 30_000, date = LocalDate.parse("2026-07-20"))
        repo.duplicate("e1", "copy")
        repo.duplicate("e1", "copy") // idempotent on the id
        val copy = db.txnDao().get("copy")!!
        assertEquals("2026-08-11", copy.occurredOnLocal)
        assertEquals(period(), copy.budgetPeriodId)
        assertEquals(30_000, copy.amountMinor)
        assertEquals(2, db.txnDao().count())
    }

    /** S-RE-10 / S-HO-13: deleting never clears a habit_log row or the streak. */
    @Test fun deletingTheOnlyEntryOfTheDayLeavesTheStreakAlone() = runUnit {
        expense("e1", "food", 1_000)
        val before = StreakService(db, clock, SeqIds("s")).snapshot().current
        repo.delete("e1")
        assertNotNull(db.habitLogDao().get(LocalUser.ID, "2026-08-11"))
        assertEquals(before, StreakService(db, clock, SeqIds("s")).snapshot().current)
    }

    @Test fun theSheetOpensATransferOnItsOutgoingLeg() = runUnit {
        transfer("tr", 50_000)
        val peer = db.txnDao().get("tr")!!.transferPeerTxnId!!
        val d = repo.detail(peer)!!
        assertEquals("tr", d.id)
        assertEquals("HDFC", d.accountName)
        assertEquals("Cash", d.peerAccountName)
    }
}
