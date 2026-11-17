package app.pennypulse.core.data.budget

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TransactionProblem
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionRepositoryTest {
    private lateinit var db: PennyDatabase
    private lateinit var repo: TransactionRepository
    private lateinit var accounts: AccountRepository
    private val clock = clockOn("2026-08-11")

    @Before fun open() {
        db = newDb()
        onboard(db)
        repo = TransactionRepository(db, clock, SeqIds("t"))
        accounts = AccountRepository(db, clock, SeqIds("a"))
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id
    private suspend fun account(name: String, opening: Long): String = accounts.save(null, name, "tabler:cash", "bank", opening)
    private fun expense(id: String, categoryId: String, amount: Long, accountId: String? = null, date: LocalDate? = null) =
        TransactionDraft(id, AddMode.EXPENSE, Money(amount), categoryId = categoryId, accountId = accountId, date = date)

    @Test fun anExpenseWritesOneRowWithTheBucketFrozenAndTheDatesFromTheClock() = runUnit {
        val food = cat("food")
        val summary = repo.save(expense("e1", food, 26_000))
        val row = db.txnDao().get("e1")!!
        assertEquals("out", row.direction)
        assertEquals("WANTS", row.bucket)
        assertEquals("2026-08-11", row.occurredOnLocal)
        assertEquals("2026-08-11", row.createdOnLocal)
        assertEquals("keypad", row.entryMethod)
        assertEquals(db.budgetPeriodDao().covering("2026-08-11")!!.id, row.budgetPeriodId)
        assertEquals(1, summary.streak)
        assertEquals(1, db.txnDao().count())
        assertEquals(1, db.habitLogDao().get(app.pennypulse.core.database.LocalUser.ID, "2026-08-11")!!.txnCount)
    }

    @Test fun remainingComesFromTheLimitMinusEverythingSpentInThePeriod() = runUnit {
        val food = cat("food")
        val limit = db.budgetLimitDao().forPeriod(db.budgetPeriodDao().all().single().id).first { it.categoryId == food }
        val s1 = repo.save(expense("e1", food, 100_000))
        assertEquals(Money(limit.limitMinor - 100_000), s1.remaining)
        val s2 = repo.save(expense("e2", food, 50_000))
        assertEquals(Money(limit.limitMinor - 150_000), s2.remaining)
    }

    @Test fun savingTheSameUuidTwiceCreatesOneRowAndOneHabitCount() = runUnit {
        val food = cat("food")
        val first = repo.save(expense("dup", food, 10_000))
        val second = repo.save(expense("dup", food, 10_000))
        assertEquals(false, first.duplicate)
        assertEquals(true, second.duplicate)
        assertEquals(1, db.txnDao().count())
        assertEquals(1, db.habitLogDao().get(app.pennypulse.core.database.LocalUser.ID, "2026-08-11")!!.txnCount)
    }

    @Test fun twoConcurrentSavesOfOneUuidCreateOneRow() = runUnit {
        val food = cat("food")
        kotlinx.coroutines.coroutineScope {
            val scope = this
            List(8) { scope.async(kotlinx.coroutines.Dispatchers.Default) { repo.save(expense("race", food, 10_000)) } }.forEach { it.await() }
        }
        assertEquals(1, db.txnDao().count())
        assertEquals(1, db.habitLogDao().get(app.pennypulse.core.database.LocalUser.ID, "2026-08-11")!!.txnCount)
    }

    @Test fun anExpenseDoesNotMoveAnyStoredBalanceButTheDerivedOneFollows() = runUnit {
        val hdfc = account("HDFC", 1_240_000)
        // The anchor was stamped at "now"; an expense logged a moment later must lower the derived balance.
        val later = TransactionRepository(db, java.time.Clock.offset(clock, java.time.Duration.ofMinutes(5)), SeqIds("t2"))
        later.save(expense("e1", cat("food"), 26_000, hdfc))
        val derived = AccountRepository(db, java.time.Clock.offset(clock, java.time.Duration.ofMinutes(10)), SeqIds("a2")).getDerivedBalance(hdfc)
        assertEquals(1_240_000L - 26_000, derived)
    }

    @Test fun incomeUsesAnIncomeCategoryAndCarriesNoBucket() = runUnit {
        val salary = cat("salary")
        repo.save(TransactionDraft("i1", AddMode.INCOME, Money(2_500_000), categoryId = salary))
        val row = db.txnDao().get("i1")!!
        assertEquals("in", row.direction)
        assertNull(row.bucket)
        assertFailsWith<IllegalArgumentException> { repo.save(TransactionDraft("i2", AddMode.INCOME, Money(100), categoryId = cat("food"))) }
        assertFailsWith<IllegalArgumentException> { repo.save(expense("x", salary, 100)) }
        assertEquals(1, db.txnDao().count())
    }

    @Test fun aTransferWritesTwoLinkedExcludedRowsWithNoCategoryOrBucket() = runUnit {
        val hdfc = account("HDFC", 1_240_000)
        val cash = account("Cash", 50_000)
        val later = java.time.Clock.offset(clock, java.time.Duration.ofMinutes(5))
        val transfers = TransactionRepository(db, later, SeqIds("t2"))
        transfers.save(TransactionDraft("tr", AddMode.TRANSFER, Money(500_000), fromAccountId = hdfc, toAccountId = cash))
        val from = db.txnDao().get("tr")!!
        val to = db.txnDao().get(from.transferPeerTxnId!!)!!
        assertEquals("transfer", from.direction)
        assertEquals("from", from.transferRole)
        assertEquals("to", to.transferRole)
        assertEquals("tr", to.transferPeerTxnId)
        assertTrue(from.isExcluded && to.isExcluded)
        assertNull(from.categoryId)
        assertNull(to.bucket)
        assertEquals(hdfc, from.accountId)
        assertEquals(cash, to.accountId)
        val view = AccountRepository(db, java.time.Clock.offset(clock, java.time.Duration.ofMinutes(10)), SeqIds("a2"))
        assertEquals(1_240_000L - 500_000, view.getDerivedBalance(hdfc))
        assertEquals(50_000L + 500_000, view.getDerivedBalance(cash))
        // A transfer is never spending (S-G-6) and never touches the streak (C-26 family).
        assertEquals(0, db.txnDao().spentByCategory(from.budgetPeriodId!!).size)
        assertNull(db.habitLogDao().get(app.pennypulse.core.database.LocalUser.ID, "2026-08-11"))
    }

    @Test fun aTransferFromAnAccountToItselfIsRefusedAndWritesNothing() = runUnit {
        val hdfc = account("HDFC", 1_000)
        assertFailsWith<IllegalArgumentException> {
            repo.save(TransactionDraft("tr", AddMode.TRANSFER, Money(100), fromAccountId = hdfc, toAccountId = hdfc))
        }
        assertEquals(0, db.txnDao().count())
    }

    @Test fun aDatePastEveryPeriodMaterialisesTheOlderPeriodWithNoLimits() = runUnit {
        val before = db.budgetPeriodDao().all().size
        repo.save(expense("old", cat("food"), 10_000, date = LocalDate.parse("2026-07-10")))
        val periods = db.budgetPeriodDao().all()
        assertEquals(before + 1, periods.size)
        val older = periods.first()
        assertEquals("2026-06-28", older.startsOn)
        assertEquals("2026-07-27", older.endsOn)
        assertEquals(older.id, db.txnDao().get("old")!!.budgetPeriodId)
        assertEquals(0, db.budgetLimitDao().forPeriod(older.id).size)
        // The comp's bug was falling back to "the last period".
        assertNotEquals(periods.last().id, db.txnDao().get("old")!!.budgetPeriodId)
    }

    @Test fun aFailedSaveAfterMaterialisingLeavesNoPeriodBehind() = runUnit {
        val before = db.budgetPeriodDao().all().size
        assertFailsWith<IllegalArgumentException> { repo.save(expense("bad", cat("salary"), 100, date = LocalDate.parse("2026-05-01"))) }
        assertEquals(before, db.budgetPeriodDao().all().size)
        assertEquals(0, db.txnDao().count())
        assertNull(db.habitLogDao().get(app.pennypulse.core.database.LocalUser.ID, "2026-08-11"))
    }

    @Test fun futureDatesAndAbsurdPastDatesAreRefused() = runUnit {
        assertFailsWith<IllegalArgumentException> { repo.save(expense("f", cat("food"), 100, date = LocalDate.parse("2026-08-12"))) }
        assertFailsWith<IllegalArgumentException> { repo.save(expense("p", cat("food"), 100, date = LocalDate.parse("2001-01-01"))) }
        assertEquals(1, db.budgetPeriodDao().all().size)
    }

    @Test fun amountsOutsideTheCapAreRefused() = runUnit {
        assertFailsWith<IllegalArgumentException> { repo.save(expense("z", cat("food"), 0)) }
        assertFailsWith<IllegalArgumentException> { repo.save(expense("big", cat("food"), Money.MAX_ENTRY.minor + 1)) }
    }

    /** P7 §0.2.7: a new transaction takes its category's default bucket; there is no override any more. */
    @Test fun aNewExpenseTakesItsCategorysDefaultBucket() = runUnit {
        repo.save(expense("a", cat("groceries"), 100))
        repo.save(expense("b", cat("food"), 100))
        assertEquals("NEEDS", db.txnDao().get("a")!!.bucket)
        assertEquals("WANTS", db.txnDao().get("b")!!.bucket)
    }

    @Test fun movingADateAcrossAPeriodBoundaryMovesTheSpendAndKeepsTheTotalsReconciled() = runUnit {
        val food = cat("food")
        repo.save(expense("e", food, 40_000))
        val current = db.budgetPeriodDao().all().single()
        assertEquals(40_000L, db.txnDao().spentByCategory(current.id).single().spentMinor)
        repo.changeDate("e", LocalDate.parse("2026-07-20"))
        val periods = db.budgetPeriodDao().all()
        val older = periods.first()
        assertEquals(older.id, db.txnDao().get("e")!!.budgetPeriodId)
        assertEquals(0, db.txnDao().spentByCategory(current.id).size)
        assertEquals(40_000L, db.txnDao().spentByCategory(older.id).single().spentMinor)
        repo.changeDate("e", LocalDate.parse("2026-08-05"))
        assertEquals(current.id, db.txnDao().get("e")!!.budgetPeriodId)
        assertEquals(0, db.txnDao().spentByCategory(older.id).size)
    }

    @Test fun movingATransferMovesBothLegs() = runUnit {
        val a = account("A", 1_000)
        val b = account("B", 1_000)
        repo.save(TransactionDraft("tr", AddMode.TRANSFER, Money(100), fromAccountId = a, toAccountId = b))
        repo.changeDate("tr", LocalDate.parse("2026-07-15"))
        val legs = listOf(db.txnDao().get("tr")!!, db.txnDao().get(db.txnDao().get("tr")!!.transferPeerTxnId!!)!!)
        assertEquals(setOf("2026-07-15"), legs.map { it.occurredOnLocal }.toSet())
        assertEquals(1, legs.map { it.budgetPeriodId }.toSet().size)
    }

    @Test fun theLocalOnlyEntryTelemetryIsCapturedOnEverySave() = runUnit {
        repo.save(expense("t1", cat("food"), 100).copy(entryDurationMs = 4_200, editedBeforeSave = true))
        val row = db.txnDao().get("t1")!!
        assertEquals("keypad", row.entryMethod)
        assertEquals(4_200, row.entryDurationMs)
        assertTrue(row.editedBeforeSave)
    }

    /** P7 §0.2.7: merchant, why and payment method are no longer captured, so every save writes them null. */
    @Test fun saveNeverWritesMerchantWhyOrPaymentMethod() = runUnit {
        repo.save(expense("e", cat("food"), 100).copy(note = "Dinner order"))
        repo.save(TransactionDraft("i", AddMode.INCOME, Money(100), categoryId = cat("salary")))
        repo.save(TransactionDraft("tr", AddMode.TRANSFER, Money(100), fromAccountId = account("A", 1_000), toAccountId = account("B", 0)))
        db.txnDao().between("2026-01-01", "2026-12-31").also { assertEquals(4, it.size) }.forEach {
            assertNull(it.merchant)
            assertNull(it.merchantNormalized)
            assertNull(it.why)
            assertNull(it.instrument)
        }
    }

    @Test fun anExpenseWithNoAccountIsValid() = runUnit {
        repo.save(expense("n", cat("food"), 100))
        assertNull(db.txnDao().get("n")!!.accountId)
    }

    /** P8 part B, S1-C5: through the port a broken rule is Validation with its key, never an exception, and nothing is written. */
    @Test fun thePortReturnsABrokenRuleAsItsKey() = runUnit {
        val future = repo.saveTransaction(expense("f", cat("food"), 100, date = LocalDate.parse("2026-08-12")))
        assertEquals(PennyResult.Err(PennyError.Validation(mapOf(TransactionProblem.FIELD to TransactionProblem.FUTURE_DATE.key))), future)
        assertNull(db.txnDao().get("f"))
        val gone = repo.editTransaction("missing", TxnEdit(Money(100), cat("food"), LocalDate.parse("2026-08-11"), null, null))
        assertEquals(PennyResult.Err(PennyError.Validation(mapOf(TransactionProblem.FIELD to TransactionProblem.NOT_FOUND.key))), gone)
    }

    @Test fun thePortSavesAndReturnsTheSummary() = runUnit {
        val saved = repo.saveTransaction(expense("ok", cat("food"), 26_000))
        assertEquals(1, (saved as PennyResult.Ok).value.streak)
    }
}
