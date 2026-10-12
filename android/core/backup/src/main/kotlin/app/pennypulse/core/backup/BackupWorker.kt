package app.pennypulse.core.backup

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException
import kotlinx.coroutines.CancellationException

@HiltWorker
class BackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val coordinator: BackupCoordinator,
    private val preferences: BackupPreferences,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        if (preferences.enabled()) coordinator.backUpNow()
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: NeedsDriveConsentException) {
        // A background worker cannot launch account selection/consent UI.
        preferences.failure("Reconnect your Google account in backup settings.")
        Result.failure()
    } catch (_: DriveResponseTooLargeException) {
        preferences.failure("Drive backup exceeds the supported size limit.")
        Result.failure()
    } catch (error: DriveHttpException) {
        if (error.retryable && runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    } catch (_: IOException) {
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    } catch (_: Exception) {
        Result.failure()
    }

    companion object {
        private const val MAX_RETRIES = 3
    }
}
