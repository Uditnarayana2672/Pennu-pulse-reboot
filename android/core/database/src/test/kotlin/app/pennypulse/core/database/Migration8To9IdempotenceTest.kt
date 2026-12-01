package app.pennypulse.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.database.entity.DebtDetailEntity
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P18 test-author: the 8 -> 9 migration is safe to run again over a database that already has the debt table and rows. */
@RunWith(RobolectricTestRunner::class)
class Migration8To9IdempotenceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-8-9-again.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    private fun debtRow() = DebtDetailEntity(
        categoryId = "loan", debtType = "emi", emiAmountMinor = 420_000, lastDueMonth = "2028-03", dueDay = 5, totalOwedMinor = null,
        counterpartyName = null, dueOn = null, createdAt = NOW, updatedAt = NOW, deletedAt = null, version = 3,
    )

    private fun seed() {
        PennyDatabase.build(context, name).apply {
            runBlocking {
                budgetPeriodDao().insert(period("open", "2026-07-28", "2026-08-27"))
                categoryDao().insert(category("loan", bucket = "DEBT", flex = 1))
                categoryDao().insert(category("food", flex = 3))
                budgetLimitDao().insert(limit("l1", "open", "loan", 420_000))
                debtDao().upsert(debtRow())
            }
            close()
        }
    }

    @Test fun reopeningAnUpToDateDatabaseChangesNothing() {
        seed()
        PennyDatabase.build(context, name).apply {
            try {
                runBlocking {
                    assertEquals(debtRow(), debtDao().find("loan"))
                    assertEquals(3, categoryDao().get("food")!!.flexibility)
                }
            } finally {
                close()
            }
        }
    }

    @Test fun runningTheMigrationOverAnExistingDebtTableKeepsItsRowsAndStillFixesFlexibility() {
        seed()
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            // A stale Debt category and limit that the migration must catch, while the debt_detail table and its row already exist.
            raw.execSQL("UPDATE category SET flexibility = 4 WHERE id = 'loan'")
            raw.execSQL("UPDATE budget_limit SET flexibility_override = 5 WHERE id = 'l1'")
            raw.version = 8
        }
        val db = PennyDatabase.build(context, name)
        try {
            runBlocking {
                assertEquals(debtRow(), assertNotNull(db.debtDao().find("loan")), "the existing schedule row is kept as it was")
                assertEquals(1, db.categoryDao().get("loan")!!.flexibility)
                assertEquals(1, db.budgetLimitDao().forPeriod("open").single().flexibilityOverride)
                assertEquals(3, db.categoryDao().get("food")!!.flexibility)
            }
            assertEquals(PennyDatabase.VERSION, db.openHelper.writableDatabase.version)
        } finally {
            db.close()
        }
    }
}
