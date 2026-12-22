package app.pennypulse.textmodel

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pennypulse.BuildConfig
import app.pennypulse.R
import app.pennypulse.core.ailocal.InstallState
import app.pennypulse.core.ailocal.LocalModelInstaller
import app.pennypulse.core.ailocal.LocalModelStore
import app.pennypulse.core.config.ConfigRepository
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.TextModelController
import app.pennypulse.domain.localmodel.TextModelInstall
import app.pennypulse.domain.localmodel.TextModelManifest
import app.pennypulse.domain.localmodel.TextModelState
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.textManifest
import app.pennypulse.voice.fetchResumable
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import java.io.FileInputStream
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/** The text model manifest from the signed config (`models.text`); null offers nothing. */
class ConfigTextManifest(private val config: ConfigRepository) {
    fun current(): TextModelManifest? = config.now().payload.textManifest()?.takeIf { it.minAppVersion <= BuildConfig.VERSION_CODE }
}

/** The download's part file, in `noBackupFilesDir/models/text`: never in Drive backup, kept across a pause. */
fun textPartFile(context: Context, manifest: TextModelManifest): File =
    File(File(context.noBackupFilesDir, "models/text").apply { mkdirs() }, "${manifest.version}-${manifest.fileName}.part")

/** What the running download says, for Home's progress bar. Null between downloads. */
class TextDownloadState {
    val now = MutableStateFlow<TextModelInstall?>(null)

    /** Why the last download stopped short (network, damaged file, the self-test); cleared by the next start. */
    @Volatile var lastFailure: String? = null
}

/**
 * The text model download (Charan's home item 8): its own unique job and notification, Wi-Fi only, separate from the voice model's.
 * The file comes from the manifest's own folder on the host, its hash is checked against the manifest, and then the local-model installer
 * loads it, runs the self-test and moves it into place. Nothing about the person is sent.
 */
@HiltWorker
class TextDownloadWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted parameters: WorkerParameters,
    private val manifests: ConfigTextManifest,
    private val installer: LocalModelInstaller,
    private val store: LocalModelStore,
    private val state: TextDownloadState,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val manifest = manifests.current() ?: return Result.failure()
        val part = textPartFile(context, manifest)
        state.lastFailure = null
        // Already in place (loaded from a file while this job waited for Wi-Fi): don't fetch the same file again.
        if (store.read().settled().let { it.readsNotes && it.sha256 == manifest.sha256 }) return Result.success()
        showProgress(0)
        var shown = 0
        val fetched = fetchResumable(URL(manifest.baseUrl.trimEnd('/') + "/" + manifest.fileName), part) { done ->
            state.now.value = TextModelInstall(TextModelState.DOWNLOADING, done)
            val percent = (done * PERCENT_FULL / manifest.sizeBytes).toInt()
            if (percent != shown) {
                shown = percent
                notify(percent)
            }
        }
        if (fetched is PennyResult.Err) {
            state.now.value = null
            return if (runAttemptCount < MAX_RETRIES) Result.retry() else fail(NETWORK)
        }
        state.now.value = TextModelInstall(TextModelState.VERIFYING, part.length())
        if (part.length() != manifest.sizeBytes || sha256(part) != manifest.sha256) {
            part.delete()
            return fail(DAMAGED)
        }
        state.now.value = TextModelInstall(TextModelState.SELF_TEST, part.length())
        val installed = installer.install { FileInputStream(part) }
        part.delete()
        state.now.value = null
        return if (installed.readsNotes) Result.success() else fail(installed.reason ?: SELF_TEST)
    }

    private fun fail(reason: String): Result {
        state.lastFailure = reason
        state.now.value = null
        return Result.failure()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(0)

    private suspend fun showProgress(percent: Int) {
        try {
            setForeground(foreground(percent))
        } catch (ignored: IllegalStateException) {
            // Android 12+ may refuse a foreground service from the background: the download still runs, without the notification.
        }
    }

    private fun notify(percent: Int) {
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(percent))
    }

    private fun notification(percent: Int) =
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.text_download_title))
            .setProgress(PERCENT_FULL, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()

    private fun foreground(percent: Int): ForegroundInfo {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.text_download_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification(percent), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification(percent))
        }
    }

    private suspend fun sha256(file: File): String =
        withContext(Dispatchers.IO) {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }

    companion object {
        const val WORK_NAME = "text-model-download"
        const val NETWORK = "network"
        const val DAMAGED = "damaged"
        const val SELF_TEST = "self_test"
        private const val CHANNEL = "text_model_download"
        private const val NOTIFICATION_ID = 7003
        private const val PERCENT_FULL = 100
        private const val MAX_RETRIES = 5
        private const val BUFFER = 64 * 1024
        internal const val BACKOFF_SECONDS = 30L
    }
}

