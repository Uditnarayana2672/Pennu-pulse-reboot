package app.pennypulse.core.config

import app.pennypulse.core.entitlements.AssumedCapable
import app.pennypulse.core.entitlements.EntitlementView
import app.pennypulse.core.entitlements.Grant
import app.pennypulse.core.entitlements.GrantSource
import app.pennypulse.core.entitlements.Standing
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Test

/**
 * P14 part D, S8-C4: moving `voice_local` from everyone to the pack only, and back, is a config change and nothing else.
 * The real test-channel matrix (config/source/test.json) is signed as it is, then with only `features.voice_local` changed.
 * The same gate object answers differently after each refresh, with no restart and no code change. The server half (the plan
 * matrix in the database) is server/supabase/tests/part_p14a.test.sql.
 */
class VoiceLocalSwitchProofTest {
    private val kit = TestKit()
    private val clock = Clock.fixed(Instant.parse("2026-12-02T10:00:00Z"), ZoneOffset.UTC)
    private var who: EntitlementView = EntitlementView.NONE

    @After fun cleanUp() = kit.close()

    private val testMatrix: JsonObject =
        Json.parseToJsonElement(File("../../../config/source/test.json").readText()).jsonObject.getValue("features").jsonObject

    private fun matrix(voiceLocal: List<String>) =
        JsonObject(testMatrix + (FeatureKeys.VOICE_LOCAL to JsonArray(voiceLocal.map(::JsonPrimitive)))).toString()

    private fun current(
        plan: String,
        packs: Set<String>,
        vararg grants: Grant,
    ) = EntitlementView(Standing.CURRENT, plan, packs, grants.toList(), 2, null)

    private val freeToken = current("free", emptySet(), Grant(FeatureKeys.CHAT_LOGGING, GrantSource.PLAN, null, null))
    private val packToken =
        current("free", setOf("slm_pack"), Grant(FeatureKeys.VOICE_LOCAL, GrantSource.PACK, null, null))

    @Test fun voiceLocalEveryoneToPackOnlyAndBackNeedsOnlyAConfigChange() = runTest {
        val repo = kit.repository()
        val gate = ConfigFeatureGate(repo, { who }, { null }, AssumedCapable, clock)

        // Today (test matrix, everyone). Signed out the Free plan of the config decides; signed in the token does.
        repo.accept(kit.signedConfig(2, features = matrix(listOf("free"))))
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.VOICE_LOCAL), "signed out, everyone")
        who = current("free", emptySet(), Grant(FeatureKeys.VOICE_LOCAL, GrantSource.PLAN, null, null))
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.VOICE_LOCAL), "signed in Free, the server's token lists it")

        // Pack only: the config is signed again with one key changed. The server's token for a Free person no longer lists it.
        repo.accept(kit.signedConfig(3, features = matrix(listOf("slm_pack"))))
        who = EntitlementView.NONE
        assertEquals(GateDecision.Locked, gate.canUse(FeatureKeys.VOICE_LOCAL), "signed out, pack only: locked")
        who = freeToken
        assertEquals(GateDecision.Locked, gate.canUse(FeatureKeys.VOICE_LOCAL), "signed in Free, no pack: locked")
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.CHAT_LOGGING), "nothing else moved")
        who = packToken
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.VOICE_LOCAL), "the pack keeps it")

        // And back to everyone, again only by config.
        repo.accept(kit.signedConfig(4, features = matrix(listOf("free"))))
        who = EntitlementView.NONE
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.VOICE_LOCAL))
    }
}
