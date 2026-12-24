package app.pennypulse.core.data.export

import android.content.Context
import android.database.Cursor
import app.pennypulse.core.data.adapterEdge
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.schema.PortedSchema
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.settings.ExportFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Complete, consistent exports with deployed column names, exact integers and soft-deleted history. */
class DataExporter @Inject constructor(private val db: PennyDatabase, @ApplicationContext private val context: Context) :
    app.pennypulse.domain.port.DataExporter {
    override suspend fun export(format: ExportFormat): PennyResult<File> =
        adapterEdge { if (format == ExportFormat.CSV) exportCsv() else exportJson() }

    suspend fun exportJson(): File = withContext(Dispatchers.IO) {
        val root = db.serializedTransaction {
            JSONObject().put("schema_version", 1).put("database_schema_version", PennyDatabase.VERSION).put(
                "tables",
                JSONObject().also { tables ->
                    TABLES.forEach { table ->
                        db.openHelper.writableDatabase.query("SELECT * FROM \"$table\"").use { cursor ->
                            val rows = JSONArray()
                            while (cursor.moveToNext()) {
                                rows.put(JSONObject().also { row -> cursor.columnNames.forEachIndexed { i, column -> row.put(column, cursor.value(i)) } })
                            }
                            tables.put(table, rows)
                        }
                    }
                },
            )
        }
        exportFile("penny-pulse.json").also { it.writeText(root.toString(2)) }
    }

    suspend fun exportCsv(): File = withContext(Dispatchers.IO) {
        val file = exportFile("penny-pulse-csv.zip")
        db.serializedTransaction {
            ZipOutputStream(file.outputStream()).use { zip ->
                TABLES.forEach { table ->
                    zip.putNextEntry(ZipEntry("$table.csv"))
                    db.openHelper.writableDatabase.query("SELECT * FROM \"$table\"").use { cursor ->
                        fun line(values: List<String>) {
                            zip.write((values.joinToString(",") { csv(it) } + "\r\n").toByteArray(Charsets.UTF_8))
                        }
                        line(cursor.columnNames.toList())
                        while (cursor.moveToNext()) line(cursor.columnNames.indices.map { i -> if (cursor.isNull(i)) "" else cursor.getString(i) })
                    }
                    zip.closeEntry()
                }
            }
        }
        file
    }

    /** Exports hold every financial row in plaintext, so each new export removes the previous ones first. */
    private fun exportFile(name: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        return dir.resolve(name)
    }

    /** Spreadsheet apps execute cells that start with = + - @ (or tab/CR); a leading apostrophe makes them inert text. */
    private fun csv(value: String): String {
        val safe = if (value.firstOrNull() in FORMULA_TRIGGERS && !value.isNumeric()) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    private fun String.isNumeric() = toLongOrNull() != null || toDoubleOrNull() != null
    private companion object {
        /** The money tables, what Penny has learned about the user and their spending choices: all their data (P16b Phase 0 Q5-j). */
        val TABLES: List<String> =
            PortedSchema.tableNames + PennyDatabase.MEMORY_TABLES + PennyDatabase.CHOICE_TABLES + PennyDatabase.LINK_TABLES + PennyDatabase.DEBT_TABLES +
                PennyDatabase.NOTE_TABLES
        val FORMULA_TRIGGERS = setOf('=', '+', '-', '@', '\t', '\r')
    }
    private fun Cursor.value(index: Int): Any = when (getType(index)) {
        Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
        Cursor.FIELD_TYPE_INTEGER -> getLong(index)
        Cursor.FIELD_TYPE_BLOB -> android.util.Base64.encodeToString(getBlob(index), android.util.Base64.NO_WRAP)
        else -> getString(index)
    }
}
