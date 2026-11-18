package app.pennypulse.core.data.budget

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.rules.PostLogRepository
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.money.Money
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** B2: what the budget warning reads (the category's limit and spend in the saved row's period) and remembers (threshold_crossing). */
@RunWith(RobolectricTestRunner::class)
class PostLogRepositoryTest {
    private lateinit var db: PennyDatabase
    private lateinit var txns: TransactionRepository
    private lateinit var repo: PostLogRepository
    private val clock = clockOn("2026-08-11")

    @Before fun open() {
        db = newDb()
        onboard(db)
        txns = TransactionRepository(db, clock, SeqIds("t"))
        repo = PostLogRepository(db)
    }

    @After fun close() = db.close()

    private suspend fun cat(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id

    @Test fun theUseIsTheLimitWithCarryAndEverythingSpentIncludingThisSave() = runUnit {
        val food = cat("food")
        val periodId = db.budgetPeriodDao().all().single().id
        val limit = db.budgetLimitDao().find(periodId, food)!!
        txns.save(TransactionDraft("e1", AddMode.EXPENSE, Money(100_000), categoryId = food))
        txns.save(TransactionDraft("e2", AddMode.EXPENSE, Money(30_000), categoryId = food))
        val use = repo.categoryUseAfterSave("e2")!!
        assertEquals(periodId, use.periodId)
        assertEquals("Food", use.categoryName)
        assertEquals(limit.limitMinor + limit.carriedInMinor, use.limitMinor)
        assertEquals(130_000, use.spentMinor)
    }

    @Test fun nothingForRowsThatCannotWarn() = runUnit {
        txns.save(TransactionDraft("in", AddMode.INCOME, Money(500_000), categoryId = cat("salary")))
        assertNull(repo.categoryUseAfterSave("in"), "income")
        assertNull(repo.categoryUseAfterSave("missing"))
        val food = cat("food")
        txns.save(TransactionDraft("gone", AddMode.EXPENSE, Money(1_000), categoryId = food))
        txns.delete("gone")
        assertNull(repo.categoryUseAfterSave("gone"), "a deleted row")
        val periodId = db.budgetPeriodDao().all().single().id
        db.budgetLimitDao().softDelete(db.budgetLimitDao().find(periodId, food)!!.id, "2026-08-11T12:00:00Z")
        txns.save(TransactionDraft("nolimit", AddMode.EXPENSE, Money(1_000), categoryId = food))
        assertNull(repo.categoryUseAfterSave("nolimit"), "a category without a limit")
    }

    @Test fun aCrossingIsClaimedOnceForEachCategoryPeriodAndThreshold() = runUnit {
        val at = Instant.parse("2026-08-11T06:00:00Z")
        assertTrue(repo.claim("food", "p1", 80, at))
        assertFalse(repo.claim("food", "p1", 80, at))
        assertTrue(repo.claim("food", "p1", 100, at))
        assertTrue(repo.claim("food", "p2", 80, at))
        assertTrue(repo.claim("rent", "p1", 80, at))
        assertEquals(4, db.ruleDao().thresholdCount())
    }
}
