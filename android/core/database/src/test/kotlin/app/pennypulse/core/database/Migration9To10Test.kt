package app.pennypulse.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** v9 -> v10 adds the empty daily-note table and touches nothing else. Room validates the schema on open. */
@RunWith(RobolectricTestRunner::class)
class Migration9To10Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-9-10.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    @Test fun migratingFromV9AddsTheEmptyNoteTableAndKeepsTheData() {
        PennyDatabase.build(context, name).apply {
            runBlocking { categoryDao().insert(category("food", flex = 3)) }
            close()
        }
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            PennyDatabase.NOTE_TABLES.forEach { raw.execSQL("DROP TABLE $it") }
            raw.version = 9
        }

        val db = PennyDatabase.build(context, name)
        try {
            assertEquals(PennyDatabase.VERSION, db.openHelper.writableDatabase.version)
            runBlocking {
                assertEquals(null, db.noteDao().get("2026-12-25"))
                assertEquals("food", db.categoryDao().get("food")?.id)
            }
        } finally {
            db.close()
        }
    }
}
