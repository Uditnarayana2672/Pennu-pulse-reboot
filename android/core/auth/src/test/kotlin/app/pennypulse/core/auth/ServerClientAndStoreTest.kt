package app.pennypulse.core.auth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

class ServerClientAndStoreTest {
    private val clock = MutableClock()
    private val store = FakeStore(storedSession())

    private fun auth(http: FakeHttp) = DefaultAuthSession(CONFIG, http, FakeGoogle(), FakeIntegrity(), store, clock, store.saved)

    // ------------------------------------------------------------------ ServerClient
    @Test fun aCallCarriesTheSessionTokenAndReturnsTheJson() = runTest {
        val http = FakeHttp(HttpReply(200, """{"ok":true}"""))
        val result = ServerClient(CONFIG, http, auth(http)).post("entitlement", buildJsonObject { put("a", 1) })
        assertIs<ServerResult.Ok<*>>(result)
        assertEquals("session-1", http.sent.single().bearer)
        assertEquals("""{"a":1}""", http.sent.single().body)
        assertEquals("https://server.example/functions/v1/entitlement", http.sent.single().url)
    }

    @Test fun anExpiredSessionIsRefreshedOnceAndTheCallRepeated() = runTest {
        val http =
            FakeHttp(errorReply(401, "Unauthorized", """"reason":"expired""""), authReply(session = "session-2", refresh = "refresh-2"), HttpReply(200, "{}"))
        val result = ServerClient(CONFIG, http, auth(http)).post("entitlement")
        assertIs<ServerResult.Ok<*>>(result)
        assertEquals(listOf("session-1", null, "session-2"), http.sent.map { it.bearer })
        assertEquals(listOf("entitlement", "refresh", "entitlement"), http.sent.map { it.url.substringAfterLast('/') })
    }

    @Test fun ifTheRefreshFailsTheCallFailsAsSignedOutAndTheUserIsSignedOut() = runTest {
        val http = FakeHttp(errorReply(401, "Unauthorized"), errorReply(401, "Unauthorized", """"reason":"reused""""))
        val session = auth(http)
        val failed = assertIs<ServerResult.Failed>(ServerClient(CONFIG, http, session).post("entitlement"))
        assertEquals(ServerError.SIGNED_OUT, failed.error.code)
        assertEquals(AuthState.SignedOut, session.state.value)
    }

    @Test fun signedOutCallsNeverReachTheNetwork() = runTest {
        store.saved = null
        val http = FakeHttp()
        val failed = assertIs<ServerResult.Failed>(ServerClient(CONFIG, http, auth(http)).post("entitlement"))
        assertEquals(ServerError.SIGNED_OUT, failed.error.code)
        assertTrue(http.sent.isEmpty())
    }

    @Test fun aNetworkFailureIsReportedAsSuch() = runTest {
        val http = FakeHttp(Offline)
        val failed = assertIs<ServerResult.Failed>(ServerClient(CONFIG, http, auth(http)).post("entitlement"))
        assertEquals(ServerError.NETWORK, failed.error.code)
    }

    @Test fun aStreamHandsOverEveryLineAndAnExpiredSessionIsRefreshedFirst() = runTest {
        val http =
            FakeHttp(errorReply(401, "Unauthorized"), authReply(session = "session-2", refresh = "refresh-2"), HttpReply(200, "event: delta\ndata: {}\n"))
        val lines = mutableListOf<String>()
        val result = ServerClient(CONFIG, http, auth(http)).postStream("ai-converse", buildJsonObject { put("a", 1) }) { lines += it }
        assertIs<ServerResult.Ok<*>>(result)
        assertEquals(listOf("event: delta", "data: {}", ""), lines)
        assertEquals(listOf("session-1", null, "session-2"), http.sent.map { it.bearer })
    }

    @Test fun aStreamThatIsRefusedReturnsTheEnvelopeAndNoLines() = runTest {
        val http = FakeHttp(errorReply(503, "ServiceBusy"))
        val lines = mutableListOf<String>()
        val failed = assertIs<ServerResult.Failed>(ServerClient(CONFIG, http, auth(http)).postStream("ai-converse", buildJsonObject { }) { lines += it })
        assertEquals("ServiceBusy", failed.error.code)
        assertTrue(lines.isEmpty())
    }

    @Test fun theServersErrorEnvelopeKeepsItsDetails() = runTest {
        val http = FakeHttp(errorReply(429, "QuotaExhausted", """"resetsOn":"2026-12-01","used":10,"limit":10"""))
        val failed = assertIs<ServerResult.Failed>(ServerClient(CONFIG, http, auth(http)).post("ai-converse"))
        assertEquals(429, failed.error.status)
        assertEquals("QuotaExhausted", failed.error.code)
        assertEquals("2026-12-01", failed.error.detail("resetsOn"))
        assertEquals(10, failed.error.detailInt("limit"))
    }

    @Test fun aReplyThatIsNotJsonIsABadReplyNotACrash() = runTest {
        val http = FakeHttp(HttpReply(200, "<html>"))
        val failed = assertIs<ServerResult.Failed>(ServerClient(CONFIG, http, auth(http)).post("entitlement"))
        assertEquals(ServerError.BAD_REPLY, failed.error.code)
    }

    @Test fun serverUrlsAreBuiltFromTheBase() {
        assertEquals("https://s/v1/refresh", ServerConfig("https://s/v1/", "x").url("refresh"))
        assertEquals(false, ServerConfig("https://s", " ").signInConfigured)
    }

    // ------------------------------------------------------------------ DataStoreSessionStore (a real DataStore file)
    private class PlainBox : SecretBox {
        override fun encrypt(plain: String) = "sealed:" + plain.reversed()

        override fun decrypt(sealed: String) = sealed.removePrefix("sealed:").reversed().takeIf { sealed.startsWith("sealed:") }
    }

    private fun dataStore(file: File = File(createTempDirectory().toFile(), "session.preferences_pb")) =
        file to PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) { file }

    private fun realStore(box: SecretBox = PlainBox()) = dataStore().let { (file, data) -> file to DataStoreSessionStore(data, box) }

    @Test fun theSessionSurvivesInTheStoreAndTheRefreshTokenIsNotKeptInTheClear() = runTest {
        val (file, sessions) = realStore()
        val original = storedSession(refresh = "refresh-secret")
        sessions.write(original)
        assertEquals(original, sessions.read())
        val raw = file.readBytes().decodeToString(throwOnInvalidSequence = false)
        assertTrue("refresh-secret" !in raw, "plain refresh token found in the file")
    }

    @Test fun aStoredTokenTheKeystoreCannotOpenMeansSignedOut() = runTest {
        val (_, data) = dataStore()
        DataStoreSessionStore(data, PlainBox()).write(storedSession())
        val lostKey = object : SecretBox {
            override fun encrypt(plain: String) = plain

            override fun decrypt(sealed: String): String? = null // key lost, or the file was copied to another phone
        }
        assertNull(DataStoreSessionStore(data, lostKey).read())
    }

    @Test fun clearRemovesEverything() = runTest {
        val (_, sessions) = realStore()
        sessions.write(storedSession())
        sessions.clear()
        assertNull(sessions.read())
    }

    @Test fun writingAgainReplacesTheTokens() = runTest {
        val (_, sessions) = realStore()
        sessions.write(storedSession(refresh = "r1"))
        sessions.write(storedSession(refresh = "r2", session = "s2"))
        assertEquals("r2", sessions.read()?.refreshToken)
        assertNotEquals("s1", sessions.read()?.sessionToken)
    }
}
