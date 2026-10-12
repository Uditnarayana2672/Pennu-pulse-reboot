package app.pennypulse.core.backup

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

class NeedsDriveConsentException(val pendingIntent: PendingIntent?) : Exception("Google Drive consent is required; open backup settings to reconnect.")

class GoogleDriveAuthorization @Inject constructor(@ApplicationContext private val context: Context, private val preferences: BackupPreferences) {
    // AuthorizationResult exposes no supported account identity API. Never infer an email.
    val connectedAccountLabel: String
        get() = preferences.state.value.connectedAccount ?: "Connected Google account"

    /** Uses the UI-selected account; caller launches any returned pendingIntent. */
    suspend fun authorize(activity: Activity): AuthorizationResult =
        Identity.getAuthorizationClient(activity).authorize(request(selectAccount = true)).awaitResult()

    fun parseResult(intent: Intent): AuthorizationResult =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(intent)

    suspend fun authorizeSilently(): String {
        val result = Identity.getAuthorizationClient(context)
            .authorize(request(selectAccount = false)).awaitResult()
        if (result.hasResolution()) throw NeedsDriveConsentException(result.pendingIntent)
        check(result.grantedScopes.contains(APP_DATA_SCOPE)) { "Drive app data scope was not granted" }
        return result.accessToken?.takeIf { it.isNotBlank() }
            ?: error("Google authorization returned no access token")
    }

    private fun request(selectAccount: Boolean): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(APP_DATA_SCOPE)))
            .setOptOutIncludingGrantedScopes(true)
            .apply {
                val account = preferences.state.value.connectedAccount
                if (!account.isNullOrBlank()) {
                    setAccount(Account(account, "com.google"))
                } else if (selectAccount) {
                    setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
                }
            }.build()

    companion object {
        const val APP_DATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
