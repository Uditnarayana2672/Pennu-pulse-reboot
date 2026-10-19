package app.pennypulse

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.pennypulse.core.data.budget.StreakService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

/**
 * The daily half of S-HO-11: the same idempotent evaluation the app runs on launch, so a streak keeps rolling (and freezes keep being
 * spent in order) even when the phone's owner does not open the app for days. It never posts a notification (S-G-8 caps those at one).
 */
@HiltWorker
class StreakRolloverWorker @AssistedInject constructor(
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
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    companion object {
        const val WORK_NAME = "streak-rollover"
        private const val MAX_RETRIES = 3
    }
}
