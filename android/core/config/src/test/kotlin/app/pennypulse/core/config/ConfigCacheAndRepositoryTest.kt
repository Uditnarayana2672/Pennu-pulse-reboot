package app.pennypulse.core.config

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

/** Written from the P9 part C list: cache swap and rollback, bundled first run, replay and channel rules. */
class ConfigCacheAndRepositoryTest {
    private val kit = TestKit()

    @After fun cleanUp() = kit.close()

    @Test fun firstInstallUsesTheBundledCopy() {
        assertEquals(1, kit.repository(bundledVersion = 1).now().configVersion)
    }

    @Test fun anAppliedFileIsCachedAndPublished() = runTest {
        val repo = kit.repository()
        assertEquals(Accepted.Applied(2), repo.accept(kit.signedConfig(2)))
        assertEquals(2, repo.now().configVersion)
        assertEquals(2, kit.state.version())
        assertEquals(2, kit.repository().now().configVersion, "a fresh start reads the cache")
    }

    @Test fun aSwapKeepsThePreviousFileAndLeavesNoTempFile() = runTest {
        val repo = kit.repository()
        repo.accept(kit.signedConfig(2))
        val first = kit.cache.readCurrent()
        repo.accept(kit.signedConfig(3))
        assertEquals(first, kit.cache.readPrevious())
        assertFalse(java.io.File(kit.dir, "config/incoming.tmp").exists())
    }

    @Test fun aCorruptCurrentFileFallsBackToThePreviousOne() = runTest {
        val repo = kit.repository(bundledVersion = 1)
        repo.accept(kit.signedConfig(2))
        repo.accept(kit.signedConfig(3))
        java.io.File(kit.dir, "config/current.json").writeText("garbage")
        assertEquals(2, kit.repository().now().configVersion)
    }

    @Test fun aNewerBundledCopyBeatsAnOlderCache() = runTest {
        kit.repository(bundledVersion = 1).accept(kit.signedConfig(2))
        assertEquals(5, kit.repository(bundledVersion = 5).now().configVersion)
    }

    @Test fun anOlderOrEqualVersionIsRejectedAndTheCurrentOneKept() = runTest {
        val repo = kit.repository()
        repo.accept(kit.signedConfig(4))
        assertEquals(Accepted.Rejected(ConfigRepository.NOT_NEWER), repo.accept(kit.signedConfig(3)))
        assertEquals(Accepted.Rejected(ConfigRepository.NOT_NEWER), repo.accept(kit.signedConfig(4)))
        assertEquals(4, repo.now().configVersion)
    }

    @Test fun twoRunsDeliveringTheSameFileAtOnceApplyItOnlyOnce() = runTest {
        val repo = kit.repository()
        val file = kit.signedConfig(2)
        val results = List(2) { async(Dispatchers.Default) { repo.accept(file) } }.awaitAll()
        assertEquals(1, results.count { it is Accepted.Applied })
        assertEquals(1, results.count { it == Accepted.Rejected(ConfigRepository.NOT_NEWER) })
    }

    @Test fun aReplayIsRejectedEvenIfTheCacheFileWasDeleted() = runTest {
        val repo = kit.repository(bundledVersion = 1)
        repo.accept(kit.signedConfig(6))
        java.io.File(kit.dir, "config").deleteRecursively()
        assertEquals(Accepted.Rejected(ConfigRepository.NOT_NEWER), kit.repository(bundledVersion = 1).accept(kit.signedConfig(5)))
    }

    @Test fun aBadSignatureOrUnknownKeyIsRejectedAndNothingChanges() = runTest {
        val repo = kit.repository()
        assertTrue(repo.accept(kit.signed(kit.payload(9), signer = kit.otherKey)) is Accepted.Rejected)
        assertTrue(repo.accept(kit.signed(kit.payload(9), keyId = "stranger")) is Accepted.Rejected)
        assertTrue(repo.accept("not json") is Accepted.Rejected)
        assertEquals(1, repo.now().configVersion)
        assertNull(kit.cache.readCurrent())
    }

    @Test fun aFileForTheOtherChannelIsRejected() = runTest {
        val repo = kit.repository(channel = "test")
        assertEquals(Accepted.Rejected(ConfigRepository.WRONG_CHANNEL), repo.accept(kit.signedConfig(2, channel = "prod")))
    }

    @Test fun logsCarryOnlyCodesAndVersions() = runTest {
        val repo = kit.repository()
        repo.accept(kit.signedConfig(2, killSwitches = """{"tips":true}"""))
        repo.accept(kit.signed(kit.payload(3), signer = kit.otherKey))
        assertEquals(listOf("config applied v=2", "config rejected code=config_bad_signature"), kit.logs)
    }

    @Test fun unreadableBundledAndEmptyCacheLeavesTheEmptyConfig() {
        assertEquals(0, kit.repository(bundledVersion = null).now().configVersion)
    }
}
