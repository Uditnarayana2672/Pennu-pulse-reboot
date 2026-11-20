package app.pennypulse.core.billing

import android.app.Activity
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** What happened to a purchase, for the screen to show. Results arrive here because Play answers after the purchase sheet closes. */
sealed interface BillingEvent {
    /** Verified by the server; the entitlement is already applied. */
    data class Purchased(val product: Product) : BillingEvent

    /** Play is waiting for payment (for example cash or a slow bank). Nothing is granted yet; it completes by itself. */
    data class Pending(val product: Product) : BillingEvent

    data object Cancelled : BillingEvent

    /** Paid, but the server could not confirm right now. It is retried when the app next starts, well inside Play's 3 days. */
    data class ConfirmingLater(val product: Product) : BillingEvent

    /** The person already owned it; their plan has been restored. */
    data object AlreadyOwned : BillingEvent

    data class Restored(val count: Int) : BillingEvent

    data class Failed(val code: String) : BillingEvent
}

sealed interface BuyStart {
    /** Play's sheet is open; the result comes as a [BillingEvent]. */
    data object Started : BuyStart

    /** Buying is the third moment the app asks for Google sign-in (PP-D30): sign in, then call again. */
    data object NeedsSignIn : BuyStart

    /** Not for sale here: the local model on a phone that cannot run it (PP-D93), a kill-switched product, or Play does not list it. */
    data object NotAvailable : BuyStart

    data object AlreadyOwned : BuyStart

    /** Play Billing is not available right now (no Play Store, offline, service down). */
    data object Unavailable : BuyStart

    data class Failed(val code: String) : BuyStart
}

sealed interface RestoreOutcome {
    data class Restored(val count: Int) : RestoreOutcome

    data object NothingToRestore : RestoreOutcome

    data object NeedsSignIn : RestoreOutcome

    /** Play or the server could not be reached; it is tried again at the next start. */
    data object NotNow : RestoreOutcome
}

sealed interface RefundOutcome {
    data object Refunded : RefundOutcome

    data object NothingToRefund : RefundOutcome

    /** Once per account, for ever (PP-D88). */
    data object AlreadyRefunded : RefundOutcome

    data object NeedsSignIn : RefundOutcome

    data class Failed(val code: String) : RefundOutcome
}

/** Everything the screens need from billing. Nothing here reads the plan: ask the gate for that. */
interface BillingPort {
    /** Play's live prices; empty until loaded. Never hard-coded (PP-D83). */
    val prices: StateFlow<Prices>

    val events: SharedFlow<BillingEvent>

    /** True from the first successful Pro or Max purchase until the person has seen the local model offer (PP-D82). Shown once. */
    val packOfferPending: StateFlow<Boolean>

    suspend fun loadPrices()

    suspend fun buy(activity: Activity, product: Product): BuyStart

    /** Looks at what this Google account owns in Play and asks the server to confirm it, for a new phone or a reinstall. */
    suspend fun restore(): RestoreOutcome

    /** The local model could not run on this phone: ask the server to refund and revoke the pack (PP-D88, S6-C14). */
    suspend fun refundPack(): RefundOutcome

    /** The offer has been shown: do not show it again. */
    fun packOfferShown()
}
