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

/**
 * P17 part B: v4 -> v5 appends the time-evidence columns to `txn` and backfills `time_basis` (LLD 23 §4.1, last row): a row whose
 * `occurred_at` equals its save time on the same day is `logging`; the old made-up 12:00 and everything else is `unknown`.
 * `occurred_at` is never rewritten. Room validates the migrated table against schemas/5.json on open.
 */
@RunWith(RobolectricTestRunner::class)
class Migration4To5Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-4-5.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    @Test fun migratingFromV4BackfillsTheTimeBasisAndKeepsEveryRow() {
        PennyDatabase.build(context, name).apply {
            runBlocking {
                budgetPeriodDao().insert(period())
                categoryDao().insert(category("food"))
            }
            close()
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            downgradeTxnToV4(raw)
            // Saved on the day, at its own time: logging.
            raw.execSQL(insert("same-day", occurredAt = "2026-08-11T07:35:12Z", on = "2026-08-11", createdAt = "2026-08-11T07:35:12Z"))
            // Backdated with the old made-up noon (IST): unknown.
            raw.execSQL(insert("noon", occurredAt = "2026-08-09T06:30:00Z", on = "2026-08-09", createdAt = "2026-08-11T07:40:00Z"))
            // Edited later without a date change: occurred_at no longer equals created_at, so unknown.
            raw.execSQL(insert("other", occurredAt = "2026-08-11T05:00:00Z", on = "2026-08-11", createdAt = "2026-08-11T07:45:00Z"))
            raw.version = 4
        }

        val db = PennyDatabase.build(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(PennyDatabase.VERSION, sql.version, "v4 migrates through v5 to the current version")
            val rows = sql.query("SELECT id, time_basis, time_window_min, daypart, source_at, logging_session_id, occurred_at FROM txn ORDER BY id").use {
                buildMap { while (it.moveToNext()) put(it.getString(0), (1..6).map { c -> it.getString(c) }) }
            }
            assertEquals(listOf("unknown", null, null, null, null, "2026-08-09T06:30:00Z"), rows["noon"])
            assertEquals(listOf("unknown", null, null, null, null, "2026-08-11T05:00:00Z"), rows["other"])
            assertEquals(listOf("logging", null, null, null, null, "2026-08-11T07:35:12Z"), rows["same-day"])
            sql.query("PRAGMA foreign_key_check").use { assertTrue(!it.moveToFirst()) }
        } finally {
            db.close()
        }
    }

    @Test fun aFreshV5TableHasTheSameColumnOrderAsAMigratedOneSoRestoreCanCopyWithSelectStar() {
        val fresh = PennyDatabase.build(context, name).let { db ->
            db.openHelper.writableDatabase.query("PRAGMA table_info(txn)").use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
                .also { db.close() }
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            downgradeTxnToV4(raw)
            raw.version = 4
        }
        val migrated = PennyDatabase.build(context, name).let { db ->
            db.openHelper.writableDatabase.query("PRAGMA table_info(txn)").use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
                .also { db.close() }
        }
        assertEquals(fresh, migrated)
        assertEquals(listOf("time_basis", "time_window_min", "daypart", "source_at", "logging_session_id"), fresh.takeLast(5))
    }

    private fun insert(id: String, occurredAt: String, on: String, createdAt: String) =
        "INSERT INTO txn (id, user_id, category_id, budget_period_id, amount_minor, direction, bucket, occurred_at, occurred_on_local, " +
            "created_at, created_on_local, updated_at) VALUES ('$id', '$UID', 'food', 'p1', 18000, 'out', 'WANTS', '$occurredAt', '$on', " +
            "'$createdAt', '2026-08-11', '$createdAt')"
}
