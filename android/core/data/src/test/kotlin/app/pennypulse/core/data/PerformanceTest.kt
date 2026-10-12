package app.pennypulse.core.data

import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.PeriodService
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.home.HomeRepository
import app.pennypulse.core.data.records.RecordsRepository
import app.pennypulse.core.data.streak.StreakService
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.core.database.serializedTransaction
import java.time.Clock
import java.time.LocalDate
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * S-NF-1 / S-NF-2 on the JVM. Cold start to Home can only be timed on a phone (progress.md records that it was not); what this
 * proves is that the screens' reads are period-scoped and indexed, and stay fast with a year and a half of history (2,000 rows).
 */
@RunWith(RobolectricTestRunner::class)
class PerformanceTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private fun plan(sql: String): String {
        val c = db.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN $sql")
        val plan = buildString { while (c.moveToNext()) append(c.getString(3)).append(' ') }
        c.close()
        return plan
    }

    @Test fun theRecordsQueryUsesAPeriodIndex() {
        val p = plan("SELECT * FROM txn WHERE budget_period_id = 'p1' AND deleted_at IS NULL")
        assertTrue("txn_period_category" in p || "txn_budget_period" in p, "Records must not scan txn: $p")
    }

    @Test fun theHomeSpendQueryUsesAPeriodIndex() {
        val p = plan(
            "SELECT COALESCE(SUM(amount_minor), 0) FROM txn WHERE budget_period_id = 'p1' AND deleted_at IS NULL " +
                "AND direction = 'out' AND is_excluded = 0",
        )
        assertTrue("txn_period_category" in p || "txn_budget_period" in p, "Home must not scan txn: $p")
    }

    @Test fun twoThousandTransactionsLoadHomeAndRecordsQuickly() = runUnit {
        val budget = BudgetRepository(db, clock, SeqIds("b"))
        // Materialise eighteen months of periods, then spread 2,000 rows across them.
        val start = LocalDate.parse("2025-03-01")
        val categories = db.categoryDao().allLive().filter { it.kind == "expense" && it.defaultBucket in setOf("NEEDS", "WANTS") }
        val periods = PeriodServiceProbe.ensureRange(db, clock, start, LocalDate.parse("2026-08-11"))
        val rows = (0 until 2_000).map { i ->
            val day = start.plusDays((i % 528).toLong())
            val cat = categories[i % categories.size]
            val stamp = "${day}T06:30:00Z"
            TxnEntity(
                id = "seed-$i", userId = LocalUser.ID, categoryId = cat.id, budgetPeriodId = periods.getValue(day), amountMinor = 10_000L + i,
                direction = "out", bucket = cat.defaultBucket, occurredAt = stamp, occurredOnLocal = day.toString(), createdAt = stamp,
                createdOnLocal = day.toString(), updatedAt = stamp,
            )
        }
        db.txnDao().insertAll(rows)
        val current = budget.prepareCurrent()
        val t0 = System.nanoTime()
        HomeRepository(db, clock, StreakService(db, clock, SeqIds("s"))).observe().first()
        RecordsRepository(db, clock, SeqIds("r"), TransactionRepository(db, clock, SeqIds("t"))).observe(current).first()
        val ms = (System.nanoTime() - t0) / 1_000_000
        // Generous for a JVM-emulated SQLite; a regression to a full-history scan shows up as seconds, not tens of milliseconds.
        assertTrue(ms < 1_500, "Home + Records took $ms ms with 2,000 rows")
    }
}

/** Materialises every period from [from] to [to] and maps each day to its period id. */
private object PeriodServiceProbe {
    suspend fun ensureRange(db: PennyDatabase, clock: Clock, from: LocalDate, to: LocalDate): Map<LocalDate, String> {
        val service = PeriodService(db, clock, SeqIds("p"))
        val out = HashMap<LocalDate, String>()
        db.serializedTransaction {
            var d = from
            while (!d.isAfter(to)) {
                val p = service.ensureFor(d)
                val end = LocalDate.parse(p.endsOn)
                var x = d
                while (!x.isAfter(end) && !x.isAfter(to)) {
                    out[x] = p.id
                    x = x.plusDays(1)
                }
                d = end.plusDays(1)
            }
        }
        return out
    }
}
