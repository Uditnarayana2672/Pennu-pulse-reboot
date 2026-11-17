package app.pennypulse.core.config

import app.pennypulse.domain.gate.FeatureKeys
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

/** The gate rules of P9 part C, in the order the prompt lists them. */
class ConfigFeatureGateTest {
    private val kit = TestKit()

    @After fun cleanUp() = kit.close()

    private suspend fun gateWith(killSwitches: String = "{}", features: String = TestKit.FREE_FOR_ALL): ConfigFeatureGate {
        val repo = kit.repository()
        repo.accept(kit.signedConfig(2, killSwitches = killSwitches, features = features))
        return ConfigFeatureGate(repo)
    }

    @Test fun aFreeKeyThatIsNotKilledIsAllowed() = runTest {
        assertTrue(gateWith().canUse(FeatureKeys.INSIGHTS))
    }

    @Test fun aKillSwitchTurnsAKeyOff() = runTest {
        val gate = gateWith(killSwitches = """{"tips":true}""")
        assertFalse(gate.canUse(FeatureKeys.TIPS))
        assertTrue(gate.canUse(FeatureKeys.INSIGHTS))
    }

    @Test fun aKillSwitchSetToFalseDoesNothing() = runTest {
        assertTrue(gateWith(killSwitches = """{"tips":false}""").canUse(FeatureKeys.TIPS))
    }

    @Test fun aKeyWithoutFreeInTheMatrixIsNotAllowed() = runTest {
        val gate = gateWith(features = """{"insights":["pro"],"tips":[]}""")
        assertFalse(gate.canUse(FeatureKeys.INSIGHTS))
        assertFalse(gate.canUse(FeatureKeys.TIPS))
        assertFalse(gate.canUse(FeatureKeys.QUOTES), "absent from the matrix")
    }

    @Test fun anUnknownKeyIsNotAllowed() = runTest {
        assertFalse(gateWith().canUse("hologram"))
    }

    @Test fun aKillSwitchOnScreensAllOrReadsBasicIsIgnored() = runTest {
        val gate = gateWith(killSwitches = """{"screens_all":true,"reads_basic":true}""", features = "{}")
        assertTrue(gate.canUse(FeatureKeys.SCREENS_ALL))
        assertTrue(gate.canUse(FeatureKeys.READS_BASIC))
    }

    @Test fun theTwoAlwaysOnKeysWorkEvenWhenNoConfigIsReadable() {
        val gate = ConfigFeatureGate(kit.repository(bundledVersion = null))
        assertTrue(gate.canUse(FeatureKeys.SCREENS_ALL))
        assertTrue(gate.canUse(FeatureKeys.READS_BASIC))
        assertFalse(gate.canUse(FeatureKeys.INSIGHTS))
    }

    @Test fun aNewConfigChangesTheAnswerWithoutRestart() = runTest {
        val repo = kit.repository()
        val gate = ConfigFeatureGate(repo)
        repo.accept(kit.signedConfig(2, killSwitches = """{"learn":true}"""))
        assertFalse(gate.canUse(FeatureKeys.LEARN))
        repo.accept(kit.signedConfig(3))
        assertTrue(gate.canUse(FeatureKeys.LEARN))
    }
}
