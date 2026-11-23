package app.pennypulse.voice

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pennypulse.R
import app.pennypulse.core.voice.VoiceInstallReason
import app.pennypulse.core.voice.VoiceModelInstaller
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The voice model download (S8-C6, Part C2): one unique job, a foreground notification with progress, Wi-Fi only by default. Pausing is
 * cancelling the job (the installer keeps the parts); resuming is enqueuing it again. A dropped connection retries with a back-off.
 */
@HiltWorker
class VoiceDownloadWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted parameters: WorkerParameters,
    private val installer: VoiceModelInstaller,
    private val manifests: ConfigVoiceManifest,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val manifest = manifests.current() ?: return Result.failure()
        showProgress(PERCENT_START)
        val result = coroutineScope {
            val watcher = launch {
                var shown = PERCENT_START
                installer.progress.collect { p ->
                    val percent = p?.let { (it.doneBytes * PERCENT_FULL / it.totalBytes).toInt() } ?: return@collect
                    if (percent != shown) {
                        shown = percent
                        showProgress(percent)
                    }
                }
            }
            try {
                installer.install(manifest)
            } finally {
                watcher.cancel()
            }
        }
        return if (result.reason == VoiceInstallReason.NETWORK && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(PERCENT_START)

    private suspend fun showProgress(percent: Int) {
        try {
            setForeground(foreground(percent))
        } catch (ignored: IllegalStateException) {
            // Android 12+ may refuse to start a foreground service from the background: the download still runs, without the notification.
        }
    }

    private fun foreground(percent: Int): ForegroundInfo {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.voice_download_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.voice_download_title))
            .setProgress(PERCENT_FULL, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val WORK_NAME = "voice-model-download"
        private const val CHANNEL = "voice_model_download"
        private const val NOTIFICATION_ID = 7002
        private const val PERCENT_START = 0
        private const val PERCENT_FULL = 100
        private const val MAX_RETRIES = 5
        internal const val BACKOFF_SECONDS = 30L
    }
}

/** Start and stop the download job. Wi-Fi only unless [wifiOnly] is false (the default is the comp's "Updates · Small, Wi-Fi only"). */
class VoiceDownloads(private val context: Context, private val installer: VoiceModelInstaller) {
    fun start(wifiOnly: Boolean = true) {
        val request = OneTimeWorkRequestBuilder<VoiceDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, VoiceDownloadWorker.BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(VoiceDownloadWorker.WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /** Pause: the job stops, the downloaded parts stay, [start] carries on. */
    fun pause() {
        WorkManager.getInstance(context).cancelUniqueWork(VoiceDownloadWorker.WORK_NAME)
    }

    /** Cancel: the job stops and the parts are thrown away. */
    suspend fun cancel() {
        pause()
        installer.discardPending()
    }
}
