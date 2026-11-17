package app.pennypulse.formats

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Written from LLD 05 §5 and the P9 part B list, not from the verifier's code. */
class ConfigVerifierTest {
    private val b64 = Base64.getEncoder()
    private val dev = newKey()
    private val other = newKey()
    private val verifier = ConfigVerifier(mapOf("dev-1" to dev.second))

    private fun newKey() = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair().let { it to b64.encodeToString(it.public.encoded) }
    }

    private fun sign(json: String, key: Pair<java.security.KeyPair, String> = dev, keyId: String = "dev-1"): String {
        val bytes = json.toByteArray()
        val sig = Signature.getInstance("SHA256withECDSA").run {
            initSign(key.first.private)
            update(bytes)
            sign()
        }
        return """{"keyId":"$keyId","payload":"${b64.encodeToString(bytes)}","signature":"${b64.encodeToString(sig)}"}"""
    }

    private val payload = """
        {"meta":{"schemaVersion":1,"configVersion":3,"channel":"test","issuedAt":"2026-11-17T00:00:00Z"},
         "killSwitches":{"tips":true},
         "features":{"insights":["free"],"tips":["free"]},
         "limits":{"anything":5}}
    """.trimIndent()

    private fun code(result: PennyResult<VerifiedConfig>) = ((assertIs<PennyResult.Err>(result)).error as PennyError.Unexpected).code

    @Test fun validFileIsAccepted() {
        val ok = assertIs<PennyResult.Ok<VerifiedConfig>>(verifier.verify(sign(payload))).value
        assertEquals(3, ok.configVersion)
        assertEquals(true, ok.payload.killSwitches["tips"])
        assertEquals(listOf("free"), ok.payload.features["insights"])
    }

    @Test fun oneFlippedPayloadByteIsRejected() {
        val envelope = FormatJson.decodeFromString(ConfigEnvelope.serializer(), sign(payload))
        val bytes = Base64.getDecoder().decode(envelope.payload).also { it[20] = (it[20].toInt() xor 1).toByte() }
        val tampered = envelope.copy(payload = b64.encodeToString(bytes))
        assertEquals(ConfigErrors.BAD_SIGNATURE, code(verifier.verify(FormatJson.encodeToString(ConfigEnvelope.serializer(), tampered))))
    }

    @Test fun unknownKeyIdIsRejected() {
        assertEquals(ConfigErrors.UNKNOWN_KEY, code(verifier.verify(sign(payload, keyId = "nobody"))))
    }

    @Test fun signatureFromADifferentKeyIsRejected() {
        assertEquals(ConfigErrors.BAD_SIGNATURE, code(verifier.verify(sign(payload, key = other))))
    }

    @Test fun malformedJsonIsRejectedWithoutThrowing() {
        assertEquals(ConfigErrors.MALFORMED, code(verifier.verify("{nope")))
        assertEquals(ConfigErrors.MALFORMED, code(verifier.verify("""{"keyId":"dev-1","payload":"!!","signature":"!!"}""")))
        assertEquals(ConfigErrors.BAD_SIGNATURE, code(ConfigVerifier(mapOf("dev-1" to "not a key")).verify(sign(payload))))
        assertEquals(ConfigErrors.MALFORMED, code(verifier.verify(sign("not json"))))
    }

    @Test fun unknownSectionsAndFieldsAreIgnored() {
        val json = payload.dropLast(1) + ""","brandNewSection":{"x":1},"campaigns":[{"id":"c1"}]}"""
        val ok = assertIs<PennyResult.Ok<VerifiedConfig>>(verifier.verify(sign(json))).value
        assertTrue(ok.payload.campaigns != null)
    }

    @Test fun unknownFeatureKeysAreIgnored() {
        val json = """{"meta":{"schemaVersion":1,"configVersion":1,"channel":"prod","issuedAt":"x"},
            "killSwitches":{"hologram":true},"features":{"hologram":["free"],"insights":["free"]}}"""
        val ok = assertIs<PennyResult.Ok<VerifiedConfig>>(verifier.verify(sign(json))).value
        assertEquals(setOf("insights"), ok.payload.features.keys)
        assertTrue(ok.payload.killSwitches.isEmpty())
    }

    @Test fun aBrokenSectionIsSkippedAndTheRestApplies() {
        val json = """{"meta":{"schemaVersion":1,"configVersion":2,"channel":"test","issuedAt":"x"},
            "killSwitches":"oops","features":{"tips":["free"]}}"""
        val ok = assertIs<PennyResult.Ok<VerifiedConfig>>(verifier.verify(sign(json))).value
        assertTrue(ok.payload.killSwitches.isEmpty())
        assertEquals(listOf("free"), ok.payload.features["tips"])
    }

    @Test fun badOrMissingMetaRejectsTheWholeFile() {
        for (meta in listOf(
            "",
            """"meta":{"schemaVersion":1,"configVersion":0,"channel":"test","issuedAt":"x"},""",
            """"meta":{"schemaVersion":1,"configVersion":1,"channel":"beta","issuedAt":"x"},""",
        )) {
            val json = "{$meta\"features\":{}}"
            assertEquals(ConfigErrors.BAD_META, code(verifier.verify(sign(json))))
        }
    }

    @Test fun payloadIsNeverInTheError() {
        val error = (verifier.verify(sign(payload, key = other)) as PennyResult.Err).error
        assertFalse(error.toString().contains("tips"))
    }
}
