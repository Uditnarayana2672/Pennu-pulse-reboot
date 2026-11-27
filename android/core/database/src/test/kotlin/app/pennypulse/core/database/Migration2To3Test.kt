package app.pennypulse.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.database.entity.KeywordAmountStatEntity
import app.pennypulse.core.database.entity.MistakeSuppressionEntity
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P10 S4-C7: v2 -> v3 adds the six rule tables, empty, and keeps every existing row. Room validates the result on open. */
@RunWith(RobolectricTestRunner::class)
class Migration2To3Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-2-3.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    @Test fun migratingFromV2AddsTheEmptyRuleTablesAndKeepsTheData() {
        // A v3 file with a transaction, then rewound to v2: the six tables gone, user_version 2.
        PennyDatabase.build(context, name).apply {
            runBlocking {
                budgetPeriodDao().insert(period())
                categoryDao().insert(category("food"))
                txnDao().insert(spend("t1", "food", "p1"))
            }
            close()
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            (PennyDatabase.RULE_TABLES + PennyDatabase.REVIEW_TABLES).forEach { raw.execSQL("DROP TABLE $it") }
            downgradeTxnToV4(raw)
            raw.version = 2
        }

        val db = PennyDatabase.build(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(PennyDatabase.VERSION, sql.version)
            assertEquals(1, runBlocking { db.txnDao().count() })
            PennyDatabase.RULE_TABLES.forEach { table ->
                sql.query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(0, it.getInt(0), "$table starts empty")
                }
            }
            runBlocking {
                db.ruleDao().insertKeywordAmounts(listOf(KeywordAmountStatEntity("eggs", 4_000, 500, 3)))
                assertEquals(4_000, db.ruleDao().keywordAmounts(listOf("eggs")).single().medianMinor)
                // The pattern index is unique: a second "It's right" for the same pattern is ignored, not an error.
                db.ruleDao().insertSuppressions(listOf(MistakeSuppressionEntity("s1", "B|eggs|3", NOW), MistakeSuppressionEntity("s2", "B|eggs|3", NOW)))
                assertEquals(1, db.ruleDao().suppressionCount())
            }
            sql.query("PRAGMA foreign_key_check").use { assertTrue(!it.moveToFirst()) }
        } finally {
            db.close()
        }
    }
}
