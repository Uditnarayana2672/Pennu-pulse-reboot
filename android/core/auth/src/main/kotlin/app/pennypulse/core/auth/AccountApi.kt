package app.pennypulse.core.auth

sealed interface DeleteOutcome {
    data object Deleted : DeleteOutcome

    data object NeedsSignIn : DeleteOutcome

    data object Offline : DeleteOutcome

    data class Failed(val code: String) : DeleteOutcome
}

/**
 * Deleting the account removes the scrambled id, purchases, grants and usage on the server (LLD 14 §6). The data on the phone is
 * untouched: that is a separate choice ("Delete all data"). A Play subscription is cancelled in Play, not here.
 */
class AccountApi(private val client: ServerClient, private val auth: AuthSession) {
    suspend fun deleteAccount(): DeleteOutcome = when (val r = client.post("account-delete")) {
        is ServerResult.Ok -> {
            auth.signOut() // the paid tier leaves the phone through the same path as any sign-out
            DeleteOutcome.Deleted
        }
        is ServerResult.Failed -> when (r.error.code) {
            ServerError.SIGNED_OUT -> DeleteOutcome.NeedsSignIn
            ServerError.NETWORK -> DeleteOutcome.Offline
            else -> DeleteOutcome.Failed(r.error.code)
        }
    }
}
