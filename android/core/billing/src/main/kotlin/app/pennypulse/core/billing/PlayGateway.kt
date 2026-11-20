package app.pennypulse.core.billing

import android.app.Activity
import kotlinx.coroutines.flow.Flow

enum class OwnedState { PURCHASED, PENDING }

/** One purchase as Play's own cache reports it. [token] goes to the server and nowhere else. */
data class OwnedPurchase(val productId: String, val token: String, val state: OwnedState, val acknowledged: Boolean)

/** Why a Play call did not work, without Play's own codes leaking into the rest of the app. */
enum class PlayFailure { USER_CANCELED, ALREADY_OWNED, UNAVAILABLE, NETWORK, ITEM_UNAVAILABLE, OTHER }

sealed interface PlayResult<out T> {
    data class Ok<T>(val value: T) : PlayResult<T>

    data class Failed(val failure: PlayFailure, val code: Int = 0) : PlayResult<Nothing>
}

/** What Play's purchases-updated callback delivered: the outcome of a purchase flow, or a pending one completing. */
data class PurchaseUpdate(val failure: PlayFailure?, val purchases: List<OwnedPurchase>)

/** Port over Google Play Billing's BillingClient, so the rules above it are tested without Play. */
interface PlayGateway {
    val updates: Flow<PurchaseUpdate>

    suspend fun prices(): PlayResult<Map<Product, PlayPrice>>

    /** Everything this Google account owns in this app, as Play's cache has it (also what a new phone sees). */
    suspend fun owned(): PlayResult<List<OwnedPurchase>>

    /** Opens Play's purchase sheet. The result arrives on [updates]. [accountId] is the scrambled id the server will check. */
    suspend fun launch(activity: Activity, product: Product, accountId: String): PlayResult<Unit>
}
