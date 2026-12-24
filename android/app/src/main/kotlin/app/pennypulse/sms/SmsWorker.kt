package app.pennypulse.sms

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/** Reads new bank messages without opening the app. */
@HiltWorker
class SmsWorker @AssistedInject constructor(@Assisted context: Context, @Assisted parameters: WorkerParameters, private val sms: DeviceSmsLogging) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        when (sms.catchUp()) {
            CatchUp.FAILED -> again()
            // The messaging app can take a while to write a message that has just arrived, so look again.
            CatchUp.NOTHING_NEW -> if (inputData.getBoolean(ARRIVED, false) && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
            CatchUp.OFF, CatchUp.READ -> Result.success()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
        again()
    }

    private fun again() = if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()

    companion object {
        private const val WORK_NAME = "bank-sms"
        private const val MAX_RETRIES = 3
        private const val ARRIVED = "arrived"
        private const val SETTLE_SECONDS = 5L
        private const val AGAIN_SECONDS = 10L

        /** [arrived] when a text has just come in, rather than the app merely being opened. */
        fun enqueue(
            context: Context,
            arrived: Boolean = false,
        ) {
            val request = OneTimeWorkRequestBuilder<SmsWorker>()
                .setInputData(workDataOf(ARRIVED to arrived))
                .setInitialDelay(if (arrived) SETTLE_SECONDS else 0, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, AGAIN_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
