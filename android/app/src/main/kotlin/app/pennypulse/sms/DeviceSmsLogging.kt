package app.pennypulse.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import app.pennypulse.core.actions.sms.LogBankSms
import app.pennypulse.core.actions.sms.SmsOutcome
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.allows
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudAccess
import app.pennypulse.domain.localmodel.TextModelController
import app.pennypulse.domain.sms.SmsLogging
import app.pennypulse.domain.sms.SmsLoggingState
import app.pennypulse.domain.sms.SmsMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How one reading of the inbox ended. FAILED: a message could not be saved and is worth another try. */
enum class CatchUp { OFF, NOTHING_NEW, READ, FAILED }

/**
 * Bank messages on this phone. Nothing of a message is kept: the inbox is read from where the last reading stopped, and only that
 * point in time is remembered. Only the debug and internal builds declare the permission, until Google Play approves it.
 */
@Singleton
class DeviceSmsLogging @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gate: FeatureGate,
    private val textModel: TextModelController,
    private val cloud: Provider<NoteCloudAccess>,
    private val log: Provider<LogBankSms>,
    private val clock: Clock,
) : SmsLogging {
    private val prefs by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }
    private val changed = MutableStateFlow(0)
    private val reading = Mutex()

    private val declared: Boolean by lazy {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        info.requestedPermissions.orEmpty().contains(Manifest.permission.READ_SMS)
    }

    private val permitted: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    private val offered: Boolean get() = declared && gate.allows(FeatureKeys.SMS_READER)

    override fun observe(): Flow<SmsLoggingState> = combine(textModel.availability, changed) { model, _ ->
        SmsLoggingState(
            offered = offered,
            canRead = model == ModelAvailability.Ready || cloud.get().available(),
            enabled = prefs.getBoolean(ENABLED, false) && permitted,
        )
    }

    override suspend fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(ENABLED, on).putLong(READ_UP_TO, clock.millis()).apply()
        changed.value++
    }

    /** Off, and nothing remembered: for "delete all data". */
    fun forget() {
        prefs.edit().clear().apply()
        changed.value++
    }

    /** Logs what arrived since the last reading. */
    suspend fun catchUp(): CatchUp = reading.withLock {
        if (!prefs.getBoolean(ENABLED, false) || !offered || !permitted) return@withLock CatchUp.OFF
        // Without a model or a plan the messages wait in the inbox.
        if (textModel.availability.first() != ModelAvailability.Ready && !cloud.get().available()) return@withLock CatchUp.OFF
        var read = CatchUp.NOTHING_NEW
        for (message in since(prefs.getLong(READ_UP_TO, clock.millis()))) {
            if (log.get().log(message) == SmsOutcome.FAILED) return@withLock CatchUp.FAILED
            prefs.edit().putLong(READ_UP_TO, message.receivedAt.toEpochMilli()).apply()
            read = CatchUp.READ
        }
        read
    }

    private suspend fun since(millis: Long): List<SmsMessage> = withContext(Dispatchers.IO) {
        val columns = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            columns,
            "${Telephony.Sms.DATE} > ?",
            arrayOf(millis.toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { rows ->
            buildList {
                while (rows.moveToNext()) {
                    val sender = rows.getString(0) ?: continue
                    add(SmsMessage(sender, rows.getString(1).orEmpty(), Instant.ofEpochMilli(rows.getLong(2))))
                }
            }
        }.orEmpty()
    }

    private companion object {
        const val FILE = "sms_logging"
        const val ENABLED = "enabled"
        const val READ_UP_TO = "read_up_to"
    }
}
