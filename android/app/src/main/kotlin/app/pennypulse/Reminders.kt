package app.pennypulse

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.pennypulse.core.data.settings.SettingsRepository
import app.pennypulse.domain.reminder.ReminderPlanner
import app.pennypulse.domain.reminder.ReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The daily "log your expenses" reminder (Settings → Remind me at). One windowed alarm a day: it fires within ten minutes of the
 * chosen time without the special exact-alarm permission, posts one notification, and arms the next day.
 */
@Singleton
class AlarmReminderScheduler @Inject constructor(@ApplicationContext private val context: Context, private val clock: Clock) : ReminderScheduler {
    override fun schedule(at: LocalTime?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        alarms.cancel(pending)
        if (at == null) return
        val next = ReminderPlanner.next(ZonedDateTime.now(clock), at)
        // An explicit 10-minute window (the shortest allowed without the exact-alarm permission). A plain inexact alarm a day
        // ahead may be delivered up to an hour late.
        alarms.setWindow(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), WINDOW_MILLIS, pending)
    }

    companion object {
        const val ACTION_REMIND = "app.pennypulse.action.REMIND"

        fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_REMIND,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private const val REQUEST_REMIND = 41
        private const val WINDOW_MILLIS = 10 * 60 * 1000L
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ReminderModule {
    @Binds abstract fun scheduler(impl: AlarmReminderScheduler): ReminderScheduler
}

/** Posts the reminder and re-arms it; also re-arms after a reboot, an app update or a clock/time-zone change (alarms do not survive those). */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var scheduler: ReminderScheduler

    @Inject lateinit var clock: Clock

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val profile = settings.profile.first()
                val at = ReminderPlanner.parse(profile?.notifyTimeLocal)
                if (intent.action == AlarmReminderScheduler.ACTION_REMIND && at != null) {
                    val quiet = ReminderPlanner.inQuietHours(
                        ZonedDateTime.now(clock).toLocalTime(),
                        ReminderPlanner.parse(profile?.quietHoursStartLocal),
                        ReminderPlanner.parse(profile?.quietHoursEndLocal),
                    )
                    if (!quiet) notify(context, profile?.implementationIntention)
                }
                scheduler.schedule(at)
            } finally {
                result.finish()
            }
        }
    }

    private fun notify(context: Context, intention: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_ADD)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = intention?.takeIf { it.isNotBlank() } ?: context.getString(R.string.reminder_body)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        // S-G-8: one notification a day across the product: the reminder always reuses the same id.
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    private companion object {
        const val CHANNEL = "daily_nudge"
        const val NOTIFICATION_ID = 7001
    }
}
