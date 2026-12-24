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
import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupCoordinatorTest {
    private lateinit var context: Context
    private lateinit var db: PennyDatabase
    private lateinit var coordinator: BackupCoordinator
    private var rebuilds = 0
    private lateinit var drive: FakeDrive
    private lateinit var settings: FakeSettings
    private val instant = "2026-08-11T06:30:00Z"
    private val clock = Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Kolkata"))
    private val secret = "correct horse battery staple"

    @Before fun open() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(PennyDatabase.FILE_NAME)
        db = PennyDatabase.build(context)
        drive = FakeDrive()
        settings = FakeSettings()
        coordinator = BackupCoordinator(context, db, clock, settings, drive) { rebuilds++ }
        io {
            val sql = db.openHelper.writableDatabase
            sql.enableWriteAheadLogging()
            assertTrue(sql.isWriteAheadLoggingEnabled)
            db.profileDao().insert(
                ProfileEntity(
                    userId = LocalUser.ID,
                    displayName = "नमस्ते ₹ original",
                    monthlyIncomeMinor = 2_625_001L,
                    createdAt = instant,
                    updatedAt = instant,
                ),
            )
        }
    }

    /** Every table a backup gained after the ported schema: memory (6), choices (7), links (8), debt (9). */
    private val addedTables =
        PennyDatabase.MEMORY_TABLES + PennyDatabase.CHOICE_TABLES + PennyDatabase.LINK_TABLES + PennyDatabase.DEBT_TABLES + PennyDatabase.NOTE_TABLES

    @After fun close() {
        db.close()
        context.deleteDatabase(PennyDatabase.FILE_NAME)
    }

    @Test fun fileDatabaseBackupThenMutationThenRestore_roundTripsEveryTableAndKeepsLiveRoomUsable() = io {
        val before = rows()
        coordinator.backUpNow()
        val snapshot = coordinator.listSnapshots().single()
        assertEquals(instant, settings.lastSuccess)
        val decoded = SnapshotArchive.unpack(BackupCrypto.decrypt(drive.download(snapshot.id), secret.toCharArray()), PennyDatabase.VERSION)
        assertEquals(
            (PortedSchema.tableNames + addedTables).toSet(),
            decoded.manifest.rowCounts.keys,
        )
        assertEquals(settings.deviceId, decoded.manifest.deviceId)
        assertEquals(instant, decoded.manifest.createdAt)
        val profile = db.profileDao().get()!!
        db.profileDao().update(profile.copy(displayName = "changed", monthlyIncomeMinor = 1L))
        assertFalse(before == rows())
        coordinator.restore(snapshot.id, secret.toCharArray(), confirmed = true)
        assertEquals(before, rows())
        assertEquals(1, rebuilds, "the rule stats are rebuilt from the restored txn")
        val restored = db.profileDao().get()!!
        assertEquals(2_625_001L, restored.monthlyIncomeMinor)
        db.profileDao().update(restored.copy(displayName = "usable after restore"))
        assertEquals("usable after restore", db.profileDao().get()!!.displayName)
    }

    /** P9 A1: this fixture was written by the v1 code on 2026-11-17. Never delete or change it. */
    @Test fun goldenV1Backup_alwaysRestores() = io {
        val golden = checkNotNull(javaClass.classLoader.getResourceAsStream("fixtures/backup-v1.ppb")) { "golden fixture missing" }.use { it.readBytes() }
        assertEquals(0x50504231, java.nio.ByteBuffer.wrap(golden).int)
        drive.bytes["golden"] = golden
        drive.files["golden"] = RemoteSnapshot("golden", "PennyPulse-golden.ppb", golden.size.toLong(), instant, emptyMap())
        val profile = db.profileDao().get()!!
        db.profileDao().update(profile.copy(displayName = "changed", monthlyIncomeMinor = 1L))
        coordinator.restore("golden", secret.toCharArray(), confirmed = true)
        val restored = db.profileDao().get()!!
        assertEquals("नमस्ते ₹ original", restored.displayName)
        assertEquals(2_625_001L, restored.monthlyIncomeMinor)
        // P17 part B: a pre-v5 backup restores through MIGRATION_4_5, every row with a time basis the backfill decided.
        db.openHelper.readableDatabase.query("SELECT DISTINCT time_basis FROM txn").use { c ->
            val bases = buildSet { while (c.moveToNext()) add(c.getString(0)) }
            assertTrue(bases.all { it == "logging" || it == "unknown" }, "$bases")
        }
    }

    /** P16b part I: memory and the advice log travel with the backup; learned words still don't (Phase 0 Q5-i). */
    @Test fun memoryAndTheAdviceLogRoundTripThroughABackup() = io {
        remember("m1", "{P1} is a friend")
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO penny_advice VALUES ('a1', 'Food limit {A.1}', '{}', 'plan_budget', 'proposal', '2026-08-11', 'p1', 'food', " +
                "NULL, NULL, '$instant')",
        )
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO spend_preference VALUES ('s1', 'category', 'food', '4', 'usual', 'chat', '$instant', '$instant', NULL)",
        )
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        db.openHelper.writableDatabase.execSQL("UPDATE spend_preference SET value = 'protect'")
        db.memoryDao().delete("m1")
        db.memoryDao().clearAdvice()
        remember("m2", "said after the backup")
        coordinator.restore(id, secret.toCharArray(), confirmed = true)
        assertEquals(listOf("m1" to "{P1} is a friend"), db.memoryDao().all().map { it.id to it.textMasked })
        assertEquals(listOf("a1"), db.memoryDao().advice().map { it.id })
        db.openHelper.writableDatabase.query("SELECT value FROM spend_preference").use {
            assertTrue(it.moveToFirst())
            assertEquals("4", it.getString(0), "a spending choice comes back as it was backed up")
        }
    }

    /** P18: a Debt schedule travels with the backup and comes back as it was, including its soft-deleted state. */
    @Test fun aDebtScheduleRoundTripsThroughABackup() = io {
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO debt_detail VALUES ('loan', 'emi', 420000, '2028-03', 5, NULL, 'HDFC', NULL, '$instant', '$instant', NULL, 1)",
        )
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        db.openHelper.writableDatabase.execSQL("UPDATE debt_detail SET emi_amount_minor = 1")
        coordinator.restore(id, secret.toCharArray(), confirmed = true)
        db.openHelper.writableDatabase.query("SELECT emi_amount_minor, last_due_month, due_day, counterparty_name FROM debt_detail").use {
            assertTrue(it.moveToFirst())
            assertEquals(420_000L, it.getLong(0))
            assertEquals("2028-03", it.getString(1))
            assertEquals(5, it.getInt(2))
            assertEquals("HDFC", it.getString(3))
        }
    }

    /** A backup from before memory was backed up (schema 5) restores, and memory ends up empty like the rest of that day's data. */
    @Test fun aVersion5Backup_restoresAndLeavesMemoryEmpty() = io {
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        val decoded = SnapshotArchive.unpack(BackupCrypto.decrypt(drive.download(id), secret.toCharArray()), PennyDatabase.VERSION)
        val old = context.cacheDir.resolve("v5.db").apply { writeBytes(decoded.files.getValue("database.db")) }
        android.database.sqlite.SQLiteDatabase.openDatabase(old.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use { raw ->
            addedTables.forEach { raw.execSQL("DROP TABLE $it") }
            raw.version = 5
            raw.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        }
        val bytes = old.readBytes()
        val manifest = decoded.manifest.copy(
            schemaVersion = 5,
            rowCounts = decoded.manifest.rowCounts - addedTables.toSet(),
            databaseHash = SnapshotArchive.hash(bytes),
        )
        drive.bytes[id] = BackupCrypto.encrypt(SnapshotArchive.pack(manifest, mapOf("database.db" to bytes)), secret.toCharArray())
        remember("m2", "said after the backup")
        db.profileDao().update(db.profileDao().get()!!.copy(displayName = "changed"))

        coordinator.restore(id, secret.toCharArray(), confirmed = true)

        assertEquals("नमस्ते ₹ original", db.profileDao().get()!!.displayName)
        assertTrue(db.memoryDao().all().isEmpty())
        old.delete()
    }

    private fun remember(id: String, text: String) = db.openHelper.writableDatabase.execSQL(
        "INSERT INTO penny_memory VALUES ('$id', 'person', '$id', '$text', '{}', 'active', 'msg', 0, 1, '$instant', NULL, NULL)",
    )

    @Test fun unknownBackupMagic_failsWithTheFormatKey() {
        val encrypted = BackupCrypto.encrypt(ByteArray(32), secret.toCharArray())
        val future = encrypted.copyOf().also { it[0] = 'X'.code.toByte() }
        val error = assertFailsWith<UnknownBackupFormatException> { BackupCrypto.decrypt(future, secret.toCharArray()) }
        assertEquals("backup_format_unknown", error.message)
    }

    @Test fun corruptedCiphertext_refusesRestoreAndLeavesEveryLocalTableUntouched() = io {
        coordinator.backUpNow()
        val snapshot = coordinator.listSnapshots().single()
        drive.bytes[snapshot.id] = drive.bytes.getValue(snapshot.id).copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        val before = rows()
        assertFailsWith<java.security.GeneralSecurityException> { coordinator.restore(snapshot.id, secret.toCharArray(), true) }
        assertEquals(before, rows())
    }

    @Test fun wrongPassphraseOrUnconfirmedRestore_leavesEveryLocalTableUntouched() = io {
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        val before = rows()
        assertFailsWith<java.security.GeneralSecurityException> { coordinator.restore(id, "wrong long passphrase".toCharArray(), true) }
        assertFailsWith<IllegalArgumentException> { coordinator.restore(id, secret.toCharArray(), false) }
        assertEquals(before, rows())
    }

    @Test fun authenticatedArchiveWithWrongRowCount_isRefusedBeforeReplacingLocalData() = io {
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        rewrite(id) { decoded -> decoded.manifest.copy(rowCounts = decoded.manifest.rowCounts + ("profile" to 2L)) }
        val before = rows()
        val error = assertFailsWith<IllegalArgumentException> { coordinator.restore(id, secret.toCharArray(), true) }
        assertTrue(error.message!!.contains("row count"))
        assertEquals(before, rows())
    }

    @Test fun newerSchemaBackup_isRefusedAndLocalDataSurvives() = io {
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        rewrite(id) { it.manifest.copy(schemaVersion = PennyDatabase.VERSION + 1) }
        val before = rows()
        assertFailsWith<IllegalArgumentException> { coordinator.restore(id, secret.toCharArray(), true) }
        assertEquals(before, rows())
    }

    @Test fun corruptedDatabaseWithAuthenticEnvelopeAndStaleHash_isRefusedWithoutLocalWrites() = io {
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        val decoded = SnapshotArchive.unpack(BackupCrypto.decrypt(drive.download(id), secret.toCharArray()), PennyDatabase.VERSION)
        val files = decoded.files.toMutableMap()
        files["database.db"] = files.getValue("database.db").copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        drive.bytes[id] = BackupCrypto.encrypt(SnapshotArchive.pack(decoded.manifest, files), secret.toCharArray())
        val before = rows()
        assertFailsWith<IllegalArgumentException> { coordinator.restore(id, secret.toCharArray(), true) }
        assertEquals(before, rows())
    }

    @Test fun invalidSqliteFileWithMatchingHash_isRefusedAndLeavesLocalDatabaseUntouched() = io {
        coordinator.backUpNow()
        val id = coordinator.listSnapshots().single().id
        val decoded = SnapshotArchive.unpack(BackupCrypto.decrypt(drive.download(id), secret.toCharArray()), PennyDatabase.VERSION)
        val damaged = "not a SQLite database".toByteArray()
        val manifest = decoded.manifest.copy(databaseHash = SnapshotArchive.hash(damaged))
        drive.bytes[id] = BackupCrypto.encrypt(SnapshotArchive.pack(manifest, mapOf("database.db" to damaged)), secret.toCharArray())
        val before = rows()
        assertFailsWith<Exception> { coordinator.restore(id, secret.toCharArray(), true) }
        assertEquals(before, rows())
    }

    @Test fun failedUploadVerification_deletesTempAndDoesNotRecordSuccess() = io {
        drive.verificationSucceeds = false
        val before = rows()
        assertFailsWith<IllegalStateException> { coordinator.backUpNow() }
        assertTrue(drive.files.isEmpty())
        assertTrue(drive.deleted.isNotEmpty())
        assertNull(settings.lastSuccess)
        assertNotNull(settings.lastFailure)
        assertEquals(before, rows())
    }

    private suspend fun rewrite(id: String, transform: (DecodedSnapshot) -> SnapshotManifest) {
        val decoded = SnapshotArchive.unpack(BackupCrypto.decrypt(drive.download(id), secret.toCharArray()), PennyDatabase.VERSION)
        drive.bytes[id] = BackupCrypto.encrypt(SnapshotArchive.pack(transform(decoded), decoded.files), secret.toCharArray())
    }

    private fun rows(): Map<String, List<List<String?>>> = PortedSchema.tableNames.associateWith { table ->
        db.openHelper.writableDatabase.query("SELECT * FROM \"$table\" ORDER BY rowid").use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.columnNames.indices.map { if (cursor.isNull(it)) null else cursor.getString(it) }) }
        }
    }

    private fun io(block: suspend () -> Unit) {
        runBlocking(Dispatchers.IO) { block() }
    }

    private inner class FakeSettings : BackupSettings {
        override val deviceId = "fixed-test-device"
        var lastSuccess: String? = null
        var lastFailure: String? = null
        private var active = true
        override fun enabled() = active
        override fun hasPassphrase() = true
        override fun setEnabled(value: Boolean) {
            active = value
        }
        override fun success(at: String) {
            lastSuccess = at
        }
        override fun failure(reason: String) {
            lastFailure = reason
        }
        override fun passphrase() = secret.toCharArray()
    }

    private inner class FakeDrive : DriveTransport {
        val bytes = linkedMapOf<String, ByteArray>()
        val files = linkedMapOf<String, RemoteSnapshot>()
        val deleted = mutableListOf<String>()
        var verificationSucceeds = true
        override suspend fun list() = files.values.toList()
        override suspend fun uploadTemp(bytes: ByteArray, properties: Map<String, String>): RemoteSnapshot {
            val id = "remote-${files.size + 1}"
            return RemoteSnapshot(id, "PennyPulse-temp-$id", bytes.size.toLong(), instant, properties).also {
                files[id] = it
                this.bytes[id] = bytes.copyOf()
            }
        }
        override suspend fun verify(remote: RemoteSnapshot, bytes: ByteArray) = verificationSucceeds && this.bytes.getValue(remote.id).contentEquals(bytes)
        override suspend fun rename(id: String, name: String) {
            files[id] = files.getValue(id).copy(name = name)
        }
        override suspend fun delete(id: String) {
            deleted += id
            files.remove(id)
            bytes.remove(id)
        }
        override suspend fun download(id: String) = bytes.getValue(id).copyOf()
    }
}
