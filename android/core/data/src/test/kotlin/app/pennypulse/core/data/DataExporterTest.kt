package app.pennypulse.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.export.DataExporter
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.schema.PortedSchema
import java.util.zip.ZipFile
import kotlin.test.*
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DataExporterTest {
    private lateinit var db: PennyDatabase
    private lateinit var exporter: DataExporter
    private val exported =
        PortedSchema.tableNames + PennyDatabase.MEMORY_TABLES + PennyDatabase.CHOICE_TABLES + PennyDatabase.LINK_TABLES + PennyDatabase.DEBT_TABLES +
            PennyDatabase.NOTE_TABLES
    private val text = "नमस्ते ₹, \"quoted\"\r\nsecond line"

    @Before fun open() {
        db = newDb()
        onboard(db)
        exporter = DataExporter(db, ApplicationProvider.getApplicationContext<Context>())
        runUnit {
            val profile = db.profileDao().get()!!
            db.profileDao().update(profile.copy(displayName = text, monthlyIncomeMinor = 2_625_001L))
            val category = db.categoryDao().allLive().first()
            db.categoryDao().update(category.copy(deletedAt = "2026-08-11T06:30:00Z"))
        }
    }

    @After fun close() {
        db.close()
    }

    @Test fun jsonExport_hasVersionOneEveryTableEveryColumnAndExactPaiseIncludingDeletedHistory() = runUnit {
        val root = JSONObject(exporter.exportJson().readText())
        assertEquals(1, root.getInt("schema_version"))
        val tables = root.getJSONObject("tables")
        assertEquals(exported.toSet(), tables.keys().asSequence().toSet())
        for (table in exported) {
            val rows = tables.getJSONArray(table)
            db.openHelper.writableDatabase.query("SELECT * FROM \"$table\"").use { cursor ->
                assertEquals(cursor.count, rows.length(), table)
                for (i in 0 until rows.length()) assertEquals(cursor.columnNames.toSet(), rows.getJSONObject(i).keys().asSequence().toSet(), table)
            }
        }
        val profile = tables.getJSONArray("profile").getJSONObject(0)
        assertEquals(2_625_001L, profile.getLong("monthly_income_minor"))
        assertTrue(profile.get("monthly_income_minor") is Number)
        assertEquals(text, profile.getString("display_name"))
        assertTrue(profile.isNull("quiet_hours_start_local"))
        assertTrue((0 until tables.getJSONArray("category").length()).any { !tables.getJSONArray("category").getJSONObject(it).isNull("deleted_at") })
    }

    @Test fun csvZip_hasOneUtf8FilePerTableAndLosslessQuotedUnicodeAndPaise() = runUnit {
        ZipFile(exporter.exportCsv()).use { zip ->
            val entries = zip.entries().asSequence().toList()
            assertEquals(exported.map { "$it.csv" }.toSet(), entries.map { it.name }.toSet())
            assertEquals(exported.size, entries.size)
            for (table in exported) {
                val rows = parseCsv(zip.getInputStream(zip.getEntry("$table.csv")).bufferedReader(Charsets.UTF_8).readText())
                db.openHelper.writableDatabase.query("SELECT * FROM \"$table\"").use { cursor ->
                    assertEquals(cursor.columnNames.toList(), rows.first(), table)
                    val expected = mutableListOf<List<String>>()
                    while (cursor.moveToNext()) expected += cursor.columnNames.indices.map { if (cursor.isNull(it)) "" else cursor.getString(it) }
                    assertEquals(expected, rows.drop(1), table)
                }
                if (table == "profile") {
                    assertEquals(text, rows[1][rows[0].indexOf("display_name")])
                    assertEquals("2625001", rows[1][rows[0].indexOf("monthly_income_minor")])
                }
            }
        }
    }

    // Independent CSV reader: embedded CR/LF and doubled quotes must survive export.
    private fun parseCsv(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < csv.length) {
            val c = csv[i]
            when {
                c == '"' && quoted && i + 1 < csv.length && csv[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> {
                    row.add(field.toString())
                    field.setLength(0)
                }
                c == '\r' && !quoted -> {
                    row.add(field.toString())
                    rows.add(row)
                    row = mutableListOf()
                    field.setLength(0)
                    if (i + 1 < csv.length &&
                        csv[i + 1] == '\n'
                    ) {
                        i++
                    }
                }
                else -> field.append(c)
            }
            i++
        }
        assertFalse(quoted)
        return rows
    }
}
