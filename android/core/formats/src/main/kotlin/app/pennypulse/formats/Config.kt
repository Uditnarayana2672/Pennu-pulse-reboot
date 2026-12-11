package app.pennypulse.formats

import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

/** The signed file as published: the payload bytes (base64) and an ECDSA P-256 / SHA-256 signature (base64, DER). */
@Serializable
data class ConfigEnvelope(val keyId: String, val payload: String, val signature: String)

@Serializable
data class ConfigMeta(val schemaVersion: Int, val configVersion: Long, val channel: String, val issuedAt: String)

/** One feature in one plan: on or off, and a monthly limit when it has one (docs/formats/config.md, "plans"). */
@Serializable
data class PlanFeatureCell(val key: String, val enabled: Boolean, val limit: Int? = null)

@Serializable
data class PlanDef(val id: String, val kind: String = "plan", val order: Int = 0, val features: List<PlanFeatureCell> = emptyList())

/** A version of the plan matrix with the date it takes effect. Payers keep the version they paid for until renewal (S6-C8). */
@Serializable
data class PlanVersion(val version: Int, val effectiveFrom: String = "", val plans: List<PlanDef> = emptyList())

/** The plan matrix as the admin set it, for the plans screen (S6-C12). [order] is the row order; [versions] always holds [currentVersion]. */
@Serializable
data class PlansSection(val currentVersion: Int, val order: List<String> = emptyList(), val versions: List<PlanVersion> = emptyList())

/**
 * What the file says (LLD 05 §5). Sections after [limits] are carried but unused until later steps.
 * [features] maps a feature key to the plans that include it; in step 3 every key lists "free".
 */
@Serializable
data class ConfigPayload(
    val meta: ConfigMeta,
    val killSwitches: Map<String, Boolean> = emptyMap(),
    val features: Map<String, List<String>> = emptyMap(),
    val limits: Map<String, JsonElement> = emptyMap(),
    val campaigns: JsonElement? = null,
    val content: JsonElement? = null,
    val workflows: JsonElement? = null,
    /** Playbooks, workflow format v2 (P16a part D). A phone from before v2 ignores the key and keeps the v1 files in [workflows]. */
    val playbooks: JsonElement? = null,
    val smsTemplates: JsonElement? = null,
    val ads: JsonElement? = null,
    val cfoPacks: JsonElement? = null,
    val models: JsonElement? = null,
    val plans: PlansSection? = null,
    val modelPolicy: Map<String, Map<String, List<String>>> = emptyMap(),
    /** The spending behaviour engine's thresholds (LLD 23, P17). Read leniently by the phone: a bad value keeps its default. */
    val behaviour: JsonElement? = null,
    /** The affordability engine's numbers (LLD 24 §10, P19). Optional and read leniently, like [behaviour]. */
    val afford: JsonElement? = null,
    /** Penny's voice: banned phrases, exemplars, lengths and the playbook to shape table (LLD 24 §21.15, P19 part E). Read leniently. */
    val voice: JsonElement? = null,
)

/** A config whose signature checked out and whose sections were validated. [payloadBytes] are the exact signed bytes. */
class VerifiedConfig(val keyId: String, val payload: ConfigPayload, val payloadBytes: ByteArray) {
    val configVersion: Long get() = payload.meta.configVersion
}

object ConfigErrors {
    const val MALFORMED = "config_malformed"
    const val UNKNOWN_KEY = "config_unknown_key"
    const val BAD_SIGNATURE = "config_bad_signature"
    const val BAD_META = "config_bad_meta"
}

/** Turns payload bytes into a [ConfigPayload], skipping any section that fails validation (P9-C6). */
object ConfigPayloadParser {
    private val channels = setOf("test", "prod")

