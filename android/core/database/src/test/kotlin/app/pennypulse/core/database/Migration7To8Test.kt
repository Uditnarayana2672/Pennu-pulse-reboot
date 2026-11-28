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

/** P17 part H: v7 -> v8 adds the link table, empty, and keeps every existing row. Room validates on open. */
@RunWith(RobolectricTestRunner::class)
class Migration7To8Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-7-8.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    @Test fun migratingFromV7AddsTheEmptyLinkTableAndKeepsTheData() {
        PennyDatabase.build(context, name).apply {
            runBlocking {
                budgetPeriodDao().insert(period())
                categoryDao().insert(category("food"))
                txnDao().insert(spend("t1", "food", "p1"))
            }
            close()
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            PennyDatabase.LINK_TABLES.forEach { raw.execSQL("DROP TABLE $it") }
            raw.version = 7
        }

        val db = PennyDatabase.build(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(PennyDatabase.VERSION, sql.version)
            assertEquals(1, runBlocking { db.txnDao().count() })
            PennyDatabase.LINK_TABLES.forEach { table ->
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
