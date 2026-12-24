package app.pennypulse.core.database

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** S-NF-7: every Room schema version is exported and committed, and every version bump has a migration. */
@RunWith(RobolectricTestRunner::class)
class MigrationHarnessTest {
    private val schemaDir =
        listOf("schemas/${PennyDatabase::class.java.name}", "core/database/schemas/${PennyDatabase::class.java.name}")
            .map(::File)
            .first { it.exists() }

    @Test fun aSchemaJsonIsCommittedForEveryVersionUpToTheCurrentOne() {
        for (v in 1..PennyDatabase.VERSION) assertTrue(File(schemaDir, "$v.json").exists(), "missing schemas/$v.json")
    }

    @Test fun thereIsOneMigrationForEveryVersionStep() {
        val steps = PennyDatabase.MIGRATIONS.map { it.startVersion to it.endVersion }.sortedBy { it.first }
        val expected = (1 until PennyDatabase.VERSION).map { it to it + 1 }
        assertEquals(expected, steps, "add Migration(n, n+1) for every bump; never edit a shipped one")
    }

    @Test fun theExportedSchemaListsEveryEntityTable() {
        val json = JSONObject(File(schemaDir, "${PennyDatabase.VERSION}.json").readText())
        val tables =
            json.getJSONObject("database").getJSONArray("entities").let { a ->
                (0 until a.length()).map { a.getJSONObject(it).getString("tableName") }
            }
        assertEquals(37, tables.size)
        assertTrue("txn" in tables && "balance_anchor" in tables && "notification_ledger" in tables && "icon_asset_keyword" in tables)
        assertTrue(PennyDatabase.RULE_TABLES.all { it in tables }, "the v3 rule tables are exported")
        assertTrue(PennyDatabase.REVIEW_TABLES.all { it in tables }, "the v4 review tables are exported")
        assertTrue(PennyDatabase.MEMORY_TABLES.all { it in tables }, "the v6 memory tables are exported")
        assertTrue(PennyDatabase.CHOICE_TABLES.all { it in tables }, "the v7 choice tables are exported")
        assertTrue(PennyDatabase.LINK_TABLES.all { it in tables }, "the v8 link table is exported")
        assertTrue(PennyDatabase.DEBT_TABLES.all { it in tables }, "the v9 debt table is exported")
        assertTrue(PennyDatabase.NOTE_TABLES.all { it in tables }, "the v10 note table is exported")
    }
}