    fun parse(bytes: ByteArray): PennyResult<ConfigPayload> {
        val root = try {
            FormatJson.parseToJsonElement(bytes.decodeToString()).jsonObject
        } catch (_: SerializationException) {
            return err(ConfigErrors.MALFORMED)
        } catch (_: IllegalArgumentException) {
            return err(ConfigErrors.MALFORMED)
        }
        val meta = section<ConfigMeta>(root, "meta")
        if (meta == null || meta.schemaVersion < 1 || meta.configVersion < 1 || meta.channel !in channels) return err(ConfigErrors.BAD_META)
        val known = FeatureKeys.ALL.toSet()
        return PennyResult.Ok(
            ConfigPayload(
                meta = meta,
                killSwitches = section<Map<String, Boolean>>(root, "killSwitches").orEmpty().filterKeys { it in known },
                features = section<Map<String, List<String>>>(root, "features").orEmpty().filterKeys { it in known },
                limits = section<Map<String, JsonElement>>(root, "limits").orEmpty(),
                campaigns = root["campaigns"],
                content = root["content"],
                workflows = root["workflows"],
                playbooks = root["playbooks"],
                smsTemplates = root["smsTemplates"],
                ads = root["ads"],
                cfoPacks = root["cfoPacks"],
                models = root["models"],
                behaviour = root["behaviour"],
                afford = root["afford"],
                voice = root["voice"],
                modelPolicy = section<Map<String, Map<String, List<String>>>>(root, "modelPolicy").orEmpty(),
                // A plans section whose current version is missing would show nothing true, so it is skipped (P9-C6).
                plans = section<PlansSection>(root, "plans")?.takeIf { p -> p.versions.any { it.version == p.currentVersion } },
            ),
        )
    }

    private inline fun <reified T> section(root: JsonObject, name: String): T? {
        val element = root[name] ?: return null
        return try {
            FormatJson.decodeFromJsonElement<T>(element)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun err(code: String) = PennyResult.Err(PennyError.Unexpected(code))
}

/**
 * Checks a downloaded file against the public keys pinned in the app. Order matters: signature over the exact
 * payload bytes first, only then decode (P9 part B). Never throws; every failure is a code, never the payload.
 */
class ConfigVerifier(private val pinnedKeys: Map<String, String>) {
    fun verify(envelopeJson: String): PennyResult<VerifiedConfig> {
        val envelope = try {
            FormatJson.decodeFromString(ConfigEnvelope.serializer(), envelopeJson)
        } catch (_: SerializationException) {
            return err(ConfigErrors.MALFORMED)
        } catch (_: IllegalArgumentException) {
            return err(ConfigErrors.MALFORMED)
        }
        val pinned = pinnedKeys[envelope.keyId] ?: return err(ConfigErrors.UNKNOWN_KEY)
        val payloadBytes: ByteArray
        val signature: ByteArray
        try {
            payloadBytes = Base64.getDecoder().decode(envelope.payload)
            signature = Base64.getDecoder().decode(envelope.signature)
        } catch (_: IllegalArgumentException) {
            return err(ConfigErrors.MALFORMED)
        }
        if (!signatureMatches(pinned, payloadBytes, signature)) return err(ConfigErrors.BAD_SIGNATURE)
        return when (val parsed = ConfigPayloadParser.parse(payloadBytes)) {
            is PennyResult.Ok -> PennyResult.Ok(VerifiedConfig(envelope.keyId, parsed.value, payloadBytes))
            is PennyResult.Err -> parsed
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun signatureMatches(publicKeyBase64: String, payload: ByteArray, signature: ByteArray): Boolean = try {
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64)))
        Signature.getInstance(ALGORITHM).run {
            initVerify(key)
            update(payload)
            verify(signature)
        }
    } catch (_: Exception) {
        false
    }

    private fun err(code: String) = PennyResult.Err(PennyError.Unexpected(code))

    companion object {
        /** ECDSA P-256 with SHA-256; Ed25519 is only built into Android from API 33 (P9-C3). */
        const val ALGORITHM = "SHA256withECDSA"
    }
}
