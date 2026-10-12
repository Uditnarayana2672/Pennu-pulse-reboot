package app.pennypulse

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pennypulse.core.data.streak.StreakService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * C-13 / S-HO-11: the daily on-device rollover. The evaluation is idempotent, so running it from this job, from every launch and
 * from every Home resume never double-counts; a backwards clock writes nothing (C-14).
 */
@HiltWorker
class StreakWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val streaks: StreakService,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        streaks.rollover()
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
        Result.retry()
    }

    companion object {
        private const val WORK_NAME = "streak-rollover"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<StreakWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
