package app.pennypulse.core.aicloud

import android.content.Context
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.HttpReply
import app.pennypulse.core.auth.IntegrityBinding
import app.pennypulse.core.auth.IntegrityResult
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.auth.ServerConfig
import app.pennypulse.core.auth.ServerHttp
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.entitlements.Usage
import app.pennypulse.core.entitlements.UsageTracker
import java.io.IOException
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class CloudAskerTest {
    private val dec1 = LocalDate.parse("2026-12-01")
    private val clock = java.time.Clock.fixed(java.time.Instant.parse("2026-11-20T10:00:00Z"), java.time.ZoneOffset.UTC)

    private class FakeAuth(initial: AuthState) : AuthSession {
        private val flow = MutableStateFlow(initial)
        override val state: StateFlow<AuthState> = flow

        override suspend fun signIn(activityContext: Context): SignInResult = error("unused")

        override suspend fun signOut() {
            flow.value = AuthState.SignedOut
        }

        override suspend fun accessToken(forceRefresh: Boolean): String? = if (flow.value is AuthState.SignedIn) "session" else null
    }

    private class Scripted(vararg replies: Any) : ServerHttp {
        private val script = ArrayDeque(replies.toList())
        val bodies = mutableListOf<String>()

        override suspend fun post(url: String, body: String, bearer: String?): HttpReply {
            bodies += body
            return when (val n = script.removeFirst()) {
                is HttpReply -> n
                is IOException -> throw n
                else -> error("bad")
            }
        }
    }

    private val config = ServerConfig("https://s/v1", "web")
    private val signedIn = AuthState.SignedIn("a".repeat(64), null)
    private val bindings = mutableListOf<String>()
    private val integrity = IntegrityTokenSource {
        bindings += it
        IntegrityResult.Ok("integrity")
    }
    private var usage: Usage? = null
    private val tracker = UsageTracker(null) { usage = it }

    private fun asker(http: ServerHttp, auth: AuthSession = FakeAuth(signedIn), ids: MutableList<String> = mutableListOf("req-1", "req-2")) =
        DefaultCloudAsker(auth, ServerClient(config, http, auth), integrity, tracker, clock) { ids.removeFirst() }

    private fun stream(vararg events: Pair<String, String>) =
        HttpReply(200, events.joinToString("") { "event: ${it.first}\ndata: ${it.second}\n\n" })

    private fun err(status: Int, code: String, extra: String = "") = HttpReply(
        status,
        """{"error":{"code":"$code","message":"x"${if (extra.isEmpty()) "" else ",$extra"}}}""",
    )

    private val goodStream get() = stream(
        "delta" to """{"text":"Hello "}""",
        "delta" to """{"text":"there."}""",
        "done" to """{"counted":true,"limit":10,"usesLeft":9,"resetsOn":"2026-12-01"}""",
    )

    @Test fun anAnswerIsAssembledAndTheAllowanceIsRemembered() = runTest {
        val http = Scripted(goodStream)
        val out = asker(http).ask()
        assertEquals(AskOutcome.Answered("Hello there.", 9, 10, dec1, true), out)
        assertEquals(Usage(1, 10, dec1), usage)
    }

    @Test fun nothingTheUserTypedIsSentOnlyTheMarkerAndTheQuestionLogStaysOff() = runTest {
        val http = Scripted(goodStream)
        asker(http).ask()
        val body = http.bodies.single()
        assertTrue(CloudAsker.STUB_QUESTION in body)
        assertTrue(""""qlog":false""" in body)
        assertTrue(""""purpose":"open_loop"""" in body && """"requestId":"req-1"""" in body)
    }

    @Test fun theIntegrityTokenIsBoundToThisRequest() = runTest {
        asker(Scripted(goodStream)).ask()
        assertEquals(listOf(IntegrityBinding.of("req-1:open_loop")), bindings)
    }

    @Test fun anAndroidCutRetriesWithTheSameRequestIdSoItCountsOnce() = runTest {
        val http = Scripted(IOException("cut"), goodStream)
        val out = asker(http).ask()
        assertTrue(out is AskOutcome.Answered)
        assertEquals(2, http.bodies.size)
        assertTrue(""""requestId":"req-1"""" in http.bodies[0] && """"requestId":"req-1"""" in http.bodies[1], "the SAME id both times")
    }

    @Test fun whenTheNetworkStaysDownItIsOffline() = runTest {
        assertEquals(AskOutcome.Offline, asker(Scripted(IOException("a"), IOException("b"))).ask())
        assertEquals(null, usage)
    }

    @Test fun theTenthQuestionIsAllowedAndTheEleventhGetsTheAllowanceAnswer() = runTest {
        val out = asker(Scripted(err(429, "QuotaExhausted", """"resetsOn":"2026-12-01","used":10,"limit":10"""))).ask()
        assertEquals(AskOutcome.QuotaExhausted(10, 10, dec1), out)
        assertEquals(Usage(10, 10, dec1), usage)
    }

    @Test fun signedOutNeedsSignInAndTouchesNothing() = runTest {
        val http = Scripted()
        assertEquals(AskOutcome.NeedsSignIn, asker(http, FakeAuth(AuthState.SignedOut)).ask())
        assertTrue(http.bodies.isEmpty())
        assertTrue(bindings.isEmpty())
    }

    @Test fun aPhoneThatCannotBeVerifiedNeverCallsTheServer() = runTest {
        val http = Scripted()
        val noIntegrity = IntegrityTokenSource { IntegrityResult.Unavailable("integrity_-2") }
        val auth = FakeAuth(signedIn)
        val out = DefaultCloudAsker(auth, ServerClient(config, http, auth), noIntegrity, tracker, clock) { "r" }.ask()
        assertEquals(AskOutcome.DeviceNotVerified, out)
        assertTrue(http.bodies.isEmpty())
    }

    @Test fun eachServerRefusalIsItsOwnOutcome() = runTest {
        suspend fun outcome(reply: HttpReply) = asker(Scripted(reply)).ask()
        assertEquals(AskOutcome.Locked, outcome(err(403, "FeatureLocked")))
        assertEquals(AskOutcome.RateLimited, outcome(err(429, "RateLimited")))
        assertEquals(AskOutcome.Busy, outcome(err(503, "ServiceBusy")))
        assertEquals(AskOutcome.DeviceNotVerified, outcome(err(403, "IntegrityFailed")))
        assertEquals(AskOutcome.Failed("Internal"), outcome(err(500, "Internal")))
    }

    @Test fun aStreamThatErrorsOrIsCutShortIsNotAnAnswerAndNotCounted() = runTest {
        assertEquals(AskOutcome.Failed("Internal"), asker(Scripted(stream("delta" to """{"text":"par"}""", "error" to """{"code":"Internal"}"""))).ask())
        assertEquals(AskOutcome.Failed("no_done"), asker(Scripted(stream("delta" to """{"text":"par"}"""))).ask())
        assertEquals(null, usage)
        assertFalse(usage != null)
    }

    @Test fun anUnlimitedPlanReportsNoLimit() = runTest {
        val out = asker(
            Scripted(stream("delta" to """{"text":"x"}""", "done" to """{"counted":true,"limit":null,"usesLeft":null,"resetsOn":"2026-12-01"}""")),
        ).ask()
        assertEquals(AskOutcome.Answered("x", null, null, dec1, true), out)
        assertEquals(Usage(0, null, dec1), usage)
    }
}
