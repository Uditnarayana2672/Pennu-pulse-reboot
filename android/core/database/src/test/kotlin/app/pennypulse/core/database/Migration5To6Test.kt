package app.pennypulse.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P16b part G: v5 -> v6 adds the two memory tables, empty, and keeps every existing row. Room validates the result on open. */
@RunWith(RobolectricTestRunner::class)
class Migration5To6Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-5-6.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    @Test fun migratingFromV5AddsTheEmptyMemoryTablesAndKeepsTheData() {
        PennyDatabase.build(context, name).apply {
            runBlocking {
                budgetPeriodDao().insert(period())
                categoryDao().insert(category("food"))
                txnDao().insert(spend("t1", "food", "p1"))
            }
            close()
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            PennyDatabase.MEMORY_TABLES.forEach { raw.execSQL("DROP TABLE $it") }
            raw.version = 5
        }

        val db = PennyDatabase.build(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(PennyDatabase.VERSION, sql.version)
            assertEquals(1, runBlocking { db.txnDao().count() })
            PennyDatabase.MEMORY_TABLES.forEach { table ->
                sql.query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(0, it.getInt(0), "$table starts empty")
                }
            }
            sql.query("PRAGMA foreign_key_check").use { assertTrue(!it.moveToFirst()) }
        } finally {
            db.close()
        }
    }
}
