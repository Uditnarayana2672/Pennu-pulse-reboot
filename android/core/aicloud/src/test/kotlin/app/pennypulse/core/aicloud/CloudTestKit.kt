package app.pennypulse.core.aicloud

import android.content.Context
import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.CloudSink
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.privacy.AccountName
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.HttpReply
import app.pennypulse.core.auth.IntegrityResult
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.auth.ServerConfig
import app.pennypulse.core.auth.ServerHttp
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.entitlements.Usage
import app.pennypulse.core.entitlements.UsageTracker
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Test doubles for the ai-converse caller and the cloud understander (P13 part E). */
class FakeAuth(initial: AuthState) : AuthSession {
    private val flow = MutableStateFlow(initial)
    override val state: StateFlow<AuthState> = flow

    override suspend fun signIn(activityContext: Context): SignInResult = error("unused")

    override suspend fun signOut() {
        flow.value = AuthState.SignedOut
    }

    override suspend fun accessToken(forceRefresh: Boolean): String? = if (flow.value is AuthState.SignedIn) "session" else null
}

/** Replies in order; an [IOException] in the script is a cut connection. Every request body is kept. */
class Scripted(vararg replies: Any) : ServerHttp {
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

class RecordingSink : CloudSink {
    val sent = mutableListOf<String>()
    val kept = mutableListOf<Set<KeptItem>>()
    val blocked = mutableListOf<List<String>>()
    val stops = mutableListOf<Stop>()

    override suspend fun shaped(payload: String, maskedText: String, kept: Set<KeptItem>, startMs: Long, endMs: Long) {
        sent += payload
        this.kept += kept
    }

    override suspend fun blocked(leaks: List<String>, startMs: Long, endMs: Long) {
        blocked += leaks
    }

    override suspend fun stopped(stop: Stop) {
        stops += stop
    }
}

class CloudKit {
    val clock: Clock = Clock.fixed(Instant.parse("2026-11-22T10:00:00Z"), ZoneOffset.UTC)
    val signedIn = AuthState.SignedIn("a".repeat(64), "me@example.com")
    val bindings = mutableListOf<String>()
    var usage: Usage? = null
    val tracker = UsageTracker(null) { usage = it }
    private val config = ServerConfig("https://s/v1", "web")
    private val integrity = IntegrityTokenSource {
        bindings += it
        IntegrityResult.Ok("integrity")
    }

    fun converse(
        http: ServerHttp,
        auth: AuthSession = FakeAuth(signedIn),
        ids: MutableList<String> = mutableListOf("req-2", "req-3"),
        integritySource: IntegrityTokenSource = integrity,
        consent: app.pennypulse.domain.ai.CloudConsent? = null,
        gate: app.pennypulse.domain.gate.FeatureGate? = null,
    ) = AiConverse(auth, ServerClient(config, http, auth), integritySource, tracker, clock, newRequestId = { ids.removeAt(0) }, consent = consent, gate = gate)

    fun stream(vararg events: Pair<String, String>) = HttpReply(200, events.joinToString("") { "event: ${it.first}\ndata: ${it.second}\n\n" })

    fun err(
        status: Int,
        code: String,
        extra: String = "",
    ) = HttpReply(status, """{"error":{"code":"$code","message":"x"${if (extra.isEmpty()) "" else ",$extra"}}}""")

    fun answer(text: String) =
        stream(
            "delta" to kotlinx.serialization.json.JsonObject(mapOf("text" to kotlinx.serialization.json.JsonPrimitive(text))).toString(),
            "done" to """{"counted":false,"limit":10,"usesLeft":9,"resetsOn":"2026-12-01"}""",
        )

    val hdfc = AccountName("acc-hdfc", "HDFC")
    val identity = Identity(names = listOf("Canaryname"), emails = listOf("me@example.com"), supportId = "aaaaaaaa")

    fun call(
        sink: CloudSink = RecordingSink(),
        turns: List<String> = emptyList(),
    ) = CloudCall("req-1", turns, identity, listOf(hdfc), sink)
}
