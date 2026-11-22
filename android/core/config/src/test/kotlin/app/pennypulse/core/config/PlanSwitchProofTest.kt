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
 * P13 part J4, S7-C14: moving `workflows` to Pro-only is a config change and nothing else. The real test-channel matrix
 * (config/source/test.json) is signed as it is, then again with only `features.workflows` changed. The same gate object, with no
 * restart and no code change, locks Free after the refresh, while a Pro token that grants the key keeps it. What a lock does
 * downstream is proven by WorkflowRunnerTest.aLockedWorkflowStopsAndRunsNothing (Stopped(Locked("workflows")), nothing runs) and
 * ChatViewModelTest.aLockedFeatureNoteNamesTheFeature (the chat names the feature and the plans). The server half (the plan
 * matrix in the database) is server/supabase/tests/part_p13j.test.sql.
 */
class PlanSwitchProofTest {
    private val kit = TestKit()
    private val clock = Clock.fixed(Instant.parse("2026-11-22T10:00:00Z"), ZoneOffset.UTC)
    private var who: EntitlementView = EntitlementView.NONE

    @After fun cleanUp() = kit.close()

    private val testMatrix: JsonObject =
        Json.parseToJsonElement(File("../../../config/source/test.json").readText()).jsonObject.getValue("features").jsonObject

    private fun matrix(workflows: List<String>) =
        JsonObject(testMatrix + ("workflows" to JsonArray(workflows.map(::JsonPrimitive)))).toString()

    private fun current(
        plan: String,
        vararg keys: String,
    ) = EntitlementView(Standing.CURRENT, plan, emptySet(), keys.map { Grant(it, GrantSource.PLAN, null, null) }, 2, null)

    @Test fun workflowsMovedToProOnlyInTheTestMatrixLocksFreeAfterRefreshWithNoCodeChange() = runTest {
        val repo = kit.repository()
        val gate = ConfigFeatureGate(repo, { who }, { null }, AssumedCapable, clock)

        repo.accept(kit.signedConfig(2, features = matrix(listOf("free"))))
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.WORKFLOWS), "today's test matrix: Free asks questions")

        repo.accept(kit.signedConfig(3, features = matrix(listOf("pro", "max"))))
        assertEquals(GateDecision.Locked, gate.canUse(FeatureKeys.WORKFLOWS), "after the refresh Free sees the lock")
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.CHAT_LOGGING), "nothing else moved")

        // Signed in, the server's token decides: it is built from the same kind of matrix on the server.
        who = current("free", FeatureKeys.CLOUD_ALLOWANCE, FeatureKeys.CHAT_LOGGING)
        assertEquals(GateDecision.Locked, gate.canUse(FeatureKeys.WORKFLOWS))
        who = current("pro", FeatureKeys.CLOUD_ALLOWANCE, FeatureKeys.CHAT_LOGGING, FeatureKeys.WORKFLOWS)
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.WORKFLOWS))

        // And back, again only by config.
        who = EntitlementView.NONE
        repo.accept(kit.signedConfig(4, features = matrix(listOf("free"))))
        assertEquals(GateDecision.Allowed, gate.canUse(FeatureKeys.WORKFLOWS))
    }
}
