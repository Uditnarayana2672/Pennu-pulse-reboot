package app.pennypulse.core.auth

import android.content.Context
import kotlinx.coroutines.flow.StateFlow

sealed interface AuthState {
    data object SignedOut : AuthState

    /** [accountEmail] stays on the phone (Drive uses it to stay on the same Google account); the server never sees it. */
    data class SignedIn(val sid: String, val accountEmail: String?) : AuthState {
        /** What Settings shows as the Support ID: enough for support to find the user, not the whole scrambled id. */
        val supportId: String get() = sid.take(SUPPORT_ID_LENGTH)
    }
}

sealed interface SignInResult {
    data class Done(val state: AuthState.SignedIn) : SignInResult

    data object Cancelled : SignInResult

    /** The Google web client id is not set in this build yet. */
    data object NotConfigured : SignInResult

    data object NoGoogleAccount : SignInResult

    data class GoogleFailed(val code: String) : SignInResult

    /** Play Integrity said no, or could not be reached (sideloaded build, no Play Store, network). */
    data class DeviceNotVerified(val code: String) : SignInResult

    data class ServerRejected(val code: String) : SignInResult

    data object Network : SignInResult
}

/**
 * Who the user is to the server, if they chose to sign in (PP-D30). Signing in is asked for at three moments only:
 * turning on Drive backup, using cloud AI, buying a plan. Signing out removes the session and never touches local data.
 */
interface AuthSession {
    val state: StateFlow<AuthState>

    /** Needs an Activity context for Google's account sheet. */
    suspend fun signIn(activityContext: Context): SignInResult

    suspend fun signOut()

    /** A session token good for at least a minute, refreshed if needed; null when signed out or when it cannot be refreshed now. */
    suspend fun accessToken(forceRefresh: Boolean = false): String?
}

internal const val SUPPORT_ID_LENGTH = 8
