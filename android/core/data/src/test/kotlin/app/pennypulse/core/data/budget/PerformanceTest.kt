package app.pennypulse.core.data.budget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import java.io.File
import java.time.LocalDate
import kotlin.system.measureTimeMillis
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * S-NF-1 / S-NF-2 with a year of data: 2,000 transactions over 13 periods. The JVM times are generous ceilings that catch an accidental
 * full-history query; the query-plan assertions are the real guarantee (every period-scoped read uses an index). The same seeded
 * database file is written to build/seeded/ so cold start can be timed on a device (docs/progress.md section 5).
 */
@RunWith(RobolectricTestRunner::class)
class PerformanceTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")
    private val file = File("build/seeded/penny_pulse_2000.db")

    @Before fun seed() {
        file.parentFile.mkdirs()
        listOf("", "-wal", "-shm", "-journal").forEach { File(file.path + it).delete() }
        db = PennyDatabase.build(ApplicationProvider.getApplicationContext<Context>(), file.absolutePath)
        kotlinx.coroutines.runBlocking {
            val ids = SeqIds("o")
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
            val current = db.budgetPeriodDao().all().single()
            val limits = db.budgetLimitDao().forPeriod(current.id)
            val periods = mutableListOf(current)
            var end = LocalDate.parse(current.startsOn).minusDays(1)
            repeat(12) { i ->
                val start = end.withDayOfMonth(1).let { LocalDate.of(end.year, end.monthValue, 28).let { d -> if (d.isAfter(end)) d.minusMonths(1) else d } }
                val p = current.copy(id = "old-$i", startsOn = start.toString(), endsOn = end.toString(), carriedFromBudgetPeriodId = null, metadata = "{}")
                db.budgetPeriodDao().insert(p)
                limits.forEach { l: BudgetLimitEntity -> db.budgetLimitDao().insert(l.copy(id = "l-$i-${l.categoryId}", budgetPeriodId = p.id)) }
                periods += p
                end = start.minusDays(1)
            }
            val categories = db.categoryDao().allLive().filter {
                it.kind == "expense" &&
                    it.templateKey?.startsWith("unaccounted") != true &&
                    it.defaultBucket != null
            }
            val first = LocalDate.parse(periods.last().startsOn)
            val days = java.time.temporal.ChronoUnit.DAYS.between(first, LocalDate.parse("2026-08-11")).toInt() + 1
            val rows = (0 until 2_000).map { i ->
                val day = first.plusDays((i * 7919L % days))
                val period = periods.first { day >= LocalDate.parse(it.startsOn) && day <= LocalDate.parse(it.endsOn) }
                val c = categories[i % categories.size]
                val at = "${day}T${(8 + i % 12).toString().padStart(2, '0')}:${(i % 60).toString().padStart(2, '0')}:00Z"
                TxnEntity(
                    id = "t-$i", userId = LocalUser.ID, categoryId = c.id, budgetPeriodId = period.id, amountMinor = 10_000L + (i * 37L % 90_000),
                    direction = "out",
                    bucket = c.defaultBucket, occurredAt = at, occurredOnLocal = day.toString(), createdAt = at,
                    createdOnLocal = day.toString(), updatedAt = at,
                    merchant = if (i % 3 == 0) "Merchant ${i % 40}" else null, source = "manual", entryMethod = "keypad",
                )
            }
            db.txnDao().insertAll(rows)
        }
    }

    @After fun close() {
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        db.close()
    }

    private fun plan(sql: String, vararg args: String): String =
        db.openHelper.writableDatabase.query("EXPLAIN QUERY PLAN $sql", args).use { c ->
            buildString { while (c.moveToNext()) append(c.getString(3)).append(" | ") }
        }

    @Test fun twoThousandTransactionsAreSeeded() = runUnit {
        assertEquals(2_000, db.txnDao().count())
        assertEquals(13, db.budgetPeriodDao().all().size)
    }

    @Test fun everyPeriodScopedReadUsesAnIndexNotAScan() = runUnit {
        val spend =
            plan(
                "SELECT category_id, SUM(amount_minor) FROM txn WHERE budget_period_id = ? AND deleted_at IS NULL AND direction = 'out' AND is_excluded = 0 GROUP BY category_id",
                "p",
            )
        assertTrue("txn_period_category" in spend || "txn_budget_period" in spend, spend)
        val records = plan("SELECT * FROM txn WHERE budget_period_id = ? AND deleted_at IS NULL ORDER BY occurred_on_local DESC", "p")
        assertTrue("txn_budget_period" in records || "txn_period_category" in records, records)
        assertTrue("SCAN txn" !in records, records)
        val limits = plan("SELECT * FROM budget_limit WHERE budget_period_id = ? AND deleted_at IS NULL", "p")
        assertTrue("budget_limit" in limits && "SCAN budget_limit" !in limits, limits)
    }

    @Test fun theBudgetRecordsAndHomeScreensLoadWellUnderASecondOnAYearOfData() = runUnit {
        val budget = BudgetRepository(db, clock, SeqIds("b"))
        val current = budget.prepareCurrent()
        val boardMs = measureTimeMillis { budget.observeBoard(current).first() }
        val recordsMs = measureTimeMillis { RecordsRepository(db, clock).observe(current).first() }
        val homeMs = measureTimeMillis { HomeRepository(db, clock).observe().first() }
        val streakMs = measureTimeMillis { StreakService(db, clock, SeqIds("s")).rollover() }
        println("PERF board=${boardMs}ms records=${recordsMs}ms home=${homeMs}ms streak=${streakMs}ms")
        listOf(boardMs, recordsMs, homeMs, streakMs).forEach { assertTrue(it < 1_000, "took $it ms") }
        // The page for ONE period never loads the other twelve periods' transactions.
        val data = RecordsRepository(db, clock).observe(current).first()!!
        assertTrue(data.model.summary.transactionCount < 400, "loaded ${data.model.summary.transactionCount}")
    }
}
