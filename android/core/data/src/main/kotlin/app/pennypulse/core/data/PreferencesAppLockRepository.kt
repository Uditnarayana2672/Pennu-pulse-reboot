package app.pennypulse.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.domain.lock.PinAttemptPolicy
import app.pennypulse.domain.lock.PinHasher
import app.pennypulse.domain.repo.AppLockRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant

/**
 * App lock settings in DataStore. The PIN is stored only as a PBKDF2 hash (domain `PinHasher`), never in the
 * clear, and the file lives in app-private storage that Auto Backup excludes (S-BK-7).
 */
class PreferencesAppLockRepository(
    private val store: DataStore<Preferences>,
    private val clock: Clock,
) : AppLockRepository {
    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val pinHash = stringPreferencesKey("pin_hash")
        val biometric = booleanPreferencesKey("biometric")
        val delay = stringPreferencesKey("delay")
        val hideInRecents = booleanPreferencesKey("hide_in_recents")
        val failed = intPreferencesKey("failed_attempts")
        val lockedUntil = longPreferencesKey("locked_until_epoch_s")
    }

    override val settings: Flow<AppLockSettings> = store.data.map { it.toSettings() }

    override suspend fun current(): AppLockSettings = settings.first()

    override suspend fun enable(pin: String) {
        val hash = PinHasher.hash(pin) // throws on an invalid PIN before anything is written
        store.edit {
            it[Keys.pinHash] = hash
            it[Keys.enabled] = true
            it[Keys.failed] = 0
            it.remove(Keys.lockedUntil)
        }
    }

    override suspend fun disable() {
        store.edit {
            it[Keys.enabled] = false
            it.remove(Keys.pinHash)
            it[Keys.biometric] = false
            it[Keys.failed] = 0
            it.remove(Keys.lockedUntil)
        }
    }

    override suspend fun verify(pin: String): Boolean {
        val prefs = store.data.first()
        val s = prefs.toSettings()
        val now = Instant.now(clock)
        if (!PinAttemptPolicy.remaining(s, now).isZero) return false // still locked out: a guess is neither counted nor checked
        val hash = prefs[Keys.pinHash] ?: return false
        val ok = PinHasher.verify(pin, hash)
        store.edit {
            if (ok) {
                it[Keys.failed] = 0
                it.remove(Keys.lockedUntil)
            } else {
                val failed = s.failedAttempts + 1
                it[Keys.failed] = failed
                val wait = PinAttemptPolicy.lockoutAfter(failed)
                if (!wait.isZero) it[Keys.lockedUntil] = now.plus(wait).epochSecond
            }
        }
        return ok
    }

    override suspend fun setBiometric(enabled: Boolean) {
        store.edit { it[Keys.biometric] = enabled && it[Keys.enabled] == true }
    }

    override suspend fun setDelay(delay: AutoLockDelay) {
        store.edit { it[Keys.delay] = delay.name }
    }

    override suspend fun setHideInRecents(hide: Boolean) {
        store.edit { it[Keys.hideInRecents] = hide }
    }

    private fun Preferences.toSettings() = AppLockSettings(
        enabled = this[Keys.enabled] ?: false,
        biometricEnabled = this[Keys.biometric] ?: false,
        delay = this[Keys.delay]?.let { runCatching { AutoLockDelay.valueOf(it) }.getOrNull() } ?: AutoLockDelay.Immediately,
        hideInRecents = this[Keys.hideInRecents] ?: true,
        failedAttempts = this[Keys.failed] ?: 0,
        lockedUntil = this[Keys.lockedUntil]?.let(Instant::ofEpochSecond),
    )
}
