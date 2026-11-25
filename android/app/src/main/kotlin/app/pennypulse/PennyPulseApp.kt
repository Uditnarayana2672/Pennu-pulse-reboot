package app.pennypulse

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ailocal.ModelHost
import app.pennypulse.core.backup.BackupCoordinator
import app.pennypulse.core.billing.BillingService
import app.pennypulse.core.config.ConfigScheduler
import app.pennypulse.core.data.settings.SettingsRepository
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.entitlements.EntitlementSync
import app.pennypulse.core.voice.VoiceHost
import app.pennypulse.domain.chat.ChatRetention
import app.pennypulse.domain.reminder.ReminderPlanner
import app.pennypulse.domain.reminder.ReminderScheduler
import app.pennypulse.rules.PostLogCoordinator
import app.pennypulse.rules.StatsUpdater
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class PennyPulseApp :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var backup: BackupCoordinator

    @Inject lateinit var configScheduler: ConfigScheduler

    @Inject lateinit var database: PennyDatabase
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @Inject lateinit var lock: AppLockCoordinator

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var reminders: ReminderScheduler

    @Inject lateinit var stats: StatsUpdater

    @Inject lateinit var postLog: PostLogCoordinator

    @Inject lateinit var sessions: SessionLifecycle

    @Inject lateinit var chatRetention: ChatRetention

    @Inject lateinit var crashNote: CrashNote

    @Inject lateinit var entitlementSync: EntitlementSync

    @Inject lateinit var billing: BillingService

    @Inject lateinit var entitlementLifecycle: EntitlementLifecycle

    @Inject lateinit var modelHost: ModelHost

    @Inject lateinit var voiceHost: VoiceHost

    /**
     * The local model leaves memory when memory runs low and when the app goes to the background (LLD 15 §5, P13 part I): RUNNING_LOW
     * and every level above it, which includes UI_HIDDEN. The next message loads it again.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        voiceHost.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) CoroutineScope(Dispatchers.Default).launch { modelHost.release() }
    }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.BUILD_TYPE == "internal") {
            AgentMetrics.sink = { event, count -> android.util.Log.i("PennyAgentMetrics", "$event=$count") }
        }
        if (BuildConfig.BUILD_TYPE != "release") crashNote.install()
        ProcessLifecycleOwner.get().lifecycle.addObserver(lock)
        ProcessLifecycleOwner.get().lifecycle.addObserver(sessions)
        // Signing in asks the server for the plan; signing out clears it. Nothing here touches local data (S6-C4).
        entitlementSync.start()
        // Listens for Play's purchase results and confirms what the signed-in account already owns (restore on a new phone).
        billing.start()
        ProcessLifecycleOwner.get().lifecycle.addObserver(entitlementLifecycle)
        // The mistake check's history follows every committed save, edit and delete for the life of the process (LLD 06, A3).
        val rules = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        stats.start(rules)
        // The post-log slot picks the one line for each new manual save (LLD 06, S4-C2).
        postLog.start(rules)
        // Open Room (schema identity check, ported-DDL callback) while the activity and first frame are being built (S-NF-1).
        CoroutineScope(Dispatchers.IO).launch { database.openHelper.writableDatabase }
        // WorkManager creates its own database on first use; doing it on the main thread delays the first frame (S-NF-1).
        CoroutineScope(Dispatchers.Default).launch {
            backup.schedule()
            configScheduler.start()
            scheduleStreakRollover()
            scheduleChatCleanup()
            runCatching { chatRetention.run() }
            // Re-arm the daily reminder on every launch: cheap, idempotent, and repairs an alarm the system dropped.
            reminders.schedule(ReminderPlanner.parse(settings.profile.first()?.notifyTimeLocal))
        }
    }

    /** PP-D69: the daily 2-month chat cleanup; it also runs once on every launch, above. */
    private fun scheduleChatCleanup() {
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            ChatCleanupWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ChatCleanupWorker>(1, TimeUnit.DAYS).build(),
        )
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
