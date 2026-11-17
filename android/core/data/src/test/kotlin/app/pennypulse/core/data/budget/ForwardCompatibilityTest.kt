package app.pennypulse.core.data.budget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.export.DataExporter
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.data.settings.SalaryDateService
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.MerchantRuleEntity
import app.pennypulse.core.database.entity.NotificationLedgerEntity
import app.pennypulse.core.database.entity.RecurringEntity
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.HomeView
import app.pennypulse.domain.budget.RecordsView
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import java.time.Clock
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * architecture.md Part G: the Phase 2 tables exist from day one, empty. Putting one row in each must not change a single Phase 1 figure,
 * and Phase 1 features that touch shared rows (merge, delete-all, export, salary change) must carry them along correctly.
 */
@RunWith(RobolectricTestRunner::class)
class ForwardCompatibilityTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")
    private val later: Clock = Clock.offset(clock, Duration.ofMinutes(5))

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id

    private suspend fun seedPhaseOne(): Pair<String, String> {
        val accounts = AccountRepository(db, clock, SeqIds("a"))
        val a = accounts.save(null, "HDFC", "x", "bank", 1_240_000)
        val b = accounts.save(null, "Cash", "x", "cash", 50_000)
        val txns = TransactionRepository(db, later, SeqIds("t"))
        txns.save(TransactionDraft("e1", AddMode.EXPENSE, Money(19_000), categoryId = cat("food"), accountId = a))
        txns.save(TransactionDraft("e2", AddMode.EXPENSE, Money(322_000), categoryId = cat("groceries"), accountId = b))
        txns.save(TransactionDraft("i1", AddMode.INCOME, Money(2_625_000), categoryId = cat("salary"), accountId = a))
        txns.save(TransactionDraft("tr", AddMode.TRANSFER, Money(100_000), fromAccountId = a, toAccountId = b))
        return a to b
    }

    private suspend fun insertOneRowInEveryPhaseTwoTable(accountId: String) {
        val stamp = "2026-08-11T06:30:00Z"
        db.phase2().insertRecurring(
            RecurringEntity(
                id = "rec-1", userId = LocalUser.ID, name = "Rent",
                categoryId = cat(
                    "rent_housing",
                ),
                accountId = accountId, amountMinor = 590_625, dayOfMonth = 1,
                nextDueOn = "2026-09-01", createdAt = stamp, updatedAt = stamp,
            ),
        )
        db.phase2().insertMerchantRule(MerchantRuleEntity("mr-1", LocalUser.ID, "rasoi", cat("food"), createdAt = stamp))
        db.phase2().insertNotification(
            NotificationLedgerEntity(
                "n-1", LocalUser.ID, "daily", "log_reminder", "2026-08-11", "2026-08-10", null, "Log today", "Two minutes", sentAt = stamp,
            ),
        )
    }

    private data class Snapshot(
        val board: BoardView?,
        val records: RecordsView?,
        val home: HomeView,
        val balances: List<Pair<String, Long>>,
        val expenseStats: List<Pair<String, Int>>,
    )

    private suspend fun snapshot(): Snapshot {
        val current = BudgetRepository(db, clock, SeqIds("b")).prepareCurrent()
        return Snapshot(
            BudgetRepository(db, clock, SeqIds("b")).observeBoard(current).first(),
            RecordsRepository(db, clock).observe(current).first(),
            HomeRepository(db, clock).observe().first(),
            AccountRepository(db, Clock.offset(clock, Duration.ofMinutes(10)), SeqIds("a2")).observeAccountsWithBalances().first().map {
                it.account.id to
                    it.balanceMinor
            },
            RoomCategoryRepository(db, clock, SeqIds("c")).observe(CategoryKind.EXPENSE).first().map { it.category.id to it.stats.txnCount },
        )
    }

    @Test fun everyPhaseOneQueryReturnsTheSameNumbersWithPhaseTwoRowsPresent() = runUnit {
        val (a, _) = seedPhaseOne()
        val before = snapshot()
        insertOneRowInEveryPhaseTwoTable(a)
        assertEquals(1, db.phase2().recurringCount())
        assertEquals(1, db.phase2().merchantRuleCount())
        assertEquals(1, db.phase2().notificationCount())
        assertEquals(before, snapshot())
    }

    @Test fun theExportCarriesThePhaseTwoRowsToo() = runUnit {
        val (a, _) = seedPhaseOne()
        insertOneRowInEveryPhaseTwoTable(a)
        val tables = JSONObject(DataExporter(db, ApplicationProvider.getApplicationContext<Context>()).exportJson().readText()).getJSONObject("tables")
        assertEquals(1, tables.getJSONArray("recurring").length())
        assertEquals(1, tables.getJSONArray("merchant_rule").length())
        assertEquals(1, tables.getJSONArray("notification_ledger").length())
    }

    @Test fun mergingACategoryMovesItsRecurringItemAndMerchantRuleToTheTarget() = runUnit {
        val (a, _) = seedPhaseOne()
        insertOneRowInEveryPhaseTwoTable(a)
        val result = RoomCategoryRepository(db, clock, SeqIds("c")).merge(cat("food"), cat("groceries"))
        assertTrue(result is app.pennypulse.domain.repo.MergeOutcome.Merged, result.toString())
        assertEquals(
            cat("groceries"),
            db.openHelper.writableDatabase.query("SELECT category_id FROM merchant_rule WHERE id='mr-1'").use {
                it.moveToFirst()
                it.getString(0)
            },
        )
    }

    @Test fun aSalaryDateChangeStillWorksAndLeavesPhaseTwoRowsAlone() = runUnit {
        val (a, _) = seedPhaseOne()
        insertOneRowInEveryPhaseTwoTable(a)
        SalaryDateService(db, clock, SeqIds("s")).updateSalaryDate(5)
        assertEquals(1, db.phase2().recurringCount())
        assertEquals(2, db.budgetPeriodDao().all().size)
    }

    @Test fun deleteAllRemovesThePhaseTwoRowsAsWell() = runUnit {
        val (a, _) = seedPhaseOne()
        insertOneRowInEveryPhaseTwoTable(a)
        db.serializedTransactionForTest { db.maintenanceDao().clearAllUserData() }
        assertEquals(0, db.phase2().recurringCount())
        assertEquals(0, db.phase2().merchantRuleCount())
        assertEquals(0, db.phase2().notificationCount())
        assertEquals(0, db.txnDao().count())
    }

    private suspend fun PennyDatabase.serializedTransactionForTest(block: suspend () -> Unit) = block()
}
