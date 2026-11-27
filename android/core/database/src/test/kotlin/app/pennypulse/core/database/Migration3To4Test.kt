package app.pennypulse.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.database.entity.LearnedPreferenceEntity
import app.pennypulse.core.database.entity.TxnReviewEntity
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Step 5: v3 -> v4 adds the four review tables, empty, and keeps every existing row. Room validates the result on open. */
@RunWith(RobolectricTestRunner::class)
class Migration3To4Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-3-4.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    @Test fun migratingFromV3AddsTheEmptyReviewTablesAndKeepsTheData() {
        PennyDatabase.build(context, name).apply {
            runBlocking {
                budgetPeriodDao().insert(period())
                categoryDao().insert(category("food"))
                txnDao().insert(spend("t1", "food", "p1"))
            }
            close()
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            PennyDatabase.REVIEW_TABLES.forEach { raw.execSQL("DROP TABLE $it") }
            downgradeTxnToV4(raw)
            raw.version = 3
        }

        val db = PennyDatabase.build(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(PennyDatabase.VERSION, sql.version, "v3 migrates through v4 to the current version")
            assertEquals(1, runBlocking { db.txnDao().count() })
            PennyDatabase.REVIEW_TABLES.forEach { table ->
                sql.query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(0, it.getInt(0), "$table starts empty")
                }
            }
            runBlocking {
                db.reviewDao().mark(TxnReviewEntity("t1", "category_guessed", NOW))
                assertEquals(listOf("t1"), db.reviewDao().observeMarks().first().map { it.txnId })
                db.reviewDao().upsertLearned(LearnedPreferenceEntity("l1", "word_to_category", "rapido", "food", 1, NOW))
                assertEquals("food", db.reviewDao().learned("word_to_category", "rapido")?.valueId)
            }
            sql.query("PRAGMA foreign_key_check").use { assertTrue(!it.moveToFirst()) }
        } finally {
            db.close()
        }
    }
}
