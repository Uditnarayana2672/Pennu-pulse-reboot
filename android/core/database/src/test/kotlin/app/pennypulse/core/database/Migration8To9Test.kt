package app.pennypulse.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P18: v8 -> v9 adds the empty Debt schedule table and makes Debt flexibility 1 everywhere (DT-C3): on every Debt category and on every
 * limit of one, in open and closed periods alike. Other buckets and every amount are untouched. Room validates on open.
 */
@RunWith(RobolectricTestRunner::class)
class Migration8To9Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-8-9.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    @Test fun migratingFromV8AddsTheEmptyDebtTableAndMakesDebtFlexibilityOne() {
        PennyDatabase.build(context, name).apply {
            runBlocking {
                budgetPeriodDao().insert(period("closed", "2026-06-28", "2026-07-27"))
                budgetPeriodDao().insert(period("open", "2026-07-28", "2026-08-27"))
                categoryDao().insert(category("food", flex = 3))
                categoryDao().insert(category("loan", bucket = "DEBT", flex = 4))
                categoryDao().insert(category("custom-debt", bucket = "DEBT", flex = 3))
                categoryDao().insert(category("seed-debt", bucket = "DEBT", flex = 1))
                categoryDao().insert(category("old-future", bucket = "FUTURE", flex = 2))
                budgetLimitDao().insert(limit("l1", "closed", "loan", 420_000).copy(flexibilityOverride = 5))
                budgetLimitDao().insert(limit("l2", "open", "loan", 420_000).copy(flexibilityOverride = 2))
                budgetLimitDao().insert(limit("l3", "open", "custom-debt", 100_000))
                budgetLimitDao().insert(limit("l4", "open", "food", 900_000).copy(flexibilityOverride = 4))
                budgetLimitDao().insert(limit("l5", "open", "old-future", 300_000).copy(flexibilityOverride = 2))
            }
            close()
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            PennyDatabase.DEBT_TABLES.forEach { raw.execSQL("DROP TABLE $it") }
            raw.version = 8
        }

        val db = PennyDatabase.build(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(PennyDatabase.VERSION, sql.version)
            PennyDatabase.DEBT_TABLES.forEach { table ->
                sql.query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(0, it.getInt(0), "$table starts empty")
                }
            }
            val flex = sql.query("SELECT id, flexibility FROM category").use {
                buildMap { while (it.moveToNext()) put(it.getString(0), if (it.isNull(1)) null else it.getInt(1)) }
            }
            assertEquals(1, flex["loan"])
            assertEquals(1, flex["custom-debt"])
            assertEquals(1, flex["seed-debt"])
            assertEquals(3, flex["food"], "other buckets are untouched")
            assertEquals(2, flex["old-future"], "FUTURE is untouched")
            val override = sql.query("SELECT id, flexibility_override, limit_minor FROM budget_limit").use {
                buildMap { while (it.moveToNext()) put(it.getString(0), (if (it.isNull(1)) null else it.getInt(1)) to it.getLong(2)) }
            }
            assertEquals(1 to 420_000L, override["l1"], "a closed period's Debt limit is set to 1 and its amount stays")
            assertEquals(1 to 420_000L, override["l2"])
            assertEquals(1 to 100_000L, override["l3"], "a Debt limit with no override gets 1")
            assertEquals(4 to 900_000L, override["l4"])
            assertEquals(2 to 300_000L, override["l5"])
            sql.query("PRAGMA foreign_key_check").use { assertTrue(!it.moveToFirst()) }
            assertNull(runBlocking { db.debtDao().find("loan") })
        } finally {
            db.close()
        }
    }
}
