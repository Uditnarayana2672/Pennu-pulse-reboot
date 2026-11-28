package app.pennypulse.core.database.chat

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P16b part G: chat.db v1 -> v2. The v1 file is made from the committed schemas/1.json; Room validates the result on open. */
@RunWith(RobolectricTestRunner::class)
class ChatMigration1To2Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "chat-migration-1-2.db"
    private val schemas =
        listOf("schemas/${ChatDatabase::class.java.name}", "core/database/schemas/${ChatDatabase::class.java.name}")
            .map(::File)
            .first { it.exists() }

    @After fun delete() {
        context.deleteDatabase(name)
    }

    private fun createV1(raw: SQLiteDatabase) {
        val database = JSONObject(File(schemas, "1.json").readText()).getJSONObject("database")
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            raw.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.getJSONArray("indices")
            for (j in 0 until indices.length()) raw.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
        }
        val setup = database.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) raw.execSQL(setup.getString(i))
        raw.version = 1
    }

    @Test fun oldChatsKeepTheirMessagesAreMarkedEndedAndAreNeverReflected() {
        context.getDatabasePath(name).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { raw ->
            createV1(raw)
            raw.execSQL("INSERT INTO chat_conversation VALUES ('c1', '2026-08-01T10:00:00Z', '2026-08-01T10:05:00Z')")
            raw.execSQL("INSERT INTO chat_conversation VALUES ('empty', '2026-08-02T10:00:00Z', '2026-08-02T10:00:00Z')")
            for (id in listOf("m1", "m2")) {
                raw.execSQL(
                    "INSERT INTO chat_message (id, conversation_id, role, text, created_at) " +
                        "VALUES ('$id', 'c1', 'USER', 'hello', '2026-08-01T10:05:00Z')",
                )
            }
        }

        val db = ChatDatabase.build(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            assertEquals(ChatDatabase.VERSION, sql.version)
            sql.query(
                "SELECT id, title, title_source, message_count, ended_at, reflected_at, summary_masked, summary_upto_message_id, summary_values " +
                    "FROM chat_conversation",
            ).use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(
                    listOf("c1", null, "auto", "2", "2026-08-01T10:05:00Z", "2026-08-01T10:05:00Z", null, null, null),
                    (0 until row.columnCount).map { row.getString(it) },
                )
                assertTrue(!row.moveToNext(), "the empty v1 row is gone")
            }
            sql.query("SELECT COUNT(*) FROM chat_message").use {
                it.moveToFirst()
                assertEquals(2, it.getInt(0))
            }
        } finally {
            db.close()
        }
    }

    @Test fun aSchemaJsonIsCommittedForEveryChatVersion() {
        for (v in 1..ChatDatabase.VERSION) assertTrue(File(schemas, "$v.json").exists(), "missing chat schemas/$v.json")
    }
}
