package app.pennypulse

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.pennypulse.core.backup.BackupCoordinator
import app.pennypulse.core.database.PennyDatabase
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@HiltAndroidApp
class PennyPulseApp :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var backup: BackupCoordinator

    @Inject lateinit var database: PennyDatabase
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @Inject lateinit var lock: AppLockCoordinator

    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(lock)
        // Open Room (schema identity check, ported-DDL callback) while the activity and first frame are being built (S-NF-1).
        CoroutineScope(Dispatchers.IO).launch { database.openHelper.writableDatabase }
        // WorkManager creates its own database on first use; doing it on the main thread delays the first frame (S-NF-1).
        CoroutineScope(Dispatchers.Default).launch {
            backup.schedule()
            scheduleStreakRollover()
        }
    }

    /** One unique daily job (S-HO-11). KEEP: re-scheduling on every launch must not reset its clock. */
    private fun scheduleStreakRollover() {
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            StreakRolloverWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<StreakRolloverWorker>(1, TimeUnit.DAYS).build(),
        )
    }
}
