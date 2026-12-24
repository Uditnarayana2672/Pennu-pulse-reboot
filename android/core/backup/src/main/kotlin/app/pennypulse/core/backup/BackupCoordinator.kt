package app.pennypulse.core.backup

import android.content.Context
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.pennypulse.core.database.DatabaseGate
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.schema.PortedSchema
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.rules.RuleStatsRebuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class RestorePreview(val manifest: SnapshotManifest, val differentDevice: Boolean, val olderThanLocal: Boolean)

@Singleton
class BackupCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: PennyDatabase,
    private val clock: Clock,
    private val preferences: BackupSettings,
    private val drive: DriveTransport,
    /** The mistake check's history is derived from txn and not in the snapshot, so it is rebuilt after a restore (S4-C7). */
    private val ruleStats: RuleStatsRebuilder,
) {
    private val operation = Mutex()

    fun setEnabled(enabled: Boolean) {
        require(!enabled || preferences.hasPassphrase()) { "Set a passphrase first" }
        preferences.setEnabled(enabled)
        schedule()
    }

    fun schedule() {
        val manager = WorkManager.getInstance(context)
        if (!preferences.enabled()) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    suspend fun backUpNow(): Unit = withContext(Dispatchers.IO) {
        operation.withLock {
            try {
                val (manifest, files) = snapshot()
                val passphrase = preferences.passphrase()
                val encrypted = try {
                    BackupCrypto.encrypt(SnapshotArchive.pack(manifest, files), passphrase)
                } finally {
                    passphrase.fill('\u0000')
                }
                val temp = drive.uploadTemp(
                    encrypted,
                    mapOf(
                        "schema" to manifest.schemaVersion.toString(),
                        "created" to manifest.createdAt,
                        "device" to manifest.deviceId,
                    ),
                )
                try {
                    check(drive.verify(temp, encrypted)) { "Drive verification failed; your previous backups are safe" }
                    drive.rename(temp.id, "PennyPulse-${manifest.createdAt.replace(':', '-')}-${UUID.randomUUID()}.ppb")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                    try {
                        drive.delete(temp.id)
                    } catch (@Suppress("TooGenericExceptionCaught") _: Exception) { /* A temp file is never offered for restore. */ }
                    throw error
                }
                val final = listSnapshots()
                final.drop(KEEP_LAST).forEach { drive.delete(it.id) }
                preferences.success(manifest.createdAt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                preferences.failure(error.message ?: "Backup failed")
                throw error
            }
        }
    }

    suspend fun listSnapshots(): List<RemoteSnapshot> = withContext(Dispatchers.IO) {
        drive.list().filter { it.name.startsWith("PennyPulse-") && it.name.endsWith(".ppb") }.sortedByDescending { it.properties["created"] ?: it.modifiedTime }
    }

    suspend fun changeConnection(change: () -> Unit) = operation.withLock {
        setEnabled(false)
        change()
    }

    suspend fun eraseData(deleteDrive: Boolean, eraseLocal: suspend () -> Unit) = withContext(Dispatchers.IO) {
        operation.withLock {
            setEnabled(false)
            if (deleteDrive) drive.list().filter { it.name.startsWith("PennyPulse-") }.forEach { drive.delete(it.id) }
            eraseLocal()
        }
    }

    suspend fun deleteDriveBackups() = withContext(Dispatchers.IO) {
        operation.withLock {
            drive.list().filter { it.name.startsWith("PennyPulse-") || it.name.startsWith("PennyPulse-temp-") }.forEach { drive.delete(it.id) }
        }
    }

    /** Decrypt and validate before asking for replacement confirmation. The preview itself never writes local data. */
    suspend fun preview(id: String, passphrase: CharArray): RestorePreview = withContext(Dispatchers.IO) {
        val decoded = decode(id, passphrase)
        RestorePreview(
            decoded.manifest,
            decoded.manifest.deviceId != preferences.deviceId,
            localNewestInstant()?.let { Instant.parse(decoded.manifest.createdAt) < it } ?: false,
        )
    }

    suspend fun restore(id: String, passphrase: CharArray, confirmed: Boolean) = withContext(Dispatchers.IO) {
        require(confirmed) { "Confirm replacement of local data first" }
        operation.withLock {
            val decoded = decode(id, passphrase)
            val dir = File(context.noBackupFilesDir, "restore-${UUID.randomUUID()}").apply { mkdirs() }
            try {
                decoded.files.forEach { (name, bytes) -> dir.resolve(name).writeBytes(bytes) }
                val path = dir.resolve("database.db")
                // Opening the staged copy validates Room identity and applies the installed migration chain.
                val staged = PennyDatabase.build(context, path.absolutePath)
                try {
                    val sql = staged.openHelper.writableDatabase
                    sql.query("PRAGMA integrity_check").use { require(it.moveToFirst() && it.getString(0) == "ok") { "Corrupted snapshot database" } }
                    sql.query("PRAGMA foreign_key_check").use { require(!it.moveToFirst()) { "Snapshot has broken references" } }
                    val periods = sql.query("SELECT id, starts_on, ends_on FROM budget_period WHERE deleted_at IS NULL").use { cursor ->
                        buildList {
                            while (cursor.moveToNext()) {
                                add(
                                    PeriodSpan(cursor.getString(0), LocalDate.parse(cursor.getString(1)), LocalDate.parse(cursor.getString(2))),
                                )
                            }
                        }
                    }
                    PeriodPlanner(clock).assertNoOverlap(periods)
                    sql.query(
                        "SELECT COUNT(*) FROM txn t JOIN budget_period p ON p.id = t.budget_period_id " +
                            "WHERE t.deleted_at IS NULL AND (t.occurred_on_local < p.starts_on OR t.occurred_on_local > p.ends_on)",
                    ).use { cursor ->
                        cursor.moveToFirst()
                        require(cursor.getLong(0) == 0L) { "Snapshot transaction period mismatch" }
                    }
                    val version = sql.query("PRAGMA user_version").use {
                        it.moveToFirst()
                        it.getInt(0)
                    }
                    require(version == PennyDatabase.VERSION)
                    require(decoded.manifest.rowCounts.keys == backedUpTables(decoded.manifest.schemaVersion).toSet()) { "Snapshot is missing tables" }
                    decoded.manifest.rowCounts.forEach { (table, expected) ->
                        sql.query("SELECT COUNT(*) FROM \"$table\"").use {
                            it.moveToFirst()
                            require(it.getLong(0) == expected) { "Snapshot row count mismatch" }
                        }
                    }
                    sql.query("PRAGMA wal_checkpoint(TRUNCATE)").use { require(it.moveToFirst() && it.getInt(0) == 0) { "Staged checkpoint failed" } }
                } finally {
                    staged.close()
                }
                // Atomic logical database replacement keeps Hilt's live Room instance and its observers usable.
                // All deletes/inserts, including circular references, commit together or roll back together.
                DatabaseGate.mutex.withLock {
                    val live = db.openHelper.writableDatabase
                    live.execSQL("ATTACH DATABASE ? AS restored", arrayOf(path.absolutePath))
                    try {
                        db.withTransaction {
                            live.execSQL("PRAGMA defer_foreign_keys = ON")
                            // The staged copy was migrated first, so an older backup has the newer tables, empty: restoring one
                            // replaces what Penny remembers with nothing, like any other restored data (P16b Phase 0 Q5-k).
                            val copied = backedUpTables(PennyDatabase.VERSION)
                            copied.reversed().forEach { live.execSQL("DELETE FROM main.\"$it\"") }
                            copied.forEach { live.execSQL("INSERT INTO main.\"$it\" SELECT * FROM restored.\"$it\"") }
                            // The rule and review tables are not in the snapshot; what they held belonged to the replaced data.
                            (PennyDatabase.RULE_TABLES + PennyDatabase.REVIEW_TABLES).forEach { live.execSQL("DELETE FROM main.\"$it\"") }
                            live.query("PRAGMA foreign_key_check").use { require(!it.moveToFirst()) { "Restore reference check failed" } }
                        }
                    } finally {
                        live.execSQL("DETACH DATABASE restored")
                    }
                    db.invalidationTracker.refreshAsync()
                }
                try {
                    ruleStats.rebuild()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                    // The restore itself succeeded; the history fills in again on the next save or app start.
                }
            } finally {
                dir.deleteRecursively()
            }
        }
    }

    private suspend fun decode(id: String, passphrase: CharArray): DecodedSnapshot {
        val encrypted = drive.download(id)
        val archive = BackupCrypto.decrypt(encrypted, passphrase)
        return try {
            SnapshotArchive.unpack(archive, PennyDatabase.VERSION)
        } finally {
            archive.fill(0)
        }
    }

    private suspend fun snapshot(): Pair<SnapshotManifest, Map<String, ByteArray>> = DatabaseGate.mutex.withLock {
        val sql = db.openHelper.writableDatabase
        sql.query("PRAGMA wal_checkpoint(TRUNCATE)").use { require(it.moveToFirst() && it.getInt(0) == 0) { "Database is busy; try again" } }
        val path = context.getDatabasePath(PennyDatabase.FILE_NAME)
        val files = linkedMapOf<String, ByteArray>()
        files["database.db"] = path.readBytes()
        listOf("-wal", "-shm").forEach { suffix -> File(path.path + suffix).takeIf { it.exists() }?.let { files["database.db$suffix"] = it.readBytes() } }
        require(files.values.sumOf { it.size.toLong() } <= SnapshotArchive.MAX_BYTES) { "Database is too large for this backup version" }
        val counts = backedUpTables(PennyDatabase.VERSION).associateWith { table ->
            sql.query("SELECT COUNT(*) FROM \"$table\"").use {
                it.moveToFirst()
                it.getLong(0)
            }
        }

        @Suppress("DEPRECATION")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
        val manifest =
            SnapshotManifest(
                version,
                PennyDatabase.VERSION,
                counts,
                preferences.deviceId,
                Instant.now(clock).toString(),
                SnapshotArchive.hash(files.getValue("database.db")),
            )
        manifest to files
    }

    private suspend fun localNewestInstant(): Instant? = db.withTransaction {
        db.openHelper.writableDatabase.query("SELECT updated_at FROM profile UNION ALL SELECT updated_at FROM txn").use { cursor ->
            var newest: Instant? = null
            while (cursor.moveToNext()) {
                val time = Instant.parse(cursor.getString(0))
                if (newest == null || time > newest) newest = time
            }
            newest
        }
    }

    /**
     * The tables a backup made at [schemaVersion] counts and restores: Penny's memory joined at 6, spending choices at 7, links at 8,
     * Debt schedules at 9, notes at 10.
     */
    private fun backedUpTables(schemaVersion: Int): List<String> = PortedSchema.tableNames +
        (if (schemaVersion >= MEMORY_SINCE) PennyDatabase.MEMORY_TABLES else emptyList()) +
        (if (schemaVersion >= CHOICES_SINCE) PennyDatabase.CHOICE_TABLES else emptyList()) +
        (if (schemaVersion >= LINKS_SINCE) PennyDatabase.LINK_TABLES else emptyList()) +
        (if (schemaVersion >= DEBT_SINCE) PennyDatabase.DEBT_TABLES else emptyList()) +
        (if (schemaVersion >= NOTES_SINCE) PennyDatabase.NOTE_TABLES else emptyList())

    companion object {
        private const val MEMORY_SINCE = 6
        private const val CHOICES_SINCE = 7
        private const val LINKS_SINCE = 8
        private const val DEBT_SINCE = 9
        private const val NOTES_SINCE = 10
        const val WORK_NAME = "encrypted-drive-backup"
        const val KEEP_LAST = 5
    }
}
