package app.pennypulse.core.backup

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SnapshotArchiveTest {
    private val database = "SQLite fixture नमस्ते".toByteArray()
    private fun manifest(schema: Int = 1, counts: Map<String, Long> = mapOf("profile" to 1L)) =
        SnapshotManifest("1.0", schema, counts, "device", "2026-08-11T06:30:00Z", SnapshotArchive.hash(database))

    @Test fun packingDatabaseAndSidecars_preservesManifestAndEveryByte() {
        val files = mapOf("database.db" to database, "database.db-wal" to byteArrayOf(1, 2), "database.db-shm" to byteArrayOf(3))
        val decoded = SnapshotArchive.unpack(SnapshotArchive.pack(manifest(), files), 1)
        assertEquals(manifest(), decoded.manifest)
        assertEquals(files.keys, decoded.files.keys)
        files.forEach { (name, bytes) -> assertContentEquals(bytes, decoded.files.getValue(name)) }
    }

    @Test fun newerSchema_isRefusedWithUpdateGuidance() {
        val failure = assertFailsWith<IllegalArgumentException> {
            SnapshotArchive.unpack(SnapshotArchive.pack(manifest(2), mapOf("database.db" to database)), 1)
        }
        assertTrue(failure.message!!.contains("newer"))
    }

    @Test fun changedDatabaseBytes_areRefusedByManifestHash() {
        assertFailsWith<IllegalArgumentException> {
            SnapshotArchive.unpack(SnapshotArchive.pack(manifest(), mapOf("database.db" to database + 0)), 1)
        }
    }

    @Test fun negativeRowCounts_areRefused() {
        assertFailsWith<IllegalArgumentException> {
            SnapshotArchive.unpack(SnapshotArchive.pack(manifest(counts = mapOf("profile" to -1L)), mapOf("database.db" to database)), 1)
        }
    }

    @Test fun traversalAbsolutePathsAndUnknownEntries_areRefused() {
        for (name in listOf("../database.db", "/database.db", "nested/database.db", "extra.txt")) {
            assertFailsWith<IllegalArgumentException> { SnapshotArchive.unpack(zip(name to database), 1) }
        }
    }

    @Test fun duplicateDatabaseEntries_areRefused() {
        // ZIP writers refuse duplicates; rename an equal-length entry in both local and central headers.
        val bytes = zip("database.db" to database, "databasE.db" to database)
        val from = "databasE.db".toByteArray()
        val to = "database.db".toByteArray()
        for (i in 0..bytes.size - from.size) {
            if (from.indices.all { bytes[i + it] == from[it] }) to.copyInto(bytes, i)
        }
        assertFailsWith<IllegalArgumentException> { SnapshotArchive.unpack(bytes, 1) }
    }

    @Test fun missingManifestOrDatabase_isRefused() {
        assertFailsWith<IllegalArgumentException> { SnapshotArchive.unpack(zip("database.db" to database), 1) }
        assertFailsWith<IllegalArgumentException> { SnapshotArchive.unpack(zip("manifest.json" to manifest().json().toByteArray()), 1) }
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }.toByteArray()
}
