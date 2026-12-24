package app.pennypulse.core.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.entity.ProfileEntity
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

/** P18 test-author: backup and restore of Debt schedules beyond the plain round trip. */
@RunWith(RobolectricTestRunner::class)
class BackupDebtGapsTest {
    private lateinit var context: Context
    private lateinit var db: PennyDatabase
    private lateinit var coordinator: BackupCoordinator
    private val drive = Drive()
    private val instant = "2026-08-11T06:30:00Z"
    private val clock = Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Kolkata"))
    private val secret = "correct horse battery staple"

    @Before fun open() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(PennyDatabase.FILE_NAME)
        db = PennyDatabase.build(context)
        coordinator = BackupCoordinator(context, db, clock, Settings(), drive) { }
        io {
            db.openHelper.writableDatabase.enableWriteAheadLogging()
            db.profileDao().insert(
                ProfileEntity(userId = LocalUser.ID, displayName = "original", monthlyIncomeMinor = 1L, createdAt = instant, updatedAt = instant),
            )
            db.categoryDao().insert(
                CategoryEntity(
                    id = "loan", userId = LocalUser.ID, name = "Loan", nameNormalized = "loan", icon = "tabler:dots", kind = "expense",
                    defaultBucket = "DEBT", flexibility = 4, createdAt = instant, updatedAt = instant,
                ),
            )
        }
    }

    @After fun close() {
        db.close()
        context.deleteDatabase(PennyDatabase.FILE_NAME)
    }

    private fun sql(statement: String) = db.openHelper.writableDatabase.execSQL(statement)

    private fun debtRows(): List<List<String?>> = db.openHelper.writableDatabase.query("SELECT * FROM debt_detail ORDER BY category_id").use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.columnNames.indices.map { if (cursor.isNull(it)) null else cursor.getString(it) }) }
    }

    @Test fun aSoftDeletedScheduleComesBackSoftDeleted_notRevivedAndNotLost() = io {
        sql("INSERT INTO debt_detail VALUES ('loan', 'emi', 420000, '2028-03', 5, NULL, NULL, NULL, '$instant', '$instant', '2026-08-10T00:00:00Z', 4)")
        val before = debtRows()
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        sql("UPDATE debt_detail SET deleted_at = NULL, emi_amount_minor = 1, version = 9")
        coordinator.restore(id, secret.toCharArray(), confirmed = true)
        assertEquals(before, debtRows())
        assertEquals("2026-08-10T00:00:00Z", debtRows().single()[10])
    }

    @Test fun restoringReplacesTheLiveSchedulesWithTheBackedUpOnes() = io {
        sql("INSERT INTO debt_detail VALUES ('loan', 'emi', 420000, '2028-03', 5, NULL, NULL, NULL, '$instant', '$instant', NULL, 1)")
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        sql("DELETE FROM debt_detail")
        sql("INSERT INTO debt_detail VALUES ('other', 'borrowed', NULL, NULL, NULL, 5000, 'Asha', NULL, '$instant', '$instant', NULL, 1)")
        coordinator.restore(id, secret.toCharArray(), confirmed = true)
        assertEquals(listOf("loan"), debtRows().map { it[0] })
    }

    /** A schema 8 backup has no debt table: restoring it leaves the schedules empty, and its Debt categories come back with flexibility 1. */
    @Test fun aVersion8Backup_restoresWithNoSchedules_andDebtFlexibilityOne() = io {
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        val decoded = SnapshotArchive.unpack(BackupCrypto.decrypt(drive.bytes.getValue(id), secret.toCharArray()), PennyDatabase.VERSION)
        val old = context.cacheDir.resolve("v8.db").apply { writeBytes(decoded.files.getValue("database.db")) }
        SQLiteDatabase.openDatabase(old.path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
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
        // Live data made after the backup: a schedule that the old backup knows nothing about.
        sql("INSERT INTO debt_detail VALUES ('loan', 'emi', 420000, '2028-03', 5, NULL, NULL, NULL, '$instant', '$instant', NULL, 1)")

        coordinator.restore(id, secret.toCharArray(), confirmed = true)

        assertTrue(debtRows().isEmpty(), "restoring a v8 backup leaves the debt table empty")
        assertEquals(1, db.categoryDao().get("loan")!!.flexibility, "the staged copy is migrated, so Debt flexibility is 1")
        old.delete()
    }

    private fun io(block: suspend () -> Unit) {
        runBlocking(Dispatchers.IO) { block() }
    }

    private inner class Settings : BackupSettings {
        override val deviceId = "fixed-test-device"
        override fun enabled() = true
        override fun hasPassphrase() = true
        override fun setEnabled(value: Boolean) = Unit
        override fun success(at: String) = Unit
        override fun failure(reason: String) = Unit
        override fun passphrase() = secret.toCharArray()
    }

    private inner class Drive : DriveTransport {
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
