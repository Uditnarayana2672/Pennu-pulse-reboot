package app.pennypulse.core.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/** "Sign in with Google" through Credential Manager. The user taps a button, so the explicit sign-in option is used. */
class CredentialManagerGoogleId(private val webClientId: String) : GoogleIdSource {
    override suspend fun idToken(activityContext: Context): GoogleIdResult {
        val request = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build()).build()
        return try {
            val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleIdResult.Ok(google.idToken, google.id)
            } else {
                GoogleIdResult.Failed("unexpected_credential")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleIdResult.Cancelled
        } catch (_: NoCredentialException) {
            GoogleIdResult.NoAccount
        } catch (e: GetCredentialException) {
            GoogleIdResult.Failed(e.type)
        } catch (_: GoogleIdTokenParsingException) {
            GoogleIdResult.Failed("bad_google_token")
        }
    }
}
