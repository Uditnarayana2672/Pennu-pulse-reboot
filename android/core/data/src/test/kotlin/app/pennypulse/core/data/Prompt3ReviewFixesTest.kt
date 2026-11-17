package app.pennypulse.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.budget.PeriodService
import app.pennypulse.core.data.export.DataExporter
import app.pennypulse.core.data.settings.SalaryDateService
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.budget.TransactionDraft
import java.io.File
import java.util.zip.ZipFile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Regression tests for the issues found when reviewing Prompt 3 (docs/progress.md section 6). */
@RunWith(RobolectricTestRunner::class)
class Prompt3ReviewFixesTest {
    private lateinit var db: PennyDatabase

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    @Test fun csvCellsThatLookLikeFormulasAreNeutralisedButNumbersAreNot() = runUnit {
        val profile = db.profileDao().get()!!
        db.profileDao().update(profile.copy(displayName = "=HYPERLINK(\"http://x\")", monthlyIncomeMinor = 2_625_000L))
        val exporter = DataExporter(db, ApplicationProvider.getApplicationContext<Context>())
        ZipFile(exporter.exportCsv()).use { zip ->
            val csv = zip.getInputStream(zip.getEntry("profile.csv")).bufferedReader().readText()
            assertTrue(csv.contains("\"'=HYPERLINK("), csv)
            assertFalse(csv.contains("\"=HYPERLINK"), csv)
            assertTrue(csv.contains("\"2625000\""), csv) // plain numbers stay numbers
        }
    }

    @Test fun aNewExportRemovesThePreviousPlaintextFiles() = runUnit {
        val exporter = DataExporter(db, ApplicationProvider.getApplicationContext<Context>())
        val json = exporter.exportJson()
        assertTrue(json.exists())
        val csv = exporter.exportCsv()
        assertFalse(json.exists())
        assertEquals(listOf("penny-pulse-csv.zip"), (csv.parentFile as File).list()!!.toList())
    }

    @Test fun aSalaryChangeLeavesEveryClosedPeriodAndItsLimitsUntouched() = runUnit {
        val open = db.budgetPeriodDao().all().single()
        db.budgetPeriodDao().insert(open.copy(id = "closed", startsOn = "2026-06-28", endsOn = "2026-07-27", carriedFromBudgetPeriodId = null))
        db.budgetLimitDao().forPeriod(open.id).forEach { db.budgetLimitDao().insert(it.copy(id = "c-${it.categoryId}", budgetPeriodId = "closed")) }
        val before = db.budgetPeriodDao().get("closed") to db.budgetLimitDao().forPeriod("closed")
        SalaryDateService(db, clockOn("2026-08-11"), SeqIds("s")).updateSalaryDate(5)
        assertEquals(before, db.budgetPeriodDao().get("closed") to db.budgetLimitDao().forPeriod("closed"))
    }

    @Test fun thePeriodStartedByASalaryChangeCarriesAProvisionalFigureThatFollowsLaterSpend() = runUnit {
        val food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        val current = db.budgetPeriodDao().all().single()
        val limit = db.budgetLimitDao().find(current.id, food)!!
        db.budgetLimitDao().update(limit.copy(rollover = "carry"))
        SalaryDateService(db, clockOn("2026-08-11"), SeqIds("s")).updateSalaryDate(5)
        // P7 §0.5: the new period starts empty; the user copies the plan into it.
        app.pennypulse.core.data.budget.BudgetRepository(db, clockOn("2026-08-11"), SeqIds("b")).copyFromPrevious(db.budgetPeriodDao().all().last().id)
        val next = db.budgetPeriodDao().all().last()
        assertFalse(next.metadata.contains("carry_settled")) // a copied "settled" flag would freeze a provisional figure
        val provisional = db.budgetLimitDao().find(next.id, food)!!.carriedInMinor
        assertEquals(limit.limitMinor, provisional)
        // Spend lands in the stretched period after the change: the next period's carry must follow it.
        val txns = app.pennypulse.core.data.budget.TransactionRepository(db, clockOn("2026-08-11"), SeqIds("t"))
        txns.save(
            TransactionDraft(
                "x",
                app.pennypulse.domain.budget.AddMode.EXPENSE,
                app.pennypulse.domain.money.Money(100_000),
                categoryId = food,
            ),
        )
        db.serializedTransaction { PeriodService(db, clockOn("2026-08-11"), SeqIds("p")).refreshCarriedIn(db.budgetPeriodDao().get(next.id)!!) }
        assertEquals(limit.limitMinor - 100_000, db.budgetLimitDao().find(next.id, food)!!.carriedInMinor)
    }
}
