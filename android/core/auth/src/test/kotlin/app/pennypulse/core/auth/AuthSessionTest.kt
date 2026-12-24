package app.pennypulse.core.auth

import java.security.MessageDigest
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AuthSessionTest {
    private val clock = MutableClock()
    private val store = FakeStore()
    private val google = FakeGoogle()
    private val integrity = FakeIntegrity()

    private fun session(http: ServerHttp, config: ServerConfig = CONFIG, initial: StoredSession? = store.saved) =
        DefaultAuthSession(config, http, google, integrity, store, clock, initial)

    // ------------------------------------------------------------------ sign-in
    @Test fun signInExchangesTheGoogleTokenAndKeepsOnlyTheSessionAndTheEmailOnThePhone() = runTest {
        val http = FakeHttp(authReply())
        val auth = session(http)
        val result = auth.signIn(FakeContext)

        val done = assertIs<SignInResult.Done>(result)
        assertEquals("a".repeat(64), done.state.sid)
        assertEquals("aaaaaaaa", done.state.supportId)
        assertEquals(done.state, auth.state.value)
        assertEquals("session-1", store.saved?.sessionToken)
        assertEquals("refresh-1", store.saved?.refreshToken)
        assertEquals("me@example.com", store.saved?.accountEmail)

        val sent = http.sent.single()
        assertEquals("https://server.example/functions/v1/auth-exchange", sent.url)
        assertNull(sent.bearer)
        assertTrue(""""idToken":"id-token-1"""" in sent.body && """"integrityToken":"integrity-for-""" in sent.body)
        assertFalse("me@example.com" in sent.body, "the email never leaves the phone")
    }

    @Test fun theIntegrityTokenIsBoundToTheGoogleTokenItProtects() = runTest {
        session(FakeHttp(authReply())).signIn(FakeContext)
        val expected = Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest("id-token-1".toByteArray()))
        assertEquals(listOf(expected), integrity.bindings)
        assertEquals(expected, DefaultAuthSession.binding("id-token-1"))
    }

    @Test fun signInNeedsTheWebClientIdAndTouchesNothingWithoutIt() = runTest {
        val http = FakeHttp()
        assertEquals(SignInResult.NotConfigured, session(http, ServerConfig("https://s", "")).signIn(FakeContext))
        assertEquals(0, google.calls)
        assertTrue(http.sent.isEmpty())
    }

    @Test fun eachWayGoogleOrTheDeviceCanSayNoIsReportedAndLeavesTheUserSignedOut() = runTest {
        suspend fun outcome(configure: () -> Unit, http: FakeHttp = FakeHttp()): Pair<SignInResult, DefaultAuthSession> {
            configure()
            val auth = session(http, initial = null)
            return auth.signIn(FakeContext) to auth
        }
        assertEquals(SignInResult.Cancelled, outcome({ google.result = GoogleIdResult.Cancelled }).first)
        assertEquals(SignInResult.NoGoogleAccount, outcome({ google.result = GoogleIdResult.NoAccount }).first)
        assertEquals(SignInResult.GoogleFailed("boom"), outcome({ google.result = GoogleIdResult.Failed("boom") }).first)

        google.result = GoogleIdResult.Ok("id-token-1", null)
        integrity.result = { IntegrityResult.Unavailable("integrity_-2") }
        val (denied, auth) = outcome({}, FakeHttp())
        assertEquals(SignInResult.DeviceNotVerified("integrity_-2"), denied)
        assertEquals(AuthState.SignedOut, auth.state.value)
        assertNull(store.saved)
    }

    @Test fun serverAnswersAreMappedAndNothingIsStored() = runTest {
        suspend fun signInWith(reply: Any): SignInResult = session(FakeHttp(reply), initial = null).signIn(FakeContext)
        assertEquals(SignInResult.DeviceNotVerified("IntegrityFailed"), signInWith(errorReply(403, "IntegrityFailed")))
        assertEquals(SignInResult.ServerRejected("Unauthorized"), signInWith(errorReply(401, "Unauthorized")))
        assertEquals(SignInResult.ServerRejected("Internal"), signInWith(errorReply(500, "Internal")))
        assertEquals(SignInResult.ServerRejected(ServerError.BAD_REPLY), signInWith(HttpReply(200, """{"sid":"x"}""")))
        assertEquals(SignInResult.ServerRejected(ServerError.BAD_REPLY), signInWith(HttpReply(502, "<html>bad gateway</html>")))
        assertEquals(SignInResult.Network, signInWith(Offline))
        assertNull(store.saved)
        assertEquals(0, store.writes)
    }

    // ------------------------------------------------------------------ the session after sign-in
    @Test fun aSessionWithTimeLeftIsReusedWithoutAnyNetwork() = runTest {
        store.saved = storedSession()
        val http = FakeHttp()
        val auth = session(http)
        assertEquals("session-1", auth.accessToken())
        clock.advanceSeconds(800) // 100 s left, more than the one-minute margin
        assertEquals("session-1", auth.accessToken())
        assertTrue(http.sent.isEmpty())
    }

    @Test fun aSessionAboutToExpireIsRefreshedAndTheRefreshTokenRotates() = runTest {
        store.saved = storedSession()
        clock.advanceSeconds(850) // 50 s left: inside the margin
        val http = FakeHttp(authReply(session = "session-2", refresh = "refresh-2", now = clock.now))
        val auth = session(http)

        assertEquals("session-2", auth.accessToken())
        assertEquals("""{"refreshToken":"refresh-1"}""", http.sent.single().body)
        assertEquals("https://server.example/functions/v1/refresh", http.sent.single().url)
        assertEquals("refresh-2", store.saved?.refreshToken, "the new refresh token replaces the old one")
        assertEquals("me@example.com", store.saved?.accountEmail)
        assertIs<AuthState.SignedIn>(auth.state.value)
    }

    @Test fun aRefreshTheCallerGivesUpOnStillSavesTheNewToken() = runTest {
        store.saved = storedSession(sessionExpiresAt = T0)
        val reply = CompletableDeferred<HttpReply>()
        val auth = session(
            object : ServerHttp {
                override suspend fun post(url: String, body: String, bearer: String?) = reply.await()
            },
        )
        val call = launch { auth.accessToken() }
        runCurrent()
        call.cancel()
        reply.complete(authReply(session = "session-2", refresh = "refresh-2"))
        call.join()
        assertEquals("refresh-2", store.saved?.refreshToken, "the server has spent refresh-1: losing refresh-2 signs the user out")
        assertEquals("session-2", auth.accessToken())
    }

    @Test fun forceRefreshRefreshesEvenWithTimeLeft() = runTest {
        store.saved = storedSession()
        val http = FakeHttp(authReply(session = "session-2", refresh = "refresh-2"))
        assertEquals("session-2", session(http).accessToken(forceRefresh = true))
    }

    @Test fun whenTheServerSaysTheSignInIsOverThePhoneSignsOut() = runTest {
        for (code in listOf("reused", "unknown", "expired")) {
            store.saved = storedSession(sessionExpiresAt = T0)
            val auth = session(FakeHttp(errorReply(401, "Unauthorized", """"reason":"$code"""")))
            assertNull(auth.accessToken())
            assertEquals(AuthState.SignedOut, auth.state.value, code)
            assertNull(store.saved)
        }
    }

    @Test fun offlineKeepsTheUserSignedInAndDoesNotInventAToken() = runTest {
        store.saved = storedSession(sessionExpiresAt = T0)
        val auth = session(FakeHttp(Offline, errorReply(503, "ServiceBusy")))
        assertNull(auth.accessToken())
        assertIs<AuthState.SignedIn>(auth.state.value)
        assertNull(auth.accessToken())
        assertIs<AuthState.SignedIn>(auth.state.value, "a server hiccup is not a sign-out")
        assertNotNull(store.saved)
    }

    @Test fun anExpiredRefreshTokenSignsOutWithoutAskingTheServer() = runTest {
        store.saved = storedSession(sessionExpiresAt = T0, refreshExpiresAt = T0.plusSeconds(10))
        clock.advanceSeconds(20)
        val http = FakeHttp()
        val auth = session(http)
        assertNull(auth.accessToken())
        assertEquals(AuthState.SignedOut, auth.state.value)
        assertTrue(http.sent.isEmpty())
    }

    @Test fun signOutRemovesTheSessionAndEverythingAfterItIsSignedOut() = runTest {
        store.saved = storedSession()
        val auth = session(FakeHttp())
        auth.signOut()
        assertEquals(AuthState.SignedOut, auth.state.value)
        assertNull(store.saved)
        assertNull(auth.accessToken())
    }

    @Test fun aSessionSavedBeforeARestartIsStillSignedIn() = runTest {
        store.saved = storedSession()
        val auth = session(FakeHttp())
        assertEquals(AuthState.SignedIn("a".repeat(64), "me@example.com"), auth.state.value)
    }
}
