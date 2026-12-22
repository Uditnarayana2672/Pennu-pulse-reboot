package app.pennypulse.core.config

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Every 6 hours on a network, plus one run at app start when the last check is older than an hour. */
@Singleton
class ConfigScheduler @Inject constructor(@ApplicationContext private val context: Context, private val state: ConfigState, private val clock: Clock) {
    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    suspend fun start() {
        val manager = WorkManager.getInstance(context)
        manager.enqueueUniquePeriodicWork(
            ConfigRefreshWorker.PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ConfigRefreshWorker>(ConfigRefresher.REFRESH_HOURS, TimeUnit.HOURS)
                .setConstraints(network).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_MINUTES, TimeUnit.MINUTES).build(),
        )
        if (ConfigRefresher.isStaleOnOpen(state.lastCheckedAt(), clock.millis())) {
            manager.enqueueUniqueWork(
                ConfigRefreshWorker.START_NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<ConfigRefreshWorker>().setConstraints(network).build(),
            )
        }
    }

    private companion object {
        const val BACKOFF_MINUTES = 15L
    }
}
