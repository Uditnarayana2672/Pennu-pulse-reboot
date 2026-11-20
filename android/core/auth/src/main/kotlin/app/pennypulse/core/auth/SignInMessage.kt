package app.pennypulse.core.auth

import android.content.Context

/** Why signing in did not work, in words the person can act on; null when they simply closed Google's sheet. */
fun signInMessage(context: Context, result: SignInResult): String? = when (result) {
    SignInResult.Cancelled -> null
    SignInResult.Network -> context.getString(R.string.signin_offline)
    is SignInResult.DeviceNotVerified -> context.getString(R.string.signin_device)
    SignInResult.NotConfigured, SignInResult.NoGoogleAccount, is SignInResult.GoogleFailed, is SignInResult.ServerRejected, is SignInResult.Done ->
        context.getString(R.string.signin_failed)
}
