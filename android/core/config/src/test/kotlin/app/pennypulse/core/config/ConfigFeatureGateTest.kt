package app.pennypulse.core.config

import app.pennypulse.core.entitlements.AssumedCapable
import app.pennypulse.core.entitlements.EntitlementView
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.allows
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

/** The gate rules of P9 part C (signed-out, Free from the signed config), in the order the prompt lists them. */
class ConfigFeatureGateTest {
    private val kit = TestKit()

    /** A signed-out phone: no entitlement, no usage, a phone that can run the model. */
    private fun ConfigFeatureGate(repo: ConfigRepository): ConfigFeatureGate =
        app.pennypulse.core.config.ConfigFeatureGate(
            repo,
            { EntitlementView.NONE },
            { null },
            AssumedCapable,
            Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC),
        )

    @After fun cleanUp() = kit.close()

    private suspend fun gateWith(killSwitches: String = "{}", features: String = TestKit.FREE_FOR_ALL): ConfigFeatureGate {
        val repo = kit.repository()
        repo.accept(kit.signedConfig(2, killSwitches = killSwitches, features = features))
        return ConfigFeatureGate(repo)
    }

    @Test fun aFreeKeyThatIsNotKilledIsAllowed() = runTest {
        assertTrue(gateWith().allows(FeatureKeys.INSIGHTS))
    }

    @Test fun aKillSwitchTurnsAKeyOff() = runTest {
        val gate = gateWith(killSwitches = """{"tips":true}""")
        assertFalse(gate.allows(FeatureKeys.TIPS))
        assertTrue(gate.allows(FeatureKeys.INSIGHTS))
    }

    @Test fun aKillSwitchSetToFalseDoesNothing() = runTest {
        assertTrue(gateWith(killSwitches = """{"tips":false}""").allows(FeatureKeys.TIPS))
    }

    @Test fun aKeyWithoutFreeInTheMatrixIsNotAllowed() = runTest {
        val gate = gateWith(features = """{"insights":["pro"],"tips":[]}""")
        assertFalse(gate.allows(FeatureKeys.INSIGHTS))
        assertFalse(gate.allows(FeatureKeys.TIPS))
        assertFalse(gate.allows(FeatureKeys.QUOTES), "absent from the matrix")
    }

    @Test fun anUnknownKeyIsNotAllowed() = runTest {
        assertFalse(gateWith().allows("hologram"))
    }

    @Test fun aKillSwitchOnScreensAllOrReadsBasicIsIgnored() = runTest {
        val gate = gateWith(killSwitches = """{"screens_all":true,"reads_basic":true}""", features = "{}")
        assertTrue(gate.allows(FeatureKeys.SCREENS_ALL))
        assertTrue(gate.allows(FeatureKeys.READS_BASIC))
    }

    @Test fun theTwoAlwaysOnKeysWorkEvenWhenNoConfigIsReadable() {
        val gate = ConfigFeatureGate(kit.repository(bundledVersion = null))
        assertTrue(gate.allows(FeatureKeys.SCREENS_ALL))
        assertTrue(gate.allows(FeatureKeys.READS_BASIC))
        assertFalse(gate.allows(FeatureKeys.INSIGHTS))
    }

    @Test fun aNewConfigChangesTheAnswerWithoutRestart() = runTest {
        val repo = kit.repository()
        val gate = ConfigFeatureGate(repo)
        repo.accept(kit.signedConfig(2, killSwitches = """{"learn":true}"""))
        assertFalse(gate.allows(FeatureKeys.LEARN))
        repo.accept(kit.signedConfig(3))
        assertTrue(gate.allows(FeatureKeys.LEARN))
    }
}
