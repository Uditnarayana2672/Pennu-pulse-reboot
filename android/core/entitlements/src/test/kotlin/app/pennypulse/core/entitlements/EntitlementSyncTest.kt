package app.pennypulse.core.entitlements

import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.HttpReply
import app.pennypulse.core.auth.ServerClient
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class EntitlementSyncTest {
    private val maker = TokenMaker()
    private val clock = MutableClock()
    private val store = MemoryStore()
    private val auth = FakeAuth(AuthState.SignedOut)
    private val http = ScriptedHttp()

    @Test fun signingInAsksTheServerAndSigningOutClearsTheTier() = runTest {
        val scope = TestScope(UnconfinedTestDispatcher(testScheduler))
        val time = TrustedTime(clock, FakeMonotonic(), TimeAnchor.NONE) {}
        val repo = EntitlementRepository(EntitlementVerifier(maker.pinned), store, ServerClient(CONFIG, http, auth), auth, time, UsageTracker(null) {}, null)
        http.enqueue(HttpReply(200, """{"entitlement":${maker.envelope(maker.payload())},"serverTime":"$T0"}"""))
        EntitlementSync(auth, repo, scope).start()

        assertEquals(Standing.NONE, repo.view().standing)
        auth.set(AuthState.SignedIn(SID, null))
        assertEquals("pro", repo.view().plan, "signing in restores the plan (also on a new phone)")
        auth.set(AuthState.SignedOut)
        assertEquals(Standing.NONE, repo.view().standing)
        assertNull(store.token)
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }
}
