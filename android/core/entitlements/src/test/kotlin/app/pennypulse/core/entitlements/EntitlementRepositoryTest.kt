package app.pennypulse.core.entitlements

import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.HttpReply
import app.pennypulse.core.auth.ServerClient
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class EntitlementRepositoryTest {
    private val maker = TokenMaker()
    private val clock = MutableClock()
    private val mono = FakeMonotonic()
    private val store = MemoryStore()
    private val auth = FakeAuth(AuthState.SignedIn(SID, null))
    private val http = ScriptedHttp()
    private val anchors = mutableListOf<TimeAnchor>()
    private val time = TrustedTime(clock, mono, TimeAnchor.NONE) {
        anchors += it
        store.anchor = it
    }
    private val usage = UsageTracker(null) { store.usage = it }
    private val verifier = EntitlementVerifier(maker.pinned)

    private fun repo(initial: Entitlement? = null) = EntitlementRepository(verifier, store, ServerClient(CONFIG, http, auth), auth, time, usage, initial)

    private fun reply(envelope: String, serverTime: Instant = T0) = HttpReply(200, """{"entitlement":$envelope,"serverTime":"$serverTime"}""")

    private fun token(
        serverTime: Instant = T0,
        plan: String = "pro",
        sid: String = SID,
        grants: String = TokenMaker.DEFAULT_GRANTS,
        packs: String = "[]",
    ) = maker.envelope(maker.payload(sid = sid, plan = plan, serverTime = serverTime, grants = grants, packs = packs))

    // ------------------------------------------------------------------ taking a token
    @Test fun aRefreshStoresTheSignedTokenAndTheUserIsPro() = runTest {
        http.enqueue(reply(token()))
        val repo = repo()
        assertEquals(RefreshOutcome.Refreshed, repo.refresh())
        val view = repo.view()
        assertEquals(Standing.CURRENT, view.standing)
        assertEquals("pro", view.plan)
        assertEquals(250, view.grants.pick("cloud_allowance")?.limit)
        assertTrue(store.token!!.contains("ent-test"), "the signed envelope itself is kept, so it is checked again at every start")
        assertEquals(T0.toEpochMilli(), anchors.last().serverMillis, "server time becomes the clock's anchor")
    }

    @Test fun aTamperedOrForgedTokenChangesNothing() = runTest {
        http.enqueue(reply(token()))
        val repo = repo()
        repo.refresh()
        val good = repo.view()

        val forged = maker.envelope(maker.payload(plan = "max", serverTime = T0.plusDays(1)), signWith = maker.otherKey())
        val tampered = token(serverTime = T0.plusDays(1)).replace("\"signature\":\"", "\"signature\":\"AAAA")
        http.enqueue(reply(forged), reply(tampered))
        assertEquals(RefreshOutcome.Failed(EntitlementVerifier.BAD_SIGNATURE), repo.refresh(), "signed with some other key")
        assertIs<RefreshOutcome.Failed>(repo.refresh(), "a damaged signature")
        assertEquals(good, repo.view())
        assertEquals(T0, repo.stored.value?.serverTime)
    }

    @Test fun aTokenForAnotherAccountIsRefused() = runTest {
        http.enqueue(reply(token(sid = "b".repeat(64))))
        val repo = repo()
        assertEquals(RefreshOutcome.Failed(EntitlementRepository.WRONG_ACCOUNT), repo.refresh())
        assertEquals(Standing.NONE, repo.view().standing)
        assertNull(store.token)
    }

    @Test fun replayingAnOlderTokenCannotBringBackAMoreGenerousPlan() = runTest {
        val repo = repo()
        http.enqueue(reply(token(serverTime = T0.plusDays(2), plan = "free", grants = "[]")))
        assertEquals(RefreshOutcome.Refreshed, repo.refresh()) // the user cancelled: now Free
        http.enqueue(reply(token(serverTime = T0, plan = "max")))
        assertEquals(RefreshOutcome.Failed(EntitlementRepository.OLDER_THAN_STORED), repo.refresh())
        assertEquals("free", repo.view().plan)
        // the same token again is fine (a retry)
        http.enqueue(reply(token(serverTime = T0.plusDays(2), plan = "free", grants = "[]")))
        assertEquals(RefreshOutcome.Refreshed, repo.refresh())
    }

    @Test fun offlineAndServerErrorsKeepWhatThePhoneHad() = runTest {
        val repo = repo()
        http.enqueue(reply(token()), IOException("offline"), HttpReply(500, """{"error":{"code":"Internal","message":"x"}}"""))
        repo.refresh()
        assertEquals(RefreshOutcome.Offline, repo.refresh())
        assertEquals(RefreshOutcome.Failed("Internal"), repo.refresh())
        assertEquals("pro", repo.view().plan)
    }

    @Test fun signedOutThereIsNothingToRefreshAndNoNetworkCall() = runTest {
        auth.set(AuthState.SignedOut)
        assertEquals(RefreshOutcome.NotSignedIn, repo().refresh())
        assertEquals(0, http.calls)
    }

    @Test fun aReplyWithoutATokenIsABadReply() = runTest {
        http.enqueue(HttpReply(200, """{"serverTime":"$T0"}"""))
        assertIs<RefreshOutcome.Failed>(repo().refresh())
    }

    // ------------------------------------------------------------------ time: the offline grace and the clock
    @Test fun afterSevenDaysOfflinePaidFeaturesRevertToFreeAndAPackStays() = runTest {
        http.enqueue(
            reply(
                token(
                    grants = """[{"key":"cloud_allowance","source":"plan","limit":250,"validUntil":null},""" +
                        """{"key":"slm_logging","source":"pack","limit":null,"validUntil":null}]""",
                    packs = """["slm_pack"]""",
                ),
            ),
        )
        val repo = repo()
        repo.refresh()
        mono.advance(Duration.ofDays(6))
        clock.now = T0.plusDays(6)
        assertEquals(Standing.CURRENT, repo.view().standing)
        mono.advance(Duration.ofDays(1))
        clock.now = T0.plusDays(7)
        val view = repo.view()
        assertEquals(Standing.LAPSED, view.standing)
        assertEquals("free", view.plan)
        assertEquals(listOf("slm_logging"), view.grants.map { it.key })
    }

    @Test fun settingTheClockBackDoesNotBringTheGraceBack() = runTest {
        http.enqueue(reply(token()))
        val repo = repo()
        repo.refresh()
        mono.advance(Duration.ofDays(8))
        clock.now = T0.plusDays(8)
        assertEquals(Standing.LAPSED, repo.view().standing)
        clock.now = T0.plusDays(2) // the user "goes back" to when the token was good
        assertEquals(Standing.LAPSED, repo.view().standing)
    }

    @Test fun settingTheClockForwardCannotHelpButTheNextSyncFixesIt() = runTest {
        http.enqueue(reply(token()))
        val repo = repo()
        repo.refresh()
        clock.now = T0.plusDays(30)
        assertEquals(Standing.LAPSED, repo.view().standing)
        clock.now = T0.plusDays(1) // clock corrected; the app syncs again with the server's true time
        http.enqueue(reply(token(serverTime = T0.plusDays(1)), T0.plusDays(1)))
        assertEquals(RefreshOutcome.Refreshed, repo.refresh())
        assertEquals(Standing.CURRENT, repo.view().standing)
    }

    @Test fun refreshIfStaleOnlyAsksWhenTheLastWordIsOldOrMissing() = runTest {
        val repo = repo()
        http.enqueue(reply(token()), reply(token(serverTime = T0.plusDays(1)), T0.plusDays(1)))
        repo.refreshIfStale() // nothing yet: asks
        assertEquals(1, http.calls)
        mono.advance(Duration.ofHours(5))
        clock.now = T0.plus(Duration.ofHours(5))
        repo.refreshIfStale()
        assertEquals(1, http.calls, "recent enough")
        mono.advance(Duration.ofHours(2))
        clock.now = T0.plus(Duration.ofHours(7))
        repo.refreshIfStale()
        assertEquals(2, http.calls)
    }

    // ------------------------------------------------------------------ sign out, restart, switching account
    @Test fun signingOutClearsTheTierAndTheAllowanceButNotTheClockAnchor() = runTest {
        http.enqueue(reply(token()))
        val repo = repo()
        repo.refresh()
        usage.exhausted(10, 10, java.time.LocalDate.parse("2026-12-01"))
        auth.set(AuthState.SignedOut)
        repo.clear()
        assertEquals(Standing.NONE, repo.view().standing)
        assertNull(store.token)
        assertNull(usage.usage())
        assertEquals(T0.toEpochMilli(), store.anchor.serverMillis, "the date cannot be set back by signing out")
    }

    @Test fun aSavedTokenIsUsedAfterARestartButOnlyIfItStillVerifies() = runTest {
        val saved = (verifier.verify(token()) as Verified.Ok).entitlement
        assertEquals("pro", repo(saved).view().plan)
        assertEquals(Standing.NONE, repo(null).view().standing)
    }

    @Test fun aTokenOfAnotherAccountIsNotShownAfterSwitchingAccount() = runTest {
        http.enqueue(reply(token()))
        val repo = repo()
        repo.refresh()
        auth.set(AuthState.SignedIn("c".repeat(64), null))
        assertEquals(Standing.NONE, repo.view().standing)
    }

    @Test fun acceptTakesATokenFromAnotherReplyToo() = runTest {
        val repo = repo()
        assertEquals(Accepted.Applied, repo.accept(token()))
        assertEquals("pro", repo.view().plan)
        assertEquals(Accepted.Rejected(EntitlementVerifier.UNKNOWN_KEY), repo.accept(maker.envelope(maker.payload(), keyId = "ent-nope")))
        auth.set(AuthState.SignedOut)
        assertEquals(Accepted.Rejected(EntitlementRepository.SIGNED_OUT), repo.accept(token()))
    }
}
