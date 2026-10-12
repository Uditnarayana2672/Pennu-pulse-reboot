package app.pennypulse.core.data

import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.TransactionDraft
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.home.HomeRepository
import app.pennypulse.core.data.records.RecordsRepository
import app.pennypulse.core.data.streak.StreakService
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.MerchantRuleEntity
import app.pennypulse.core.database.entity.NotificationLedgerEntity
import app.pennypulse.core.database.entity.RecurringEntity
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * architecture.md Part G: one row in every Phase 2 table created in Prompt 1 (recurring, merchant_rule, notification_ledger), then
 * every Phase 1 read path — Budget, Records, Home, the streak — must return exactly what it returned before.
 */
@RunWith(RobolectricTestRunner::class)
class ForwardCompatibilityTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private data class Figures(val boardSpent: Money, val records: Int, val recordsExpense: Money, val homeSafe: Money?, val streak: Int)

    private suspend fun figures(): Figures {
        val budget = BudgetRepository(db, clock, SeqIds("b"))
        val period = budget.prepareCurrent()
        val board = budget.observeBoard(period).first()!!
        val txns = TransactionRepository(db, clock, SeqIds("t"))
        val records = RecordsRepository(db, clock, SeqIds("r"), txns).observe(period).first()!!
        val home = HomeRepository(db, clock, StreakService(db, clock, SeqIds("s"))).observe().first()
        return Figures(board.model.header.spent, records.model.summary.count, records.model.summary.expense, home.safeToSpend?.displayed, home.streak.current)
    }

    @Test fun phaseOneReadsAreUnchangedByPhaseTwoRows() = runUnit {
        val food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        TransactionRepository(db, clock, SeqIds("t")).save(TransactionDraft("e1", AddMode.EXPENSE, Money(26_000), categoryId = food))
        val before = figures()
        val now = "2026-08-11T06:30:00Z"
        db.phase2().insertRecurring(
            RecurringEntity(
                id = "r1", userId = LocalUser.ID, name = "Rent", categoryId = food, amountMinor = 590_625, dayOfMonth = 1,
                nextDueOn = "2026-09-01", createdAt = now, updatedAt = now,
            ),
        )
        db.phase2().insertMerchantRule(MerchantRuleEntity(id = "m1", userId = LocalUser.ID, merchantPattern = "swiggy", categoryId = food, createdAt = now))
        db.phase2().insertNotification(
            NotificationLedgerEntity(
                id = "n1", userId = LocalUser.ID, slot = "daily", kind = "nudge", localDate = "2026-08-11", localWeek = "2026-08-10",
                title = "t", body = "b", sentAt = now,
            ),
        )
        assertEquals(before, figures())
        assertEquals(Money(26_000), before.boardSpent)
        assertEquals(1, before.records)
    }
}
