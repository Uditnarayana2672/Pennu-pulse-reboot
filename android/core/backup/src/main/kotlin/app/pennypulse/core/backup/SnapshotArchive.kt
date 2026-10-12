package app.pennypulse.core.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONObject

data class SnapshotManifest(
    val appVersion: String,
    val schemaVersion: Int,
    val rowCounts: Map<String, Long>,
    val deviceId: String,
    val createdAt: String,
    val databaseHash: String,
) {
    fun json(): String = JSONObject().put("app_version", appVersion).put("schema_version", schemaVersion)
        .put("row_counts", JSONObject(rowCounts)).put("device_id", deviceId).put("created_at", createdAt).put("database_sha256", databaseHash).toString()

    companion object {
        fun parse(text: String): SnapshotManifest {
            val o = JSONObject(text)
            val counts = o.getJSONObject("row_counts")
            return SnapshotManifest(
                o.getString("app_version"),
                o.getInt("schema_version"),
                counts.keys().asSequence().associateWith { counts.getLong(it) },
                o.getString("device_id"),
                o.getString("created_at"),
                o.getString("database_sha256"),
            )
        }
    }
}

data class DecodedSnapshot(val manifest: SnapshotManifest, val files: Map<String, ByteArray>)

object SnapshotArchive {
    const val MAX_BYTES = 64 * 1024 * 1024
    private val allowed = setOf("manifest.json", "database.db", "database.db-wal", "database.db-shm")
    fun hash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun pack(manifest: SnapshotManifest, files: Map<String, ByteArray>): ByteArray {
        require(files.containsKey("database.db"))
        require(files.keys.all { it in allowed && it != "manifest.json" })
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            (mapOf("manifest.json" to manifest.json().toByteArray(Charsets.UTF_8)) + files).forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    fun unpack(bytes: ByteArray, supportedSchema: Int): DecodedSnapshot {
        val files = linkedMapOf<String, ByteArray>()
        var total = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(entry.name in allowed && entry.name !in files) { "Invalid snapshot entry" }
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = zip.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_BYTES) { "Snapshot is too large" }
                    out.write(buffer, 0, n)
                }
                files[entry.name] = out.toByteArray()
            }
        }
        val manifest = SnapshotManifest.parse(requireNotNull(files.remove("manifest.json")) { "Missing manifest" }.toString(Charsets.UTF_8))
        require(manifest.schemaVersion in 1..supportedSchema) { "This backup needs a newer version of Penny Pulse" }
        require(hash(requireNotNull(files["database.db"]) { "Missing database" }) == manifest.databaseHash) { "Corrupted snapshot" }
        require(manifest.rowCounts.values.all { it >= 0 })
        return DecodedSnapshot(manifest, files)
    }
}
