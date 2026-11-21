package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.IntegrityBinding
import app.pennypulse.core.auth.IntegrityResult
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.entitlements.Usage
import java.io.IOException
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Test

/** The ai-converse caller (P13 part E1); the cases of the old stub asker carry over. */
class AiConverseTest {
    private val kit = CloudKit()
    private val dec1 = LocalDate.parse("2026-12-01")
    private val body = JsonObject(emptyMap())

    private suspend fun call(c: AiConverse) = c.call("req-1", "route", body, body)

    @Test fun anAnswerIsAssembledFromItsDeltasAndTheAllowanceRemembered() = runTest {
        val http = Scripted(
            kit.stream(
                "delta" to """{"text":"{\"calls\":"}""",
                "delta" to """{"text":"[]}"}""",
                "done" to """{"counted":true,"limit":10,"usesLeft":9,"resetsOn":"2026-12-01"}""",
            ),
        )
        val out = assertIs<ConverseResult.Answered>(call(kit.converse(http)))
        assertEquals("""{"calls":[]}""", out.text)
        assertEquals(Allowance(true, 10, 9, dec1), out.allowance)
        assertEquals(Usage(1, 10, dec1), kit.usage)
    }

    @Test fun theQuestionLogStaysOffAndTheIntegrityTokenIsBoundToThisRequest() = runTest {
        val http = Scripted(kit.answer("x"))
        call(kit.converse(http))
        val sent = http.bodies.single()
        assertTrue(""""qlog":false""" in sent && """"purpose":"route"""" in sent && """"requestId":"req-1"""" in sent)
        assertEquals(listOf(IntegrityBinding.of("req-1:route")), kit.bindings)
    }

    @Test fun anAndroidCutRetriesWithTheSameRequestIdSoItCountsOnce() = runTest {
        val http = Scripted(IOException("cut"), kit.answer("x"))
        assertIs<ConverseResult.Answered>(call(kit.converse(http)))
        assertTrue(http.bodies.all { """"requestId":"req-1"""" in it }, "the SAME id both times")
    }

    @Test fun whenTheNetworkStaysDownItIsOffline() = runTest {
        assertEquals(ConverseResult.Stopped(Stop.Offline), call(kit.converse(Scripted(IOException("a"), IOException("b")))))
        assertNull(kit.usage)
    }

    @Test fun anIdTheServerAlreadyClosedStartsTheQuestionAgainUnderOneNewId() = runTest {
        val http = Scripted(kit.err(409, "RequestIdReused"), kit.answer("x"))
        val out = assertIs<ConverseResult.Answered>(call(kit.converse(http)))
        assertEquals("req-2", out.requestId)
        assertTrue(""""requestId":"req-2"""" in http.bodies[1])
        val twice = Scripted(kit.err(409, "RequestIdReused"), kit.err(409, "RequestIdReused"))
        assertEquals(ConverseResult.Stopped(Stop.Failed(AiConverse.REUSED)), call(kit.converse(twice)))
    }

    @Test fun theEleventhQuestionGetsTheAllowanceStop() = runTest {
        val out = call(kit.converse(Scripted(kit.err(429, "QuotaExhausted", """"resetsOn":"2026-12-01","used":10,"limit":10"""))))
        assertEquals(ConverseResult.Stopped(Stop.LimitReached(10, 10, dec1)), out)
        assertEquals(Usage(10, 10, dec1), kit.usage)
    }

    @Test fun signedOutNeedsSignInAndTouchesNothing() = runTest {
        val http = Scripted()
        assertEquals(ConverseResult.Stopped(Stop.NeedsSignIn), call(kit.converse(http, FakeAuth(AuthState.SignedOut))))
        assertTrue(http.bodies.isEmpty() && kit.bindings.isEmpty())
    }

    @Test fun aPhoneThatCannotBeVerifiedNeverCallsTheServer() = runTest {
        val http = Scripted()
        val out = call(kit.converse(http, integritySource = IntegrityTokenSource { IntegrityResult.Unavailable("integrity_-2") }))
        assertEquals(ConverseResult.Stopped(Stop.DeviceNotVerified), out)
        assertTrue(http.bodies.isEmpty())
    }

    @Test fun eachServerRefusalIsItsOwnStop() = runTest {
        suspend fun stop(code: String, status: Int) = (call(kit.converse(Scripted(kit.err(status, code)))) as ConverseResult.Stopped).stop
        assertEquals(Stop.Locked, stop("FeatureLocked", 403))
        assertEquals(Stop.RateLimited, stop("RateLimited", 429))
        assertEquals(Stop.Busy, stop("ServiceBusy", 503))
        assertEquals(Stop.DeviceNotVerified, stop("IntegrityFailed", 403))
        assertEquals(Stop.Failed("Internal"), stop("Internal", 500))
    }

    @Test fun aStreamThatErrorsOrIsCutShortIsNotAnAnswer() = runTest {
        val errored = kit.stream("delta" to """{"text":"par"}""", "error" to """{"code":"Internal"}""")
        assertEquals(ConverseResult.Stopped(Stop.Failed("Internal")), call(kit.converse(Scripted(errored))))
        assertEquals(ConverseResult.Stopped(Stop.Failed(AiConverse.NO_DONE)), call(kit.converse(Scripted(kit.stream("delta" to """{"text":"par"}""")))))
        assertNull(kit.usage)
    }

    @Test fun anEventSplitAcrossLinesIsReadWhole() {
        val reader = SseReader()
        assertNull(reader.feed("event: delta"))
        assertNull(reader.feed("data: {\"text\":"))
        assertNull(reader.feed("data: \"x\"}"))
        assertEquals(SseEvent("delta", "{\"text\":\n\"x\"}"), reader.feed(""))
        assertNull(reader.feed(": keep-alive"))
        assertNull(reader.finish())
    }
}
