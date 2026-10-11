package app.pennypulse.domain.lock

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** How long the app may sit in the background before it asks for the PIN again (S-SE-9). */
enum class AutoLockDelay(val seconds: Long, val label: String) {
    Immediately(0, "Immediately"),
    After30Seconds(30, "After 30 seconds"),
    After1Minute(60, "After 1 minute"),
    After5Minutes(300, "After 5 minutes"),
}

data class AppLockSettings(
    val enabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val delay: AutoLockDelay = AutoLockDelay.Immediately,
    /** Hide the app's content in the recents preview (FLAG_SECURE). */
    val hideInRecents: Boolean = true,
    val failedAttempts: Int = 0,
    val lockedUntil: Instant? = null,
)

object LockPolicy {
    /**
     * S-ON-8: enforced on cold start and on return to the foreground after the timeout.
     * [backgroundedAt] is null on a cold start. A clock that moved backwards locks, never unlocks.
     */
    fun shouldLock(settings: AppLockSettings, backgroundedAt: Instant?, now: Instant): Boolean {
        if (!settings.enabled) return false
        if (backgroundedAt == null) return true
        if (now.isBefore(backgroundedAt)) return true
        return Duration.between(backgroundedAt, now).seconds >= settings.delay.seconds
    }
}

/** Brute-force throttle: five wrong PINs, then 30 s, doubling each further miss up to 15 minutes. */
object PinAttemptPolicy {
    const val FREE_ATTEMPTS = 5
    private const val BASE_SECONDS = 30L
    private const val MAX_SECONDS = 900L

    fun lockoutAfter(failedAttempts: Int): Duration {
        if (failedAttempts < FREE_ATTEMPTS) return Duration.ZERO
        val doublings = (failedAttempts - FREE_ATTEMPTS).coerceAtMost(10)
        return Duration.ofSeconds(minOf(BASE_SECONDS shl doublings, MAX_SECONDS))
    }

    fun remaining(settings: AppLockSettings, now: Instant): Duration {
        val until = settings.lockedUntil ?: return Duration.ZERO
        return if (now.isBefore(until)) Duration.between(now, until) else Duration.ZERO
    }
}

/** PBKDF2-HMAC-SHA256 PIN hashing. Only the hash is ever stored, never the PIN. */
object PinHasher {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 8
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    fun isValidPin(pin: String) = pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }

    fun hash(pin: String, salt: ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes), iterations: Int = ITERATIONS): String {
        require(isValidPin(pin)) { "PIN must be $MIN_LENGTH-$MAX_LENGTH digits" }
        val enc = Base64.getEncoder()
        return "pbkdf2-sha256\$$iterations\$${enc.encodeToString(salt)}\$${enc.encodeToString(derive(pin, salt, iterations))}"
    }

    fun verify(pin: String, stored: String): Boolean {
        val parts = stored.split('$')
        if (parts.size != 4 || parts[0] != "pbkdf2-sha256") return false
        val dec = Base64.getDecoder()
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = runCatching { dec.decode(parts[2]) }.getOrNull() ?: return false
        val expected = runCatching { dec.decode(parts[3]) }.getOrNull() ?: return false
        if (pin.isEmpty()) return false
        return MessageDigest.isEqual(derive(pin, salt, iterations), expected)
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance(
            "PBKDF2WithHmacSHA256",
        ).generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)).encoded
}
