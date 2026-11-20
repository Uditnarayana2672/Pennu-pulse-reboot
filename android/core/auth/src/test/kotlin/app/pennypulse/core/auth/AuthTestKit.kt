package app.pennypulse.core.auth

import android.content.Context
import android.content.ContextWrapper
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

val T0: Instant = Instant.parse("2026-11-20T10:00:00Z")

class MutableClock(var now: Instant = T0) : Clock() {
    override fun getZone() = ZoneOffset.UTC

    override fun withZone(zone: java.time.ZoneId?) = this

    override fun instant(): Instant = now

    fun advanceSeconds(s: Long) {
        now = now.plusSeconds(s)
    }
}

class FakeStore(var saved: StoredSession? = null) : SessionStore {
    var writes = 0
    var cleared = 0

    override suspend fun read() = saved

    override suspend fun write(session: StoredSession) {
        saved = session
        writes++
    }

    override suspend fun clear() {
        saved = null
        cleared++
    }
}

class FakeGoogle(var result: GoogleIdResult = GoogleIdResult.Ok("id-token-1", "me@example.com")) : GoogleIdSource {
    var calls = 0

    override suspend fun idToken(activityContext: Context): GoogleIdResult {
        calls++
        return result
    }
}

class FakeIntegrity(var result: ((String) -> IntegrityResult) = { IntegrityResult.Ok("integrity-for-$it") }) : IntegrityTokenSource {
    val bindings = mutableListOf<String>()

    override suspend fun token(binding: String): IntegrityResult {
        bindings += binding
        return result(binding)
    }
}

class SentRequest(val url: String, val body: String, val bearer: String?)

/** Scripted server: replies are taken in order; a Throwable in the script is thrown (network failure). */
class FakeHttp(vararg replies: Any) : ServerHttp {
    private val script = ArrayDeque(replies.toList())
    val sent = mutableListOf<SentRequest>()

    override suspend fun post(url: String, body: String, bearer: String?): HttpReply {
        sent += SentRequest(url, body, bearer)
        return when (val next = script.removeFirstOrNull() ?: error("no scripted reply for $url")) {
            is HttpReply -> next
            is Throwable -> throw next
            else -> error("bad script entry")
        }
    }

    fun enqueue(vararg more: Any) = script.addAll(more.toList())
}

val Offline = IOException("offline")

fun authReply(sid: String = "a".repeat(64), session: String = "session-1", sessionTtlSeconds: Long = 900, refresh: String = "refresh-1", now: Instant = T0) =
    HttpReply(
        200,
        """{"sid":"$sid","plan":"free","session":{"token":"$session","expiresAt":"${now.plusSeconds(sessionTtlSeconds)}"},""" +
            """"refresh":{"token":"$refresh","expiresAt":"${now.plusSeconds(60L * 86_400)}"},"serverTime":"$now"}""",
    )

fun errorReply(status: Int, code: String, extra: String = "") =
    HttpReply(status, """{"error":{"code":"$code","message":"x"${if (extra.isEmpty()) "" else ",$extra"}}}""")

val FakeContext: Context = ContextWrapper(null)

val CONFIG = ServerConfig("https://server.example/functions/v1", "web-client-id")

fun storedSession(
    sid: String = "a".repeat(64),
    session: String = "session-1",
    sessionExpiresAt: Instant = T0.plusSeconds(900),
    refresh: String = "refresh-1",
    refreshExpiresAt: Instant = T0.plusSeconds(60L * 86_400),
) = StoredSession(sid, "me@example.com", session, sessionExpiresAt, refresh, refreshExpiresAt)
