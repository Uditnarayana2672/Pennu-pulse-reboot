package app.pennypulse.core.auth

import android.content.Context
import java.io.IOException
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Sign-in (Google ID token + Play Integrity -> auth-exchange) and the session after it: a 15-minute session token and
 * a rotating refresh token. The Google account email never leaves the phone.
 */
class DefaultAuthSession(
    private val config: ServerConfig,
    private val http: ServerHttp,
    private val google: GoogleIdSource,
    private val integrity: IntegrityTokenSource,
    private val store: SessionStore,
    private val clock: Clock,
    initial: StoredSession?,
) : AuthSession {
    private val lock = Mutex()
    private var session: StoredSession? = initial
    private val current = MutableStateFlow(stateOf(initial))
    override val state: StateFlow<AuthState> = current.asStateFlow()

    override suspend fun signIn(activityContext: Context): SignInResult {
        if (!config.signInConfigured) return SignInResult.NotConfigured
        val google = when (val g = google.idToken(activityContext)) {
            is GoogleIdResult.Ok -> g
            GoogleIdResult.Cancelled -> return SignInResult.Cancelled
            GoogleIdResult.NoAccount -> return SignInResult.NoGoogleAccount
            is GoogleIdResult.Failed -> return SignInResult.GoogleFailed(g.code)
        }
        val integrityToken = when (val i = integrity.token(binding(google.idToken))) {
            is IntegrityResult.Ok -> i.token
            is IntegrityResult.Unavailable -> return SignInResult.DeviceNotVerified(i.code)
        }
        val body = buildJsonObject {
            put("idToken", google.idToken)
            put("integrityToken", integrityToken)
        }
        val reply = try {
            http.post(config.url("auth-exchange"), body.toString(), null)
        } catch (_: IOException) {
            return SignInResult.Network
        }
        val json = when (val r = reply.toResult()) {
            is ServerResult.Ok -> r.value
            is ServerResult.Failed ->
                return if (r.error.code == INTEGRITY_FAILED) SignInResult.DeviceNotVerified(r.error.code) else SignInResult.ServerRejected(r.error.code)
        }
        val stored = json.toSession(google.accountEmail) ?: return SignInResult.ServerRejected(ServerError.BAD_REPLY)
        lock.withLock {
            store.write(stored)
            session = stored
            current.value = stateOf(stored)
        }
        return SignInResult.Done(stateOf(stored) as AuthState.SignedIn)
    }

    override suspend fun signOut() = lock.withLock { clearLocked() }

    override suspend fun accessToken(forceRefresh: Boolean): String? = lock.withLock {
        val s = session ?: return@withLock null
        val now = clock.instant()
        if (!forceRefresh && now.isBefore(s.sessionExpiresAt.minusSeconds(REFRESH_MARGIN_SECONDS))) return@withLock s.sessionToken
        if (!now.isBefore(s.refreshExpiresAt)) {
            clearLocked()
            return@withLock null
        }
        // The server spends the old refresh token as soon as it answers. If the caller gives up meanwhile (screen closed,
        // timeout), the new one must still be saved, or the next refresh looks like a stolen token and signs the user out.
        withContext(NonCancellable) { refreshLocked(s) }
    }

    private suspend fun refreshLocked(s: StoredSession): String? {
        val reply = try {
            http.post(config.url("refresh"), buildJsonObject { put("refreshToken", s.refreshToken) }.toString(), null)
        } catch (_: IOException) {
            return null // offline: stay signed in, try again later
        }
        return when (val r = reply.toResult()) {
            is ServerResult.Ok -> {
                val next = r.value.toSession(s.accountEmail)
                if (next == null) {
                    null
                } else {
                    store.write(next)
                    session = next
                    next.sessionToken
                }
            }
            is ServerResult.Failed -> {
                // The server said this sign-in is over (revoked, expired, account deleted): do not keep a dead session.
                if (r.error.status == HTTP_UNAUTHORIZED) clearLocked()
                null
            }
        }
    }

    private suspend fun clearLocked() {
        store.clear()
        session = null
        current.value = AuthState.SignedOut
    }

    private fun JsonObject.toSession(email: String?): StoredSession? = try {
        val sessionJson = getValue("session").jsonObject
        val refreshJson = getValue("refresh").jsonObject
        StoredSession(
            sid = getValue("sid").jsonPrimitive.content,
            accountEmail = email,
            sessionToken = sessionJson.getValue("token").jsonPrimitive.content,
            sessionExpiresAt = Instant.parse(sessionJson.getValue("expiresAt").jsonPrimitive.content),
            refreshToken = refreshJson.getValue("token").jsonPrimitive.content,
            refreshExpiresAt = Instant.parse(refreshJson.getValue("expiresAt").jsonPrimitive.content),
        )
    } catch (_: NoSuchElementException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: java.time.format.DateTimeParseException) {
        null
    }

    private fun stateOf(s: StoredSession?): AuthState = if (s == null) AuthState.SignedOut else AuthState.SignedIn(s.sid, s.accountEmail)

    companion object {
        private const val REFRESH_MARGIN_SECONDS = 60L
        private const val HTTP_UNAUTHORIZED = 401
        private const val INTEGRITY_FAILED = "IntegrityFailed"

        /** The server checks this: the integrity token must be bound to the Google token it protects. */
        fun binding(idToken: String): String = IntegrityBinding.of(idToken)
    }
}
