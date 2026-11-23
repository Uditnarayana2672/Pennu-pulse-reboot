package app.pennypulse.core.billing

import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.HttpReply
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.config.GateConfig
import app.pennypulse.core.config.GateResolver
import app.pennypulse.core.entitlements.Entitlement
import app.pennypulse.core.entitlements.EntitlementRepository
import app.pennypulse.core.entitlements.EntitlementStore
import app.pennypulse.core.entitlements.EntitlementVerifier
import app.pennypulse.core.entitlements.Monotonic
import app.pennypulse.core.entitlements.StoredEntitlement
import app.pennypulse.core.entitlements.TimeAnchor
import app.pennypulse.core.entitlements.TrustedTime
import app.pennypulse.core.entitlements.Usage
import app.pennypulse.core.entitlements.UsageTracker
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * P14 part D1, S8-C5: a bought pack is found again after a reinstall, without Penny Pulse knowing who the person is.
 * Real [BillingService], real [EntitlementRepository] (signature checked), real [GateResolver] on a matrix where `voice_local` is
 * pack-only. Only Play and the server are scripted. A new phone, a cleared app and a new install all look the same here:
 * empty store, nobody signed in. (What the Voice model screen does with Allowed / Locked is `VoiceInstallerTest`'s offer table.)
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReinstallRestoreTest {
    private val now: Instant = Instant.parse("2026-12-02T10:00:00Z")
    private val sidB = "b".repeat(SID.length)
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val b64 = Base64.getEncoder()
    private val activity = android.app.Activity()

    /** The test matrix with `voice_local` and the model it needs on the pack only (what "pack only later" publishes). */
    private val packOnly = mapOf(
        FeatureKeys.VOICE_LOCAL to listOf("slm_pack"),
        FeatureKeys.SLM_LOGGING to listOf("slm_pack"),
    )

    /** One install of the app: a store, an entitlement repository, billing and a gate over them. */
    private inner class Install(signedIn: AuthState) {
        val auth = FakeAuth(signedIn)
        val http = ScriptedHttp()
        val gateway = FakeGateway()
        private val store = EmptyStore()
        private val mono = object : Monotonic {
            override fun elapsedMillis() = 1_000L

            override fun bootId() = "boot"
        }
        private val time = TrustedTime(Clock.fixed(now, ZoneOffset.UTC), mono, TimeAnchor.NONE) {}
        val repo = EntitlementRepository(
            EntitlementVerifier(mapOf("ent-test" to b64.encodeToString(keys.public.encoded))),
            store,
            ServerClient(CONFIG, http, auth),
            auth,
            time,
            UsageTracker(null) {},
            null as Entitlement?,
        )
        val gate = FeatureGate { key ->
            GateResolver.resolve(key, GateConfig(emptyMap(), packOnly, emptyMap()), repo.view(), null, true, LocalDate.of(2026, 12, 2))
        }

        fun billing(scope: kotlinx.coroutines.CoroutineScope) =
            BillingService(gateway, auth, ServerClient(CONFIG, http, auth), repo, gate, FakePrefs(), FakeIntegrity(), scope)
    }

    private class EmptyStore : EntitlementStore {
        override suspend fun read() = StoredEntitlement(null, TimeAnchor.NONE, null)

        override suspend fun writeToken(tokenJson: String?) = Unit

        override suspend fun writeAnchor(anchor: TimeAnchor) = Unit

        override suspend fun writeUsage(usage: Usage?) = Unit

        override suspend fun clear() = Unit
    }

    /** What billing-verify answers for [sid]: the signed token (with the pack only when the server found it) and the per-item status. */
    private fun verified(sid: String, status: String, withPack: Boolean): HttpReply {
        val grants = buildString {
            append("""[{"key":"cloud_allowance","source":"plan","limit":10,"validUntil":null}""")
            if (withPack) {
                append(",")
                append("""{"key":"slm_logging","source":"pack","limit":null,"validUntil":null},""")
                append("""{"key":"voice_local","source":"pack","limit":null,"validUntil":null}""")
            }
            append("]")
        }
        val payload = """{"v":1,"sid":"$sid","plan":"free","packs":${if (withPack) """["slm_pack"]""" else "[]"},"grants":$grants,""" +
            """"matrixVersion":2,"validUntil":null,"offlineGraceUntil":"${now.plusSeconds(WEEK)}","serverTime":"$now"}"""
        val bytes = payload.toByteArray()
        val sig = Signature.getInstance(EntitlementVerifier.ALGORITHM).run {
            initSign(keys.private)
            update(bytes)
            sign()
        }
        val envelope = """{"keyId":"ent-test","payload":"${b64.encodeToString(bytes)}","signature":"${b64.encodeToString(sig)}"}"""
        return HttpReply(200, """{"results":[{"productId":"slm_pack","status":"$status"}],"entitlement":$envelope,"serverTime":"$now"}""")
    }

    @Test fun packBoughtThenAppDataClearedThenSameAccountSignsInAndRestoreAllowsVoiceWithNoPurchase() = runTest(UnconfinedTestDispatcher()) {
        // First install, sid A: the pack is bought; the server confirms it and the gate opens.
        val first = Install(AuthState.SignedIn(SID, null))
        val firstBilling = first.billing(backgroundScope).also { it.start() }
        assertEquals(GateDecision.Locked, first.gate.canUse(FeatureKeys.VOICE_LOCAL), "pack-only matrix: locked before buying")
        first.http.enqueue(verified(SID, "ok", withPack = true))
        assertEquals(BuyStart.Started, firstBilling.buy(activity, Product.SLM_PACK))
        first.gateway.deliver(update(purchased(Product.SLM_PACK, "tok-pack")))
        assertEquals(GateDecision.Allowed, first.gate.canUse(FeatureKeys.VOICE_LOCAL))
        assertEquals(listOf(SID), first.gateway.launches.map { it.accountId }, "Play got only the scrambled id as the account")

        // Reinstall: everything local is gone. Nobody is signed in, so Penny Pulse cannot know the pack exists.
        val second = Install(AuthState.SignedOut)
        val secondBilling = second.billing(backgroundScope).also { it.start() }
        second.gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.SLM_PACK, "tok-pack", acknowledged = true)))
        assertEquals(GateDecision.Locked, second.gate.canUse(FeatureKeys.VOICE_LOCAL), "after a reinstall and before signing in")

        // The same Google account signs in again (same sid): start() restores by itself, and the button does the same.
        second.http.enqueue(verified(SID, "ok", withPack = true), verified(SID, "ok", withPack = true))
        second.auth.set(AuthState.SignedIn(SID, null))
        assertEquals(GateDecision.Allowed, second.gate.canUse(FeatureKeys.VOICE_LOCAL), "the sign-in restore found the pack")
        assertEquals(RestoreOutcome.Restored(1), secondBilling.restore())
        assertEquals(GateDecision.Allowed, second.gate.canUse(FeatureKeys.VOICE_LOCAL))
        assertEquals(GateDecision.Allowed, second.gate.canUse(FeatureKeys.SLM_LOGGING), "the one pack opens both")
        assertTrue(second.gateway.launches.isEmpty(), "no purchase sheet, no second charge")
        assertTrue(second.http.sent.all { it.url.endsWith("/billing-verify") }, "the server was asked only to check the purchase")
        assertTrue(second.http.sent.first().body.contains("tok-pack"))
        assertTrue(second.http.sent.none { it.body.contains("@") }, "no name or email goes to the server")
    }

    @Test fun neverSignedInAfterReinstallStaysLockedAndRestoreAsksForSignIn() = runTest(UnconfinedTestDispatcher()) {
        val install = Install(AuthState.SignedOut)
        val billing = install.billing(backgroundScope).also { it.start() }
        install.gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.SLM_PACK, "tok-pack", acknowledged = true)))

        assertEquals(RestoreOutcome.NeedsSignIn, billing.restore(), "the Restore purchase button asks for sign-in first")
        assertEquals(BuyStart.NeedsSignIn, billing.buy(activity, Product.SLM_PACK))
        assertEquals(GateDecision.Locked, install.gate.canUse(FeatureKeys.VOICE_LOCAL))
        assertTrue(install.http.sent.isEmpty() && install.gateway.launches.isEmpty() && install.gateway.ownedCalls == 0, "nothing left the phone")
    }

    @Test fun aDifferentAccountIsToldAccountMismatchAndStaysLocked() = runTest(UnconfinedTestDispatcher()) {
        val install = Install(AuthState.SignedOut)
        val billing = install.billing(backgroundScope).also { it.start() }
        // Play still lists the pack, but it was bought with sid A's scrambled id; the person signs in as sid B.
        install.gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.SLM_PACK, "tok-pack", acknowledged = true)))
        install.http.enqueue(verified(sidB, "account_mismatch", withPack = false), verified(sidB, "account_mismatch", withPack = false))
        install.auth.set(AuthState.SignedIn(sidB, null))

        assertEquals(RestoreOutcome.NothingToRestore, billing.restore())
        assertEquals(GateDecision.Locked, install.gate.canUse(FeatureKeys.VOICE_LOCAL))
        assertEquals(GateDecision.Locked, install.gate.canUse(FeatureKeys.SLM_LOGGING))
        assertTrue(install.gateway.launches.isEmpty())
    }

    private companion object {
        const val WEEK = 7L * 24 * 3600
    }
}
