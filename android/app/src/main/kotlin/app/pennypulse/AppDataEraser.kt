package app.pennypulse

import app.pennypulse.core.backup.BackupCoordinator
import app.pennypulse.core.backup.BackupPreferences
import app.pennypulse.core.data.settings.SettingsRepository
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.port.DataEraser
import app.pennypulse.domain.repo.AppLockRepository
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.sms.DeviceSmsLogging
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

/**
 * Delete all data (S-G-10), moved unchanged from SettingsViewModel (P8 part F, Phase 0 point 4). The backup coordinator turns backups
 * off and deletes Drive copies first (if asked); a remote failure leaves local data intact so the user can retry or delete locally only.
 */
class AppDataEraser @Inject constructor(
    private val settings: SettingsRepository,
    private val backups: BackupCoordinator,
    private val preferences: BackupPreferences,
    private val lock: AppLockRepository,
    private val chats: ChatStore,
    private val sms: DeviceSmsLogging,
) : DataEraser {
    override suspend fun counts(): DataCounts = settings.counts()

    @Suppress("TooGenericExceptionCaught")
    override suspend fun eraseAll(deleteDrive: Boolean): PennyResult<Unit> =
        try {
            backups.eraseData(deleteDrive) {
                settings.deleteAll(CONFIRMATION)
                lock.disable()
                preferences.clear()
                chats.deleteAll()
                sms.forget()
            }
            PennyResult.Ok(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            PennyResult.Err(PennyError.Unexpected(e::class.simpleName ?: "unknown"))
        }

    private companion object {
        /** The repository's own guard; the screen has already made the user type it. */
        const val CONFIRMATION = "DELETE"
    }
}
