package app.pennypulse.core.config

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

/** Worker behaviour through a fake HTTP source: 200 new, 200 older, 304, 500, bad signature, timeout. */
class ConfigRefresherTest {
    private val kit = TestKit()
    private val repo = kit.repository(bundledVersion = 1)
    private var next: HttpResult = HttpResult.NotModified
    private val sentEtags = mutableListOf<String?>()
    private val refresher = ConfigRefresher(repo, kit.state, { _, etag ->
        sentEtags += etag
        next
    }, "https://example.test/config.json", kit.clock, kit.log)

    @After fun cleanUp() = kit.close()

    /** The size cap without `readNBytes` (API 33): stops one past the cap so "too large" is still seen, and keeps short bodies whole. */
    @Test fun readAtMostStopsAtTheLimitAndKeepsShortStreamsWhole() {
        val big = ByteArray(20_000) { it.toByte() }
        assertEquals(big.copyOf(10_001).toList(), big.inputStream().readAtMost(10_001).toList())
        assertEquals(listOf<Byte>(1, 2, 3), byteArrayOf(1, 2, 3).inputStream().readAtMost(10).toList())
    }

    @Test fun aNewFileIsAppliedAndItsEtagSentNextTime() = runTest {
        next = HttpResult.Ok(kit.signedConfig(2), "\"abc\"")
        assertEquals(RefreshOutcome.UPDATED, refresher.refresh())
        assertEquals(2, repo.now().configVersion)
        next = HttpResult.NotModified
        refresher.refresh()
        assertEquals(listOf(null, "\"abc\""), sentEtags)
    }

    @Test fun anOlderFileIsRejectedAndTheCurrentOneKept() = runTest {
        repo.accept(kit.signedConfig(5))
        next = HttpResult.Ok(kit.signedConfig(4), "\"old\"")
        assertEquals(RefreshOutcome.REJECTED, refresher.refresh())
        assertEquals(5, repo.now().configVersion)
        assertNull(kit.state.etag())
    }

    @Test fun notModifiedChangesNothingButRecordsTheCheck() = runTest {
        assertEquals(RefreshOutcome.NOT_MODIFIED, refresher.refresh())
        assertEquals(1, repo.now().configVersion)
        assertEquals(kit.clock.millis(), kit.state.lastCheckedAt())
    }

    @Test fun aServerErrorKeepsTheLastGoodAndAsksForARetry() = runTest {
        next = HttpResult.Failed("config_http_500")
        assertEquals(RefreshOutcome.FAILED, refresher.refresh())
        assertEquals(1, repo.now().configVersion)
        assertNull(kit.state.lastCheckedAt(), "a failed fetch is not a check")
        assertEquals(listOf("config fetch failed code=config_http_500"), kit.logs)
    }

    @Test fun aTimeoutKeepsTheLastGood() = runTest {
        next = HttpResult.Failed("config_network")
        assertEquals(RefreshOutcome.FAILED, refresher.refresh())
        assertEquals(1, repo.now().configVersion)
    }

    @Test fun aBadSignatureIsRejectedAndNothingIsCached() = runTest {
        next = HttpResult.Ok(kit.signed(kit.payload(9), signer = kit.otherKey), null)
        assertEquals(RefreshOutcome.REJECTED, refresher.refresh())
        assertEquals(1, repo.now().configVersion)
        assertNull(kit.cache.readCurrent())
    }

    @Test fun refreshIsDueWhenNeverCheckedOrSixHoursOld() {
        val hour = 3_600_000L
        assertTrue(ConfigRefresher.isStale(null, 1_000_000))
        assertTrue(ConfigRefresher.isStale(0, 6 * hour))
        assertFalse(ConfigRefresher.isStale(0, 6 * hour - 1))
        assertTrue(ConfigRefresher.isStaleOnOpen(null, 1_000_000))
        assertTrue(ConfigRefresher.isStaleOnOpen(0, hour))
        assertFalse(ConfigRefresher.isStaleOnOpen(0, hour - 1))
    }

    @Test fun plainHttpIsNeverFetched() {
        assertEquals(HttpResult.Failed("config_not_https"), HttpsConfigHttp().fetch("http://example.test/c.json", null))
    }
}
