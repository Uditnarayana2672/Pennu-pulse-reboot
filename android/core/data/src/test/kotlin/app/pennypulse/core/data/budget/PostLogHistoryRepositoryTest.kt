package app.pennypulse.core.data.budget

import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.rules.ContentHistoryRepository
import app.pennypulse.core.data.rules.PostLogHistoryRepository
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.content.ContentType
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.money.Money
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** C2 / C3: what the quote and insight rules read (live rows, the period, the streak, confirmed no-spend days) and what rotation remembers. */
@RunWith(RobolectricTestRunner::class)
class PostLogHistoryRepositoryTest {
    private lateinit var db: PennyDatabase
    private lateinit var txns: TransactionRepository
    private lateinit var history: PostLogHistoryRepository
    private val clock = clockOn("2026-08-11")

    @Before fun open() {
        db = newDb()
        onboard(db)
        txns = TransactionRepository(db, clock, SeqIds("t"))
        history = PostLogHistoryRepository(db, clock)
    }

    @After fun close() = db.close()

    private suspend fun byKey(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id

    @Test fun aCategoryIsEssentialWhenItsBucketIsNeedsOrItsFlexibilityIsOneAndUnknownIsNull() = runUnit {
        val live = db.categoryDao().allLive().filter { it.kind == "expense" }
        val needs = live.first { it.defaultBucket == "NEEDS" }
        val wants = live.first { it.defaultBucket == "WANTS" && it.flexibility != 1 }
        assertTrue(history.category(needs.id)!!.essential)
        assertFalse(history.category(wants.id)!!.essential)
        assertEquals(wants.name, history.category(wants.id)!!.name)
        db.categoryDao().update(wants.copy(flexibility = 1))
        assertTrue(history.category(wants.id)!!.essential, "flexibility 1 is committed spending")
        assertNull(history.category("nope"), "the rules treat this as essential")
    }

    @Test fun entriesAreLiveIncomeAndExpenseRowsOnly() = runUnit {
        val food = byKey("food")
        val accounts = AccountRepository(db, clock, SeqIds("a"))
        val a = accounts.save(null, "HDFC", "tabler:cash", "bank", 0)
        val b = accounts.save(null, "Cash", "tabler:cash", "cash", 0)
        txns.save(TransactionDraft("e1", AddMode.EXPENSE, Money(26_000), categoryId = food))
        txns.save(TransactionDraft("e2", AddMode.EXPENSE, Money(5_000), categoryId = food, date = LocalDate.parse("2026-08-09")))
        txns.save(TransactionDraft("gone", AddMode.EXPENSE, Money(1_000), categoryId = food))
        txns.delete("gone")
        txns.save(TransactionDraft("in", AddMode.INCOME, Money(500_000), categoryId = byKey("salary")))
        txns.save(TransactionDraft("tr", AddMode.TRANSFER, Money(100_000), fromAccountId = a, toAccountId = b))
        val rows = history.entries(LocalDate.parse("2026-08-01"), LocalDate.parse("2026-08-11"))
        assertEquals(listOf(500_000L, 26_000L, 5_000L), rows.map { it.amountMinor }.sortedDescending())
        assertEquals(setOf(TxnDirection.OUT, TxnDirection.IN), rows.map { it.direction }.toSet())
        assertEquals(3, rows.size, "no transfer, no deleted row")
        assertEquals(1, history.entries(LocalDate.parse("2026-08-09"), LocalDate.parse("2026-08-09")).size)
    }

    @Test fun thePeriodOfASavedRowAndNoPreviousOneForTheFirst() = runUnit {
        txns.save(TransactionDraft("e1", AddMode.EXPENSE, Money(26_000), categoryId = byKey("food")))
        val period = history.period("e1")!!
        val row = db.budgetPeriodDao().all().single()
        assertEquals(LocalDate.parse(row.startsOn), period.startsOn)
        assertEquals(LocalDate.parse(row.endsOn), period.endsOn)
        assertNull(period.previousStartsOn)
        assertNull(history.period("missing"))
    }

    @Test fun theStreakIsTheOneHomeShows() = runUnit {
        assertEquals(0, history.streak())
        val summary = txns.save(TransactionDraft("e1", AddMode.EXPENSE, Money(26_000), categoryId = byKey("food")))
        assertEquals(summary.streak, history.streak())
        assertEquals(1, history.streak())
    }

    @Test fun noSpendDaysAreOnlyTheConfirmedOnesInTheWindow() = runUnit {
        fun day(
            date: String,
            confirmed: Boolean,
        ) = HabitLogEntity(
            "h-$date",
            LocalUser.ID,
            date,
            zeroSpendConfirmed = confirmed,
            logged = confirmed,
            createdAt = "2026-08-11T06:00:00Z",
            updatedAt = "2026-08-11T06:00:00Z",
        )
        listOf(day("2026-08-03", true), day("2026-08-05", true), day("2026-08-07", false), day("2026-08-12", true)).forEach { db.habitLogDao().insert(it) }
        assertEquals(2, history.noSpendDays(LocalDate.parse("2026-08-01"), LocalDate.parse("2026-08-10")))
        assertEquals(0, history.noSpendDays(LocalDate.parse("2026-08-10"), LocalDate.parse("2026-08-01")), "an empty window")
    }

    @Test fun rotationRemembersWhenEachItemWasShownAndHowOften() = runUnit {
        val shown = ContentHistoryRepository(db)
        assertEquals(emptyMap(), shown.lastShown(ContentType.QUOTE))
        shown.record("q1", ContentType.QUOTE, Instant.parse("2026-08-01T06:00:00Z"))
        shown.record("q1", ContentType.QUOTE, Instant.parse("2026-08-11T06:00:00Z"))
        shown.record("q2", ContentType.QUOTE, Instant.parse("2026-08-05T06:00:00Z"))
        shown.record("t1", ContentType.TIP, Instant.parse("2026-08-06T06:00:00Z"))
        assertEquals(mapOf("q1" to Instant.parse("2026-08-11T06:00:00Z"), "q2" to Instant.parse("2026-08-05T06:00:00Z")), shown.lastShown(ContentType.QUOTE))
        assertEquals(2, db.ruleDao().contentShownRow("q1")!!.timesShown)
        assertEquals(setOf("t1"), shown.lastShown(ContentType.TIP).keys)
    }
}
