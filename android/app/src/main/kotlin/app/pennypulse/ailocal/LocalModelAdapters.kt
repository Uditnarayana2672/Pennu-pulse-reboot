package app.pennypulse.ailocal

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import app.pennypulse.core.ailocal.DeviceCheck
import app.pennypulse.core.ailocal.DeviceFacts
import app.pennypulse.core.ailocal.DeviceSupport
import app.pennypulse.core.ailocal.InstallState
import app.pennypulse.core.ailocal.InstalledModel
import app.pennypulse.core.ailocal.LocalModelStore
import app.pennypulse.core.ailocal.ModelStorage
import app.pennypulse.core.ailocal.SelfTestReport
import app.pennypulse.core.ailocal.StoredFile
import app.pennypulse.core.entitlements.DeviceCapability
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The local model's folder: `noBackupFilesDir/models`, never in Drive backup (LLD 15 §3, FC-81). */
private fun modelDir(context: Context): File = File(context.noBackupFilesDir, "models").apply { mkdirs() }

/** Model files on the phone (I4): staged and hashed, then renamed into place in the same folder, so the move is atomic. */
class AndroidModelStorage(private val context: Context) : ModelStorage {
    override suspend fun stage(open: () -> InputStream): PennyResult<StoredFile> =
        withContext(Dispatchers.IO) {
            val file = File(modelDir(context), STAGING)
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                open().use { input ->
                    file.outputStream().use { out ->
                        val buffer = ByteArray(BUFFER)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            digest.update(buffer, 0, n)
                            out.write(buffer, 0, n)
                            size += n
                        }
                    }
                }
                PennyResult.Ok(StoredFile(file.path, size, digest.digest().joinToString("") { "%02x".format(it) }))
            } catch (ignored: IOException) {
                file.delete()
                PennyResult.Err(PennyError.Unexpected("copy_failed"))
            }
        }

    override suspend fun promote(staged: StoredFile): StoredFile =
        withContext(Dispatchers.IO) {
            val target = File(modelDir(context), "model-${staged.sha256.take(HASH_NAME)}$SUFFIX")
            check(File(staged.path).renameTo(target)) { "could not move the model into place" }
            staged.copy(path = target.path)
        }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) { File(path).delete() }
    }

    private companion object {
        /** MediaPipe tells a model bundle from a bare model by the file's ending: under any other name the text model doesn't load. */
        const val SUFFIX = ".task"
        const val STAGING = "staging$SUFFIX"
        const val BUFFER = 64 * 1024
        const val HASH_NAME = 12
    }
}

/** The installed model's record, as a small properties file next to the model (not in the backup). */
class FileLocalModelStore(private val context: Context) : LocalModelStore {
    private val file get() = File(modelDir(context), "record.properties")

    override suspend fun read(): InstalledModel =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext InstalledModel()
            val p = Properties().apply { file.inputStream().use { load(it) } }
            InstalledModel(
                state = InstallState.entries.firstOrNull { it.name == p.getProperty("state") } ?: InstallState.NOT_INSTALLED,
                path = p.getProperty("path"),
                modelId = p.getProperty("model"),
                sizeBytes = p.getProperty("size")?.toLongOrNull() ?: 0,
                sha256 = p.getProperty("sha256"),
                report = p.getProperty("total")?.toIntOrNull()?.let { total ->
                    SelfTestReport(
                        total,
                        p.getProperty("amounts")?.toIntOrNull() ?: 0,
                        p.getProperty("intents")?.toIntOrNull() ?: 0,
                        p.getProperty("median")?.toLongOrNull() ?: 0,
                        p.getProperty("slowest")?.toLongOrNull() ?: 0,
                    )
                },
                reason = p.getProperty("reason"),
            )
        }

    override suspend fun write(model: InstalledModel) {
        withContext(Dispatchers.IO) {
            val p = Properties()
            p["state"] = model.state.name
            model.path?.let { p["path"] = it }
            model.modelId?.let { p["model"] = it }
            p["size"] = model.sizeBytes.toString()
            model.sha256?.let { p["sha256"] = it }
            model.report?.let { r ->
                p["total"] = r.total.toString()
                p["amounts"] = r.amountsRight.toString()
                p["intents"] = r.intentsRight.toString()
                p["median"] = r.medianMs.toString()
                p["slowest"] = r.slowestMs.toString()
            }
            model.reason?.let { p["reason"] = it }
            val tmp = File(file.path + ".tmp")
            tmp.outputStream().use { p.store(it, null) }
            tmp.renameTo(file)
        }
    }
}

/** What this phone reports (LLD 15 §1): 64-bit ARM, Android version, total RAM, free space in the model folder. */
fun deviceFacts(context: Context): DeviceFacts {
    val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    return DeviceFacts(
        arm64 = "arm64-v8a" in Build.SUPPORTED_64_BIT_ABIS,
        sdk = Build.VERSION.SDK_INT,
        totalRamBytes = memory.totalMem,
        freeStorageBytes = StatFs(modelDir(context).path).availableBytes,
    )
}

/**
 * Gate input (I3) for internal and release builds: the real device check instead of "assumed able". Worked out once per process; an OS
 * update restarts the process, so it is checked again then (FC-80). Only UNSUPPORTED makes `slm_logging` Unsupported.
 */
class AndroidDeviceCapability(private val context: Context) : DeviceCapability {
    val support: DeviceSupport by lazy { DeviceCheck.assess(deviceFacts(context)) }

    override fun canRunLocalModel(): Boolean = support != DeviceSupport.UNSUPPORTED
}
