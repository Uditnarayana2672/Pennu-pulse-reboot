package app.pennypulse.core.config

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.pennypulse.formats.ConfigVerifier
import java.io.File
import java.nio.file.Files
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** A signing key and a way to make signed files, standing in for the real tool. Private keys here are throwaway. */
class TestKit {
    val dir: File = Files.createTempDirectory("config-test").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val b64 = Base64.getEncoder()
    val key: KeyPair = newKey()
    val otherKey: KeyPair = newKey()
    val logs = mutableListOf<String>()
    val log = ConfigLog { logs += it }
    val verifier = ConfigVerifier(mapOf("k1" to b64.encodeToString(key.public.encoded)))
    val state = ConfigState(PreferenceDataStoreFactory.create(scope = scope) { File(dir, "state.preferences_pb") })
    val cache = ConfigCache(File(dir, "config"))
    val clock: Clock = Clock.fixed(Instant.parse("2026-11-17T10:00:00Z"), ZoneOffset.UTC)

    private fun newKey() = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }

    fun payload(version: Long, channel: String = "test", killSwitches: String = "{}", features: String = FREE_FOR_ALL) =
        """{"meta":{"schemaVersion":1,"configVersion":$version,"channel":"$channel","issuedAt":"2026-11-17T00:00:00Z"},""" +
            """"killSwitches":$killSwitches,"features":$features}"""

    fun signed(json: String, signer: KeyPair = key, keyId: String = "k1"): String {
        val bytes = json.toByteArray()
        val sig = Signature.getInstance("SHA256withECDSA").run {
            initSign(signer.private)
            update(bytes)
            sign()
        }
        return """{"keyId":"$keyId","payload":"${b64.encodeToString(bytes)}","signature":"${b64.encodeToString(sig)}"}"""
    }

    fun signedConfig(version: Long, channel: String = "test", killSwitches: String = "{}", features: String = FREE_FOR_ALL) =
        signed(payload(version, channel, killSwitches, features))

    fun repository(bundledVersion: Long? = 1, channel: String = "test"): ConfigRepository {
        val bundled = bundledVersion?.let { signedConfig(it, channel) }
        return ConfigRepository(verifier, cache, state, { bundled }, channel, log)
    }

    fun close() {
        scope.cancel()
        dir.deleteRecursively()
    }

    companion object {
        const val FREE_FOR_ALL =
            """{"insights":["free"],"tips":["free"],"learn":["free"],"ads":["free"],"mistake_check":["free"]}"""
    }
}
