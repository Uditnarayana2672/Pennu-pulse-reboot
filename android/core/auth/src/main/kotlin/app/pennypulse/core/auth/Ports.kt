package app.pennypulse.core.auth

import android.content.Context

sealed interface GoogleIdResult {
    /** [accountEmail] is only used on the phone. */
    data class Ok(val idToken: String, val accountEmail: String?) : GoogleIdResult

    data object Cancelled : GoogleIdResult

    data object NoAccount : GoogleIdResult

    data class Failed(val code: String) : GoogleIdResult
}

/** Port over Google's Credential Manager: one tap on "Sign in with Google" gives an ID token. */
interface GoogleIdSource {
    suspend fun idToken(activityContext: Context): GoogleIdResult
}

sealed interface IntegrityResult {
    data class Ok(val token: String) : IntegrityResult

    data class Unavailable(val code: String) : IntegrityResult
}

/** Port over Play Integrity. [binding] ties the token to the request it protects (see the server's integrity.ts). */
fun interface IntegrityTokenSource {
    suspend fun token(binding: String): IntegrityResult
}

/**
 * What a Play Integrity token is bound to, so it cannot be replayed on another request: base64url(SHA-256(text)). The server
 * computes the same value (functions/_shared/integrity.ts): the Google token for sign-in, "refund-pack:<sid>" for a refund.
 */
object IntegrityBinding {
    fun of(text: String): String =
        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()))
}

/** Port over the Android Keystore: encrypts the refresh token so a copy of the app's files is not enough to use it. */
interface SecretBox {
    fun encrypt(plain: String): String

    /** Null when the text was not produced by this box or the key is gone (then the user just signs in again). */
    fun decrypt(sealed: String): String?
}
