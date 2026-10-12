package app.pennypulse

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import app.pennypulse.core.backup.BackupCoordinator
import app.pennypulse.core.data.streak.StreakService
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class PennyPulseApp :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var backup: BackupCoordinator
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @Inject lateinit var lock: AppLockCoordinator

    @Inject lateinit var streaks: StreakService

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(lock)
        backup.schedule()
        // S-HO-11: the rollover runs on every launch and from a daily job.
        StreakWorker.schedule(this)
        scope.launch { runCatching { streaks.rollover() } }
    }
}
