package app.pennypulse.voice

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import app.pennypulse.core.config.ConfigRepository
import app.pennypulse.core.voice.ModelDelivery
import app.pennypulse.core.voice.VoiceDeviceFacts
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.voice.VoiceModelFile
import app.pennypulse.domain.voice.VoiceModelManifest
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/** The voice model's folder: `noBackupFilesDir/models/voice`, never in Drive backup (S8-C6). */
fun voiceModelRoot(context: Context): File = File(context.noBackupFilesDir, "models/voice").apply { mkdirs() }

/** What this phone reports (S8-C7): its ABIs, Android version, total RAM and free space where the model goes. */
fun voiceDeviceFacts(context: Context): VoiceDeviceFacts {
    val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    return VoiceDeviceFacts(
        abis = Build.SUPPORTED_ABIS.toSet(),
        sdk = Build.VERSION.SDK_INT,
        totalRamBytes = memory.totalMem,
        freeStorageBytes = StatFs(voiceModelRoot(context).path).availableBytes,
    )
}

/**
 * The voice model manifest from the signed config: section `models`, key `voice` (docs/formats/config.md). A section that does not parse
 * means no model is offered, never a guessed one (S8-C6).
 */
class ConfigVoiceManifest(private val config: ConfigRepository) {
    fun current(): VoiceModelManifest? {
        val section = (config.now().payload.models as? JsonObject)?.get("voice") ?: return null
        return (VoiceModelManifest.parse(plain(section)) as? VoiceModelManifest.Parsed.Valid)?.manifest
    }

    private fun plain(e: JsonElement): Any? =
        when (e) {
            is JsonNull -> null
            is JsonObject -> e.mapValues { plain(it.value) }
            is JsonArray -> e.map { plain(it) }
            is JsonPrimitive -> if (e.isString) e.content else e.booleanOrNull ?: e.content.toLongOrNull() ?: e.doubleOrNull
        }
}

/**
 * Downloads one model file over https from the manifest's `baseUrl` (S8-C13: the only new thing that leaves the phone, and it sends nothing
 * about the person). Carries on from the bytes already in [target] with a Range request; a host that ignores Range restarts the file.
 */
class HttpModelDelivery : ModelDelivery {
    override suspend fun fetch(manifest: VoiceModelManifest, file: VoiceModelFile, target: File, onBytes: (Long) -> Unit): PennyResult<Unit> =
        withContext(Dispatchers.IO) {
            val url = URL(manifest.baseUrl.trimEnd('/') + "/" + file.name)
            if (url.protocol != "https") return@withContext PennyResult.Err(PennyError.Unexpected("not_https"))
            val have = if (target.exists()) target.length() else 0L
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.useCaches = false
                if (have > 0) connection.setRequestProperty("Range", "bytes=$have-")
                val resumed = when (connection.responseCode) {
                    HttpURLConnection.HTTP_PARTIAL -> true
                    HttpURLConnection.HTTP_OK -> false
                    HTTP_RANGE_NOT_SATISFIABLE -> {
                        target.delete()
                        return@withContext PennyResult.Err(PennyError.Unavailable(retryable = true))
                    }
                    else -> return@withContext PennyResult.Err(PennyError.Unavailable(retryable = true))
                }
                var written = if (resumed) have else 0L
                connection.inputStream.use { input ->
                    java.io.FileOutputStream(target, resumed).use { out ->
                        val buffer = ByteArray(BUFFER)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            written += n
                            onBytes(written)
                        }
                    }
                }
                PennyResult.Ok(Unit)
            } catch (ignored: IOException) {
                PennyResult.Err(PennyError.Unavailable(retryable = true))
            } finally {
                connection.disconnect()
            }
        }

    private companion object {
        const val TIMEOUT_MS = 30_000
        const val BUFFER = 64 * 1024
        const val HTTP_RANGE_NOT_SATISFIABLE = 416
    }
}
