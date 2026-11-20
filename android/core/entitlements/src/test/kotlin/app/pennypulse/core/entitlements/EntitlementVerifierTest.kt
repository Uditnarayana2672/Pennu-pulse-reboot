package app.pennypulse.core.entitlements

import java.io.File
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class EntitlementVerifierTest {
    private val maker = TokenMaker()
    private val verifier = EntitlementVerifier(maker.pinned)

    private fun ok(json: String) = assertIs<Verified.Ok>(verifier.verify(json)).entitlement

    private fun rejected(json: String) = assertIs<Verified.Rejected>(verifier.verify(json)).code

    @Test fun aGoodTokenIsDecoded() {
        val e = ok(maker.envelope(maker.payload(packs = """["slm_pack"]""")))
        assertEquals(SID, e.sid)
        assertEquals("pro", e.plan)
        assertEquals(setOf("slm_pack"), e.packs)
        assertEquals(3, e.matrixVersion)
        assertEquals(T0.plusDays(7), e.offlineGraceUntil)
        assertEquals(T0, e.serverTime)
        assertEquals(250, e.grants.pick("cloud_allowance")?.limit)
    }

    @Test fun aTokenSignedByAnotherKeyIsRefused() {
        assertEquals(EntitlementVerifier.BAD_SIGNATURE, rejected(maker.envelope(maker.payload(), signWith = maker.otherKey())))
    }

    @Test fun aKeyIdWeDoNotPinIsRefusedEvenWithAValidSignature() {
        assertEquals(EntitlementVerifier.UNKNOWN_KEY, rejected(maker.envelope(maker.payload(), keyId = "ent-other")))
    }

    @Test fun theConfigKeysAreNotTrustedForEntitlements() {
        // the config is signed with its own keys ("dev-1", "prod-1"); an entitlement envelope naming one is unknown here
        assertEquals(EntitlementVerifier.UNKNOWN_KEY, rejected(maker.envelope(maker.payload(), keyId = "prod-1")))
    }

    @Test fun anEditedPayloadOrSignatureIsRefused() {
        val envelope = maker.envelope(maker.payload(plan = "free"))
        val edited = Base64.getEncoder().encodeToString(maker.payload(plan = "max").toByteArray())
        assertEquals(EntitlementVerifier.BAD_SIGNATURE, rejected(envelope.replace(Regex(""""payload":"[^"]+""""), """"payload":"$edited"""")))

        val signature = Regex(""""signature":"([^"]+)"""").find(envelope)!!.groupValues[1]
        val flipped = Base64.getDecoder().decode(signature).also { it[10] = (it[10].toInt() xor 1).toByte() }
        assertEquals(EntitlementVerifier.BAD_SIGNATURE, rejected(envelope.replace(signature, Base64.getEncoder().encodeToString(flipped))))
    }

    @Test fun garbageIsMalformedNotACrash() {
        listOf("", "{}", "not json", """{"keyId":"ent-test","payload":"!!","signature":"!!"}""").forEach {
            assertTrue(rejected(it) in setOf(EntitlementVerifier.MALFORMED, EntitlementVerifier.UNKNOWN_KEY), it)
        }
    }

    @Test fun aPayloadThatIsSignedButNotATokenIsRefused() {
        assertEquals(EntitlementVerifier.BAD_PAYLOAD, rejected(maker.envelope("""{"hello":"world"}""")))
        assertEquals(
            EntitlementVerifier.BAD_PAYLOAD,
            rejected(maker.envelope(maker.payload().replace(""""serverTime":"$T0"""", """"serverTime":"yesterday""""))),
        )
    }

    @Test fun aNewerTokenVersionIsRefusedNotMisread() {
        assertEquals(EntitlementVerifier.UNSUPPORTED_VERSION, rejected(maker.envelope(maker.payload(version = 2))))
    }

    @Test fun aGrantSourceWeDoNotKnowIsSkippedAndTheRestStillApplies() {
        val grants = """[{"key":"a","source":"plan","limit":null,"validUntil":null},{"key":"b","source":"telepathy","limit":null,"validUntil":null}]"""
        val e = ok(maker.envelope(maker.payload(grants = grants)))
        assertEquals(listOf("a"), e.grants.map { it.key })
    }

    @Test fun aTokenTheRealServerCodeProducedIsAcceptedWhichProvesTheDerSignatureFormat() {
        val fixture = File("src/test/resources/fixtures/entitlement-from-server.json").readText()
        val publicKey = Regex(""""publicKey": "([^"]+)"""").find(fixture)!!.groupValues[1]
        val envelope = Regex(""""envelope": "((?:[^"\\]|\\.)*)"""").find(fixture)!!.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
        val e = (EntitlementVerifier(mapOf("ent-fixture" to publicKey)).verify(envelope) as? Verified.Ok)?.entitlement
        assertEquals("pro", e?.plan)
        assertEquals("f".repeat(64), e?.sid)
        assertEquals(setOf("slm_pack"), e?.packs)
        assertEquals(2, e?.matrixVersion)
        assertEquals(400, e?.grants?.pick("cloud_allowance")?.limit, "the override wins over the plan's 250")
        assertEquals(GrantSource.CAMPAIGN, e?.grants?.pick("sms_reader")?.source)
        assertNull(e?.grants?.pick("ads"), "a feature the plan lacks is not granted")
        assertEquals(java.time.Instant.parse("2026-11-27T10:00:00Z"), e?.offlineGraceUntil)
    }
}
