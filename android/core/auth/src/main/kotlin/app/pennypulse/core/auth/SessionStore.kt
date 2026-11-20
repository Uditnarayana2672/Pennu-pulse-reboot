package app.pennypulse.core.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.Instant
import kotlinx.coroutines.flow.first

/** Everything the phone keeps about being signed in (S6-C19: DataStore; the refresh token is encrypted). */
data class StoredSession(
    val sid: String,
    val accountEmail: String?,
    val sessionToken: String,
    val sessionExpiresAt: Instant,
    val refreshToken: String,
    val refreshExpiresAt: Instant,
)

interface SessionStore {
    suspend fun read(): StoredSession?

    suspend fun write(session: StoredSession)

    suspend fun clear()
}

class DataStoreSessionStore(private val store: DataStore<Preferences>, private val box: SecretBox) : SessionStore {
    override suspend fun read(): StoredSession? {
        val p = store.data.first()
        val sid = p[SID] ?: return null
        val refresh = p[REFRESH]?.let(box::decrypt) ?: return null // key gone or file copied to another phone: sign in again
        return StoredSession(
            sid = sid,
            accountEmail = p[EMAIL],
            sessionToken = p[SESSION] ?: return null,
            sessionExpiresAt = Instant.ofEpochMilli(p[SESSION_EXPIRES] ?: return null),
            refreshToken = refresh,
            refreshExpiresAt = Instant.ofEpochMilli(p[REFRESH_EXPIRES] ?: return null),
        )
    }

    override suspend fun write(session: StoredSession) {
        store.edit {
            it[SID] = session.sid
            if (session.accountEmail != null) it[EMAIL] = session.accountEmail else it.remove(EMAIL)
            it[SESSION] = session.sessionToken
            it[SESSION_EXPIRES] = session.sessionExpiresAt.toEpochMilli()
            it[REFRESH] = box.encrypt(session.refreshToken)
            it[REFRESH_EXPIRES] = session.refreshExpiresAt.toEpochMilli()
        }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }

    private companion object {
        val SID = stringPreferencesKey("sid")
        val EMAIL = stringPreferencesKey("account_email")
        val SESSION = stringPreferencesKey("session_token")
        val SESSION_EXPIRES = longPreferencesKey("session_expires_at")
        val REFRESH = stringPreferencesKey("refresh_token_sealed")
        val REFRESH_EXPIRES = longPreferencesKey("refresh_expires_at")
    }
}
