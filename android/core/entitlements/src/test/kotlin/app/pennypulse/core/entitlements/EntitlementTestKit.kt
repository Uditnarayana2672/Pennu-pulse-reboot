package app.pennypulse.core.entitlements

import android.content.Context
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.HttpReply
import app.pennypulse.core.auth.ServerConfig
import app.pennypulse.core.auth.ServerHttp
import app.pennypulse.core.auth.SignInResult
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

val T0: Instant = Instant.parse("2026-11-20T10:00:00Z")
const val SID = "a1b2c3d4e5f6a7b8a1b2c3d4e5f6a7b8a1b2c3d4e5f6a7b8a1b2c3d4e5f6a7b8"

fun Instant.plusDays(d: Long): Instant = plus(Duration.ofDays(d))

class MutableClock(var now: Instant = T0) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?) = this

    override fun instant(): Instant = now
}

class FakeMonotonic(var elapsed: Long = 1_000, var boot: String = "boot-1") : Monotonic {
    override fun elapsedMillis(): Long = elapsed

    override fun bootId(): String = boot

    fun advance(d: Duration) {
        elapsed += d.toMillis()
    }
}

class MemoryStore(var token: String? = null, var anchor: TimeAnchor = TimeAnchor.NONE, var usage: Usage? = null) : EntitlementStore {
    override suspend fun read() = StoredEntitlement(token, anchor, usage)

    override suspend fun writeToken(tokenJson: String?) {
        token = tokenJson
    }

    override suspend fun writeAnchor(anchor: TimeAnchor) {
        this.anchor = anchor
    }

    override suspend fun writeUsage(usage: Usage?) {
        this.usage = usage
    }

    override suspend fun clear() {
        token = null
        usage = null
    }
}

class FakeAuth(initial: AuthState) : AuthSession {
    private val flow = MutableStateFlow(initial)
    override val state: StateFlow<AuthState> = flow

    fun set(s: AuthState) {
        flow.value = s
    }

    override suspend fun signIn(activityContext: Context): SignInResult = error("not used")

    override suspend fun signOut() {
        flow.value = AuthState.SignedOut
    }

    override suspend fun accessToken(forceRefresh: Boolean): String? = if (flow.value is AuthState.SignedIn) "session" else null
}

class ScriptedHttp(vararg replies: Any) : ServerHttp {
    private val script = ArrayDeque(replies.toList())
    var calls = 0

    override suspend fun post(url: String, body: String, bearer: String?): HttpReply {
        calls++
        return when (val next = script.removeFirstOrNull() ?: error("no scripted reply")) {
            is HttpReply -> next
            is IOException -> throw next
            else -> error("bad script")
        }
    }

    fun enqueue(vararg more: Any) = script.addAll(more.toList())
}

/** Makes tokens the way the server does: ECDSA P-256 / SHA-256, DER signature, base64 payload, envelope JSON. */
class TokenMaker(val keyId: String = "ent-test") {
    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    val pinned: Map<String, String> = mapOf(keyId to Base64.getEncoder().encodeToString(pair.public.encoded))

    fun payload(
        sid: String = SID,
        plan: String = "pro",
        serverTime: Instant = T0,
        graceUntil: Instant = serverTime.plusDays(7),
        validUntil: Instant? = serverTime.plusDays(30),
        grants: String = DEFAULT_GRANTS,
        packs: String = "[]",
        version: Int = 1,
    ): String =
        """{"v":$version,"sid":"$sid","plan":"$plan","packs":$packs,"grants":$grants,"matrixVersion":3,""" +
            """"validUntil":${validUntil?.let { "\"$it\"" } ?: "null"},"offlineGraceUntil":"$graceUntil","serverTime":"$serverTime"}"""

    fun envelope(payload: String, keyId: String = this.keyId, signWith: PrivateKey = pair.private): String {
        val bytes = payload.toByteArray()
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(signWith)
            update(bytes)
            sign()
        }
        val b64 = Base64.getEncoder()
        return """{"keyId":"$keyId","payload":"${b64.encodeToString(bytes)}","signature":"${b64.encodeToString(signature)}"}"""
    }

    fun otherKey(): PrivateKey = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair().private

    companion object {
        const val DEFAULT_GRANTS =
            """[{"key":"cloud_allowance","source":"plan","limit":250,"validUntil":null},{"key":"voice_cloud","source":"plan","limit":null,"validUntil":null}]"""
    }
}

fun grant(key: String, source: GrantSource, limit: Int? = null, until: Instant? = null) = Grant(key, source, limit, until)

val CONFIG = ServerConfig("https://server.example/functions/v1", "web")
