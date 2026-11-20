package app.pennypulse.core.entitlements

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface Verified {
    data class Ok(val entitlement: Entitlement) : Verified

    /** [code] is a stable reason, safe to log. */
    data class Rejected(val code: String) : Verified
}

/**
 * Checks a server-signed entitlement token against the public keys pinned in the app (S6-C6): the signature over the
 * exact payload bytes first, only then decode. Same envelope and algorithm as the signed config, its own keys ("ent-").
 * Never throws; a failure is a code, never the payload.
 */
class EntitlementVerifier(private val pinnedKeys: Map<String, String>) {
    @Serializable
    private data class Envelope(val keyId: String, val payload: String, val signature: String)

    @Serializable
    private data class GrantDto(val key: String, val source: String, val limit: Int? = null, val validUntil: String? = null)

    @Serializable
    private data class PayloadDto(
        val v: Int,
        val sid: String,
        val plan: String,
        val packs: List<String> = emptyList(),
        val grants: List<GrantDto> = emptyList(),
        val matrixVersion: Int,
        val validUntil: String? = null,
        val offlineGraceUntil: String,
        val serverTime: String,
    )

    fun verify(envelopeJson: String): Verified {
        val envelope = try {
            JSON.decodeFromString(Envelope.serializer(), envelopeJson)
        } catch (_: SerializationException) {
            return Verified.Rejected(MALFORMED)
        } catch (_: IllegalArgumentException) {
            return Verified.Rejected(MALFORMED)
        }
        val pinned = pinnedKeys[envelope.keyId] ?: return Verified.Rejected(UNKNOWN_KEY)
        val payloadBytes: ByteArray
        val signature: ByteArray
        try {
            payloadBytes = Base64.getDecoder().decode(envelope.payload)
            signature = Base64.getDecoder().decode(envelope.signature)
        } catch (_: IllegalArgumentException) {
            return Verified.Rejected(MALFORMED)
        }
        if (!signatureMatches(pinned, payloadBytes, signature)) return Verified.Rejected(BAD_SIGNATURE)
        return decode(payloadBytes)
    }

    private fun decode(bytes: ByteArray): Verified {
        val dto = try {
            JSON.decodeFromString(PayloadDto.serializer(), bytes.decodeToString())
        } catch (_: SerializationException) {
            return Verified.Rejected(BAD_PAYLOAD)
        } catch (_: IllegalArgumentException) {
            return Verified.Rejected(BAD_PAYLOAD)
        }
        if (dto.v != SUPPORTED_VERSION) return Verified.Rejected(UNSUPPORTED_VERSION)
        return try {
            Verified.Ok(
                Entitlement(
                    sid = dto.sid,
                    plan = dto.plan,
                    packs = dto.packs.toSet(),
                    // A grant source this app does not know is skipped, never a crash (forward compatibility).
                    grants = dto.grants.mapNotNull { g ->
                        val source = GrantSource.entries.firstOrNull { it.name.equals(g.source, ignoreCase = true) } ?: return@mapNotNull null
                        Grant(g.key, source, g.limit, g.validUntil?.let(Instant::parse))
                    },
                    matrixVersion = dto.matrixVersion,
                    validUntil = dto.validUntil?.let(Instant::parse),
                    offlineGraceUntil = Instant.parse(dto.offlineGraceUntil),
                    serverTime = Instant.parse(dto.serverTime),
                ),
            )
        } catch (_: DateTimeParseException) {
            Verified.Rejected(BAD_PAYLOAD)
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

    companion object {
        const val MALFORMED = "entitlement_malformed"
        const val UNKNOWN_KEY = "entitlement_unknown_key"
        const val BAD_SIGNATURE = "entitlement_bad_signature"
        const val BAD_PAYLOAD = "entitlement_bad_payload"
        const val UNSUPPORTED_VERSION = "entitlement_unsupported_version"
        private const val SUPPORTED_VERSION = 1

        /** ECDSA P-256 with SHA-256, DER signature: what Android and the server both speak (like the signed config). */
        const val ALGORITHM = "SHA256withECDSA"
        private val JSON = Json { ignoreUnknownKeys = true }
    }
}
