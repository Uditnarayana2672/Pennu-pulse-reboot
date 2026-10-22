package app.pennypulse.core.data.analysis

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.TransactionDraft
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlin.system.measureTimeMillis
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** S-AN-*: every definition of the Analysis page against a real (in-memory) Room database. */
@RunWith(RobolectricTestRunner::class)
class AnalysisRepositoryTest {
    private lateinit var db: PennyDatabase
    private lateinit var txns: TransactionRepository
    private lateinit var accounts: AccountRepository
    private lateinit var analysis: AnalysisRepository
    private val clock = clockOn("2026-08-11")
    private lateinit var periodId: String

    @Before fun open() {
        db = newDb()
        onboard(db)
        txns = TransactionRepository(db, clock, SeqIds("t"))
        accounts = AccountRepository(db, clock, SeqIds("a"))
        analysis = AnalysisRepository(db, clock)
        periodId = kotlinx.coroutines.runBlocking { db.budgetPeriodDao().covering("2026-08-11")!!.id }
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id
    private suspend fun incomeCat() = db.categoryDao().allLive().first { it.kind == "income" }.id
    private suspend fun snapshot() = requireNotNull(analysis.load(periodId)).snapshot
    private suspend fun spend(id: String, categoryId: String, minor: Long, account: String? = null, date: String? = null) =
        txns.save(TransactionDraft(id, AddMode.EXPENSE, Money(minor), categoryId = categoryId, accountId = account, date = date?.let(LocalDate::parse)))

    @Test fun anEmptyPeriodIsEmptyEverywhere() = runUnit {
        val s = snapshot()
        assertTrue(s.isEmpty)
        assertEquals(31, s.expenseDaily.size)
        assertTrue(s.expenseRollup.isEmpty && s.incomeRollup.isEmpty && s.accountRows.isEmpty())
    }

    @Test fun expenseIncomeAndTotalAddUpAndTotalCanBeNegative() = runUnit {
        spend("e1", cat("food"), 30_000)
        txns.save(TransactionDraft("i1", AddMode.INCOME, Money(10_000), categoryId = incomeCat()))
        val s = snapshot()
        assertEquals(30_000, s.expense.minor)
        assertEquals(10_000, s.income.minor)
        assertEquals(-20_000, s.total.minor)
    }

    @Test fun aTransferIsExcludedFromEveryFigure() = runUnit {
        val bank = accounts.save(null, "Bank", "tabler:cash", "bank", 100_000)
        val cash = accounts.save(null, "Cash", "tabler:cash", "cash", 0)
        txns.save(TransactionDraft("tr", AddMode.TRANSFER, Money(50_000), fromAccountId = bank, toAccountId = cash))
        spend("e1", cat("food"), 20_000, bank)
        val s = snapshot()
        assertEquals(20_000, s.expense.minor)
        assertEquals(0, s.income.minor)
        assertEquals(20_000, s.accountRows.sumOf { it.expense.minor })
        assertEquals(0, s.accountRows.sumOf { it.income.minor })
    }

    @Test fun aTransactionWithNoAccountGetsItsOwnRowLast() = runUnit {
        val bank = accounts.save(null, "Bank", "tabler:cash", "bank", 0)
        spend("e1", cat("food"), 10_000, bank)
        spend("e2", cat("food"), 90_000, null)
        val rows = snapshot().accountRows
        assertEquals(listOf("Bank", ""), rows.map { it.name })
        assertEquals(null, rows.last().key)
        assertEquals(90_000, rows.last().expense.minor)
    }

    @Test fun aRefundCountsAsIncome() = runUnit {
        spend("e1", cat("food"), 40_000)
        txns.save(TransactionDraft("refund", AddMode.INCOME, Money(15_000), categoryId = incomeCat()))
        db.txnDao().get("refund")!!.let { db.txnDao().update(it.copy(isRefund = true)) }
        val s = snapshot()
        assertEquals(15_000, s.income.minor)
        assertEquals(40_000, s.expense.minor)
    }

    @Test fun aMergedCategoryRollsIntoItsTarget() = runUnit {
        val food = cat("food")
        val groceries = cat("groceries")
        spend("e1", food, 10_000)
        spend("e2", groceries, 5_000)
        db.categoryDao().get(groceries)!!.let { db.categoryDao().update(it.copy(mergedIntoCategoryId = food)) }
        val rollup = snapshot().expenseRollup
        assertEquals(1, rollup.shares.size)
        assertEquals(15_000, rollup.shares.single().amount.minor)
        assertEquals(10_000, rollup.shares.single().hundredths)
    }

    @Test fun anArchivedCategoryKeepsItsHistoryUnderItsName() = runUnit {
        val food = cat("food")
        spend("e1", food, 10_000)
        db.categoryDao().get(food)!!.let { db.categoryDao().update(it.copy(isArchived = true)) }
        val share = snapshot().expenseRollup.shares.single()
        assertEquals(10_000, share.amount.minor)
        assertTrue(share.name.isNotBlank())
    }

    @Test fun aDayWithNoSpendIsZeroAndTheBusyDayIsPlaced() = runUnit {
        spend("e1", cat("food"), 12_300, date = "2026-08-05")
        val daily = snapshot().expenseDaily
        assertEquals(12_300, daily.first { it.day == LocalDate.parse("2026-08-05") }.amount.minor)
        assertEquals(30, daily.count { it.amount.isZero })
    }

    @Test fun aLateEveningTransactionStaysOnItsLocalDayAcrossTheUtcMidnight() = runUnit {
        // 23:50 IST on 5 Aug is 18:20 UTC the same day; 00:10 IST on 6 Aug is 18:40 UTC on 5 Aug. The local date decides the day.
        spend("late", cat("food"), 1_000, date = "2026-08-05")
        spend("early", cat("food"), 2_000, date = "2026-08-06")
        db.txnDao().get("early")!!.let { db.txnDao().update(it.copy(occurredAt = "2026-08-05T18:40:00Z")) }
        val daily = snapshot().expenseDaily.associate { it.day.toString() to it.amount.minor }
        assertEquals(1_000, daily["2026-08-05"])
        assertEquals(2_000, daily["2026-08-06"])
    }

    @Test fun aDeletedTransactionIsNotCounted() = runUnit {
        spend("e1", cat("food"), 10_000)
        spend("e2", cat("food"), 5_000)
        db.txnDao().get("e2")!!.let { db.txnDao().update(it.copy(deletedAt = "2026-08-11T10:00:00Z")) }
        assertEquals(10_000, snapshot().expense.minor)
    }

    @Test fun theFlowEmitsAgainWhenATransactionIsAdded() = runUnit {
        val before = analysis.observe(periodId).first()
        assertNotNull(before)
        assertEquals(0, before.snapshot.expense.minor)
        spend("e1", cat("food"), 7_700)
        assertEquals(7_700, analysis.observe(periodId).first()!!.snapshot.expense.minor)
    }

    @Test fun tenThousandTransactionsAggregateWithinTheBudget() = runUnit {
        val categories = db.categoryDao().allLive().filter { it.kind == "expense" }
        val salary = incomeCat()
        val rows = (0 until 10_000).map { i ->
            val income = i % 10 == 0
            val day = LocalDate.parse("2026-07-28").plusDays((i % 31).toLong())
            val at = "${day}T10:00:00Z"
            TxnEntity(
                id = "p-$i", userId = LocalUser.ID, categoryId = if (income) salary else categories[i % categories.size].id, budgetPeriodId = periodId,
                amountMinor = 1_000L + i, direction = if (income) "in" else "out", bucket = if (income) null else "NEEDS",
                occurredAt = at, occurredOnLocal = day.toString(),
                createdAt = at, createdOnLocal = day.toString(), updatedAt = at, source = "manual",
            )
        }
        db.txnDao().insertAll(rows)
        snapshot() // warm the JIT and the page cache
        val ms = (1..5).map { measureTimeMillis { kotlinx.coroutines.runBlocking { snapshot() } } }.min()
        println("ANALYSIS_PERF_MS=$ms for 10,000 transactions (best of 5, Robolectric JVM)")
        assertTrue(ms < 250, "snapshot took ${ms}ms")
        assertEquals(10_000, db.txnDao().count().toLong())
    }
}
