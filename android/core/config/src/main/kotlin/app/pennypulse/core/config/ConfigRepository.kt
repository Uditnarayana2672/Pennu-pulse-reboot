package app.pennypulse.core.config

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.ConfigPayload
import app.pennypulse.formats.ConfigVerifier
import app.pennypulse.formats.VerifiedConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun interface ConfigLog {
    /** Only codes and the config version, never the payload. */
    fun log(message: String)
}

sealed interface Accepted {
    data class Applied(val version: Long) : Accepted

    /** [code] is a stable, redacted reason, safe to log. */
    data class Rejected(val code: String) : Accepted
}

/**
 * The config the app is using now: the newest valid one among the cache and the bundled copy (P9-C5).
 * Every file, cached or downloaded, goes through the same verifier. Bad input never replaces a good config.
 */
class ConfigRepository(
    private val verifier: ConfigVerifier,
    private val cache: ConfigCache,
    private val state: ConfigState,
    private val bundled: () -> String?,
    private val channel: String,
    private val log: ConfigLog,
) {
    /** The start-up run and the periodic run can overlap; the newer-than-cached check and the swap must not interleave. */
    private val lock = Mutex()
    private val current = MutableStateFlow(load())
    val config: StateFlow<VerifiedConfig> = current.asStateFlow()

    fun now(): VerifiedConfig = current.value

    /** A downloaded file: verify, right channel, strictly newer (P9-C7), then swap and publish. */
    suspend fun accept(envelopeJson: String): Accepted = lock.withLock { acceptLocked(envelopeJson) }

    private suspend fun acceptLocked(envelopeJson: String): Accepted {
        val verified = when (val result = verifier.verify(envelopeJson)) {
            is PennyResult.Ok -> result.value
            is PennyResult.Err -> return reject((result.error as PennyError.Unexpected).code)
        }
        if (verified.payload.meta.channel != channel) return reject(WRONG_CHANNEL)
        val highest = maxOf(state.version(), current.value.configVersion)
        if (verified.configVersion <= highest) return reject(NOT_NEWER)
        cache.swap(envelopeJson)
        state.accepted(verified.configVersion, etag = null)
        current.value = verified
        log.log("config applied v=${verified.configVersion}")
        return Accepted.Applied(verified.configVersion)
    }

    private fun reject(code: String): Accepted.Rejected {
        log.log("config rejected code=$code")
        return Accepted.Rejected(code)
    }

    private fun valid(envelopeJson: String?): VerifiedConfig? {
        val result = envelopeJson?.let(verifier::verify) as? PennyResult.Ok ?: return null
        return result.value.takeIf { it.payload.meta.channel == channel }
    }

    private fun load(): VerifiedConfig {
        val candidates = listOf(cache.readCurrent(), cache.readPrevious(), bundled()).mapNotNull(::valid)
        return candidates.maxByOrNull { it.configVersion } ?: EMPTY
    }

    companion object {
        const val WRONG_CHANNEL = "config_wrong_channel"
        const val NOT_NEWER = "config_not_newer"

        /** Used only if even the bundled copy is unreadable: nothing enabled, nothing killed. Always-on keys still work. */
        val EMPTY = VerifiedConfig(
            keyId = "none",
            payload = ConfigPayload(meta = app.pennypulse.formats.ConfigMeta(1, 0, "none", "")),
            payloadBytes = ByteArray(0),
        )
    }
}
