package app.pennypulse.core.config

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class ConfigRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val refresher: ConfigRefresher,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = when (refresher.refresh()) {
        RefreshOutcome.UPDATED, RefreshOutcome.NOT_MODIFIED -> Result.success()
        // A bad file stays bad on a retry; the next periodic run fetches again. The last good config is kept.
        RefreshOutcome.REJECTED -> Result.success()
        RefreshOutcome.FAILED -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    companion object {
        const val PERIODIC_NAME = "config-refresh"
        const val START_NAME = "config-refresh-start"
        private const val MAX_RETRIES = 3
    }
}
