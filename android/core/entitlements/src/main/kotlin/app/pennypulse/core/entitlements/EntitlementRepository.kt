package app.pennypulse.core.entitlements

import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.auth.ServerError
import app.pennypulse.core.auth.ServerResult
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.jsonObject

sealed interface Accepted {
    data object Applied : Accepted

    data class Rejected(val code: String) : Accepted
}

sealed interface RefreshOutcome {
    data object Refreshed : RefreshOutcome

    data object NotSignedIn : RefreshOutcome

    data object Offline : RefreshOutcome

    data class Failed(val code: String) : RefreshOutcome
}

/** All that billing needs from the entitlement: hand over a signed token from a live server reply. It cannot read the plan. */
fun interface EntitlementApplier {
    suspend fun accept(envelopeJson: String): Accepted
}

/**
 * The entitlement the phone is using: the last server-signed token that passed every check, cached with an offline grace.
 * The phone never decides it is paid (S6-C5): it only keeps what the server signed, and honours it by the trusted clock.
 */
class EntitlementRepository(
    private val verifier: EntitlementVerifier,
    private val store: EntitlementStore,
    private val client: ServerClient,
    private val auth: AuthSession,
    private val time: TrustedTime,
    private val usage: UsageTracker,
    initial: Entitlement?,
) : EntitlementSource,
    EntitlementApplier {
    private val lock = Mutex()
    private val current = MutableStateFlow(initial)

    /** The last accepted token, for screens that show the plan; use [view] for what may be honoured now. */
    val stored: StateFlow<Entitlement?> = current.asStateFlow()

    override fun view(): EntitlementView {
        val e = current.value ?: return EntitlementView.NONE
        // A token for another account (the user switched) is not this user's.
        if ((auth.state.value as? AuthState.SignedIn)?.sid != e.sid) return EntitlementView.NONE
        return e.effective(time.now())
    }

    /** A token from a live server reply (entitlement, billing-verify, refund-pack). Wrong, forged or older tokens change nothing. */
    override suspend fun accept(envelopeJson: String): Accepted = lock.withLock {
        val signedIn = auth.state.value as? AuthState.SignedIn ?: return@withLock Accepted.Rejected(SIGNED_OUT)
        val entitlement = when (val v = verifier.verify(envelopeJson)) {
            is Verified.Ok -> v.entitlement
            is Verified.Rejected -> return@withLock Accepted.Rejected(v.code)
        }
        if (entitlement.sid != signedIn.sid) return@withLock Accepted.Rejected(WRONG_ACCOUNT)
        val old = current.value
        if (old != null && old.sid == entitlement.sid && entitlement.serverTime.isBefore(old.serverTime)) return@withLock Accepted.Rejected(OLDER_THAN_STORED)
        store.writeToken(envelopeJson)
        current.value = entitlement
        time.sawServerTime(entitlement.serverTime)
        Accepted.Applied
    }

    suspend fun refresh(): RefreshOutcome {
        if (auth.state.value !is AuthState.SignedIn) return RefreshOutcome.NotSignedIn
        return when (val r = client.post("entitlement")) {
            is ServerResult.Failed -> when (r.error.code) {
                ServerError.NETWORK -> RefreshOutcome.Offline
                ServerError.SIGNED_OUT -> RefreshOutcome.NotSignedIn
                else -> RefreshOutcome.Failed(r.error.code)
            }
            is ServerResult.Ok -> {
                val envelope = r.value["entitlement"]?.jsonObject?.toString() ?: return RefreshOutcome.Failed(ServerError.BAD_REPLY)
                when (val a = accept(envelope)) {
                    Accepted.Applied -> RefreshOutcome.Refreshed
                    is Accepted.Rejected -> RefreshOutcome.Failed(a.code)
                }
            }
        }
    }

    /** At app start and when the app comes to the front: ask again if the last word is old, or there is none. */
    suspend fun refreshIfStale(): RefreshOutcome {
        val e = current.value
        val stale = e == null || Duration.between(e.serverTime, time.now()) >= STALE_AFTER
        return if (stale) refresh() else RefreshOutcome.Refreshed
    }

    /** Signing out: the paid tier leaves the phone. Local data is never touched. */
    suspend fun clear() = lock.withLock {
        store.clear()
        current.value = null
        usage.clear()
    }

    companion object {
        const val SIGNED_OUT = "signed_out"
        const val WRONG_ACCOUNT = "entitlement_wrong_account"
        const val OLDER_THAN_STORED = "entitlement_older_than_stored"
        private val STALE_AFTER: Duration = Duration.ofHours(6)
    }
}
