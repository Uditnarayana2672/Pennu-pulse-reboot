package app.pennypulse.core.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.core.database.schema.PortedSchema
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P18 QA: a live and a soft-deleted debt schedule survive backup and restore; older backups restore with the debt table empty. */
@RunWith(RobolectricTestRunner::class)
class DebtBackupQaTest {
    private lateinit var context: Context
    private lateinit var db: PennyDatabase
    private lateinit var coordinator: BackupCoordinator
    private lateinit var drive: FakeDrive
    private val instant = "2026-08-11T06:30:00Z"
    private val clock = Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Kolkata"))
    private val secret = "correct horse battery staple"

    @Before fun open() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(PennyDatabase.FILE_NAME)
        db = PennyDatabase.build(context)
        drive = FakeDrive()
        coordinator = BackupCoordinator(context, db, clock, FakeSettings(), drive) { }
        io {
            db.openHelper.writableDatabase.enableWriteAheadLogging()
            db.profileDao().insert(
                ProfileEntity(userId = LocalUser.ID, displayName = "original", monthlyIncomeMinor = 2_625_001L, createdAt = instant, updatedAt = instant),
            )
        }
    }

    @After fun close() {
        db.close()
        context.deleteDatabase(PennyDatabase.FILE_NAME)
    }

    private fun sql(statement: String) = db.openHelper.writableDatabase.execSQL(statement)

    private fun debtRows(): List<List<String?>> = db.openHelper.writableDatabase.query("SELECT * FROM debt_detail ORDER BY category_id").use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).map { if (c.isNull(it)) null else c.getString(it) }) }
    }

    private fun seed() {
        sql("INSERT INTO debt_detail VALUES ('live', 'emi', 420000, '2028-03', 5, NULL, NULL, NULL, '$instant', '$instant', NULL, 1)")
        sql("INSERT INTO debt_detail VALUES ('gone', 'borrowed', NULL, NULL, NULL, 2000000, 'Asha', '2026-08-20', '$instant', '$instant', '$instant', 2)")
    }

    @Test fun aLiveAndASoftDeletedScheduleComeBackExactlyAsBackedUp() = io {
        seed()
        val before = debtRows()
        assertEquals(2, before.size)
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        val decoded = SnapshotArchive.unpack(BackupCrypto.decrypt(drive.download(id), secret.toCharArray()), PennyDatabase.VERSION)
        assertEquals(2L, decoded.manifest.rowCounts["debt_detail"])
        sql("UPDATE debt_detail SET emi_amount_minor = 1, deleted_at = NULL")
        sql("DELETE FROM debt_detail WHERE category_id = 'gone'")
        sql("INSERT INTO debt_detail VALUES ('later', 'one_time', NULL, NULL, NULL, 5, NULL, '2026-09-01', '$instant', '$instant', NULL, 1)")
        coordinator.restore(id, secret.toCharArray(), confirmed = true)
        assertEquals(before, debtRows())
        assertEquals(instant, debtRows().single { it[0] == "gone" }[10], "still soft-deleted")
        db.profileDao().update(db.profileDao().get()!!.copy(displayName = "usable"))
        assertEquals("usable", db.profileDao().get()!!.displayName)
    }

    @Test fun theGoldenV1BackupRestoresWithAnEmptyDebtTableAndTheAppStaysUsable() = io {
        seed()
        val golden = checkNotNull(javaClass.classLoader.getResourceAsStream("fixtures/backup-v1.ppb")).use { it.readBytes() }
        drive.bytes["golden"] = golden
        drive.files["golden"] = RemoteSnapshot("golden", "PennyPulse-golden.ppb", golden.size.toLong(), instant, emptyMap())
        coordinator.restore("golden", secret.toCharArray(), confirmed = true)
        assertTrue(debtRows().isEmpty())
        assertUsable()
    }

    @Test fun aSchemaEightBackupRestoresWithAnEmptyDebtTableAndTheAppStaysUsable() = io {
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        val decoded = SnapshotArchive.unpack(BackupCrypto.decrypt(drive.download(id), secret.toCharArray()), PennyDatabase.VERSION)
        val old = context.cacheDir.resolve("v8.db").apply { writeBytes(decoded.files.getValue("database.db")) }
        android.database.sqlite.SQLiteDatabase.openDatabase(old.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use { raw ->
            (PennyDatabase.DEBT_TABLES + PennyDatabase.NOTE_TABLES).forEach { raw.execSQL("DROP TABLE $it") }
            raw.version = 8
            raw.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        }
        val bytes = old.readBytes()
        val manifest = decoded.manifest.copy(
            schemaVersion = 8,
            rowCounts = decoded.manifest.rowCounts - (PennyDatabase.DEBT_TABLES + PennyDatabase.NOTE_TABLES).toSet(),
            databaseHash = SnapshotArchive.hash(bytes),
        )
        drive.bytes[id] = BackupCrypto.encrypt(SnapshotArchive.pack(manifest, mapOf("database.db" to bytes)), secret.toCharArray())
        seed()
        db.profileDao().update(db.profileDao().get()!!.copy(displayName = "changed"))
        coordinator.restore(id, secret.toCharArray(), confirmed = true)
        assertEquals("original", db.profileDao().get()!!.displayName)
        assertTrue(debtRows().isEmpty(), "the debt table exists and is empty")
        assertUsable()
        old.delete()
    }

    private fun assertUsable() {
        sql("INSERT INTO debt_detail VALUES ('new', 'emi', 100, '2027-01', NULL, NULL, NULL, NULL, '$instant', '$instant', NULL, 1)")
        assertEquals(1, debtRows().size)
        assertTrue(PortedSchema.tableNames.isNotEmpty())
    }

    private fun io(block: suspend () -> Unit) {
        runBlocking(Dispatchers.IO) { block() }
    }

    private inner class FakeSettings : BackupSettings {
        override val deviceId = "fixed-test-device"
        override fun enabled() = true
        override fun hasPassphrase() = true
        override fun setEnabled(value: Boolean) = Unit
        override fun success(at: String) = Unit
        override fun failure(reason: String) = Unit
        override fun passphrase() = secret.toCharArray()
    }

    private inner class FakeDrive : DriveTransport {
        val bytes = linkedMapOf<String, ByteArray>()
        val files = linkedMapOf<String, RemoteSnapshot>()
        override suspend fun list() = files.values.toList()
        override suspend fun uploadTemp(bytes: ByteArray, properties: Map<String, String>): RemoteSnapshot {
            val id = "remote-${files.size + 1}"
            return RemoteSnapshot(id, "PennyPulse-temp-$id", bytes.size.toLong(), instant, properties).also {
                files[id] = it
                this.bytes[id] = bytes.copyOf()
            }
        }
        override suspend fun verify(remote: RemoteSnapshot, bytes: ByteArray) = this.bytes.getValue(remote.id).contentEquals(bytes)
        override suspend fun rename(id: String, name: String) {
            files[id] = files.getValue(id).copy(name = name)
        }
        override suspend fun delete(id: String) {
            files.remove(id)
            bytes.remove(id)
        }
        override suspend fun download(id: String) = bytes.getValue(id).copyOf()
    }
}
