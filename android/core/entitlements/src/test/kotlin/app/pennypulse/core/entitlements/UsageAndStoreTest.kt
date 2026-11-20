package app.pennypulse.core.entitlements

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.LocalDate
import kotlin.io.path.createTempDirectory
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import org.junit.Test

class UsageAndStoreTest {
    private val dec1 = LocalDate.parse("2026-12-01")

    @Test fun theServerSaysHowManyUsesAreLeftAndTheTrackerWorksOutWhatWasUsed() {
        val saved = mutableListOf<Usage?>()
        val tracker = UsageTracker(null) { saved += it }
        tracker.answered(limit = 10, usesLeft = 7, resetsOn = dec1)
        assertEquals(Usage(3, 10, dec1), tracker.usage())
        tracker.answered(limit = null, usesLeft = null, resetsOn = dec1)
        assertEquals(Usage(0, null, dec1), tracker.usage(), "unlimited")
        tracker.exhausted(10, 10, dec1)
        assertEquals(Usage(10, 10, dec1), tracker.usage())
        tracker.clear()
        assertNull(tracker.usage())
        assertEquals(4, saved.size)
    }

    @Test fun aNegativeUsesLeftNeverMakesNegativeUse() {
        val tracker = UsageTracker(null) {}
        tracker.answered(limit = 10, usesLeft = 15, resetsOn = dec1)
        assertEquals(0, tracker.usage()?.used)
    }

    @Test fun theLocalModelIsAssumedPossibleUntilTheModelStepKnowsBetter() {
        assertEquals(true, AssumedCapable.canRunLocalModel())
    }

    // ------------------------------------------------------------------ the real DataStore
    private fun store() = DataStoreEntitlementStore(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            File(createTempDirectory().toFile(), "state.preferences_pb")
        },
    )

    @Test fun everythingRoundTrips() = runTest {
        val s = store()
        assertEquals(StoredEntitlement.EMPTY, s.read())
        val anchor = TimeAnchor(100, 200, "boot-9", 300)
        s.writeToken("""{"keyId":"ent-1"}""")
        s.writeAnchor(anchor)
        s.writeUsage(Usage(4, 10, dec1))
        assertEquals(StoredEntitlement("""{"keyId":"ent-1"}""", anchor, Usage(4, 10, dec1)), s.read())
        s.writeUsage(Usage(4, null, dec1))
        assertEquals(Usage(4, null, dec1), s.read().usage, "unlimited survives")
    }

    @Test fun clearRemovesTheTokenAndUsageButKeepsTheTimeAnchor() = runTest {
        val s = store()
        val anchor = TimeAnchor(100, 200, "boot-9", 300)
        s.writeToken("t")
        s.writeAnchor(anchor)
        s.writeUsage(Usage(1, 10, dec1))
        s.clear()
        assertEquals(StoredEntitlement(null, anchor, null), s.read())
    }
}