/**
 * What Home's note box reads and does for the text model, over the gate (never a plan name), the signed manifest, the download job and
 * the local-model record. "Paid" is the gate's `slm_logging` saying Allowed.
 */
class TextModelControllerImpl(
    private val context: Context,
    private val manifests: ConfigTextManifest,
    private val store: LocalModelStore,
    private val installer: LocalModelInstaller,
    private val gate: FeatureGate,
    private val download: TextDownloadState,
) : TextModelController {
    private val work = WorkManager.getInstance(context)

    override val availability: Flow<ModelAvailability> =
        combine(ticks(), download.now, work.getWorkInfosForUniqueWorkFlow(TextDownloadWorker.WORK_NAME)) { _, running, infos ->
            compute(running, infos.firstOrNull()?.state)
        }.distinctUntilChanged()

    override fun download(mobileData: Boolean) {
        val manifest = manifests.current() ?: return
        if (!canRun(manifest)) return
        val request = OneTimeWorkRequestBuilder<TextDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (mobileData) NetworkType.CONNECTED else NetworkType.UNMETERED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, TextDownloadWorker.BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        // Choosing mobile data replaces the job that waits for Wi-Fi; the part file stays, so it goes on from where it was.
        work.enqueueUniqueWork(TextDownloadWorker.WORK_NAME, if (mobileData) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    override fun pause() {
        work.cancelUniqueWork(TextDownloadWorker.WORK_NAME)
    }

    override suspend fun remove() {
        pause()
        manifests.current()?.let { textPartFile(context, it).delete() }
        installer.remove()
    }

    private fun ticks(): Flow<Unit> =
        flow {
            while (true) {
                emit(Unit)
                delay(TICK_MS)
            }
        }

    private suspend fun compute(running: TextModelInstall?, job: WorkInfo.State?): ModelAvailability {
        val manifest = manifests.current()
        val record = store.read().settled()
        val access = gate.canUse(FeatureKeys.SLM_LOGGING)
        val part = manifest?.let { textPartFile(context, it).takeIf(File::exists)?.length() } ?: 0L
        val install = when {
            record.readsNotes -> TextModelInstall(TextModelState.READY)
            running != null -> running
            job == WorkInfo.State.RUNNING -> TextModelInstall(TextModelState.DOWNLOADING, part)
            job == WorkInfo.State.ENQUEUED || job == WorkInfo.State.BLOCKED -> TextModelInstall(TextModelState.PAUSED, part)
            download.lastFailure != null || record.state == InstallState.FAILED -> TextModelInstall(TextModelState.FAILED, part, download.lastFailure)
            part > 0 -> TextModelInstall(TextModelState.PAUSED, part)
            else -> TextModelInstall()
        }
        val size = manifest?.sizeBytes ?: 0L
        val free = StatFs(context.noBackupFilesDir.path).availableBytes
        val short = if (manifest == null) 0L else (manifest.spaceFactor * size - free - part).coerceAtLeast(0)
        return ModelAvailability.of(access, install, size, short, manifest != null && canRun(manifest))
    }

    /** 64-bit ARM, the Android version and the memory the manifest asks for. */
    private fun canRun(manifest: TextModelManifest): Boolean {
        val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        return Build.VERSION.SDK_INT >= manifest.minSdk &&
            Build.SUPPORTED_ABIS.contains(ARM64) &&
            memory.totalMem / MB >= manifest.minRamMb
    }

    private companion object {
        const val TICK_MS = 2_000L
        const val MB = 1_048_576L
        const val ARM64 = "arm64-v8a"
    }
}
