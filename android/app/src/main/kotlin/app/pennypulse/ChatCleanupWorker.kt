package app.pennypulse

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.pennypulse.domain.chat.ChatRetention
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

/** PP-D69: chats older than 2 months are deleted, daily and on app start (LLD 11 §2). */
@HiltWorker
class ChatCleanupWorker @AssistedInject constructor(@Assisted context: Context, @Assisted parameters: WorkerParameters, private val retention: ChatRetention) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        retention.run()
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    companion object {
        const val WORK_NAME = "chat-cleanup"
        private const val MAX_RETRIES = 3
    }
}
