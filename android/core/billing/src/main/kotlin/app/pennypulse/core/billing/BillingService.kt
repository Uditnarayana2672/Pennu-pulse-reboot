package app.pennypulse.core.billing

import android.app.Activity
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.IntegrityBinding
import app.pennypulse.core.auth.IntegrityResult
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.auth.ServerResult
import app.pennypulse.core.entitlements.Accepted
import app.pennypulse.core.entitlements.EntitlementApplier
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Buying, restoring and refunding (LLD 14 §5). The phone never decides it is paid (S6-C5): every purchase token goes to the server,
 * which asks Google, acknowledges, and returns a signed entitlement that [EntitlementApplier] checks. The app never acknowledges.
 */
class BillingService(
    private val gateway: PlayGateway,
    private val auth: AuthSession,
    private val client: ServerClient,
    private val applier: EntitlementApplier,
    private val gate: FeatureGate,
    private val prefs: BillingPrefs,
    private val integrity: IntegrityTokenSource,
    private val scope: CoroutineScope,
) : BillingPort {
    private val verifying = Mutex()
    private val priceState = MutableStateFlow(Prices())
    private val eventFlow = MutableSharedFlow<BillingEvent>(extraBufferCapacity = EVENT_BUFFER)
    private val offerState = MutableStateFlow(prefs.packOfferPending)

    override val prices: StateFlow<Prices> = priceState.asStateFlow()
    override val events: SharedFlow<BillingEvent> = eventFlow.asSharedFlow()
    override val packOfferPending: StateFlow<Boolean> = offerState.asStateFlow()

    /** Listens for Play's answers, and confirms what the account already owns whenever someone is signed in (new phone, reinstall, app start). */
    fun start() {
        scope.launch { gateway.updates.collect { handle(it) } }
        scope.launch { auth.state.collect { if (it is AuthState.SignedIn) restoreNow(announce = false) } }
    }

    override suspend fun loadPrices() {
        (gateway.prices() as? PlayResult.Ok)?.let { priceState.value = Prices(it.value) }
    }

    @Suppress("ReturnCount")
    override suspend fun buy(activity: Activity, product: Product): BuyStart {
        val signedIn = auth.state.value as? AuthState.SignedIn ?: return BuyStart.NeedsSignIn
        if (product == Product.SLM_PACK) {
            when (gate.canUse(FeatureKeys.SLM_LOGGING)) {
                GateDecision.Allowed -> return BuyStart.AlreadyOwned
                GateDecision.Unsupported, GateDecision.Hidden -> return BuyStart.NotAvailable // PP-D93, kill switch (S6-C13)
                else -> Unit
            }
        }
        return when (val launched = gateway.launch(activity, product, signedIn.sid)) {
            is PlayResult.Ok -> BuyStart.Started
            is PlayResult.Failed -> when (launched.failure) {
                PlayFailure.ALREADY_OWNED -> BuyStart.AlreadyOwned.also { scope.launch { restoreNow(announce = false) } }
                PlayFailure.ITEM_UNAVAILABLE -> BuyStart.NotAvailable
                PlayFailure.UNAVAILABLE, PlayFailure.NETWORK -> BuyStart.Unavailable
                PlayFailure.USER_CANCELED -> BuyStart.Failed(PlayFailure.USER_CANCELED.name)
                PlayFailure.OTHER -> BuyStart.Failed("play_${launched.code}")
            }
        }
    }

    override suspend fun restore(): RestoreOutcome = restoreNow(announce = true)

    override suspend fun refundPack(): RefundOutcome {
        val signedIn = auth.state.value as? AuthState.SignedIn ?: return RefundOutcome.NeedsSignIn
        val token = when (val t = integrity.token(IntegrityBinding.of("refund-pack:${signedIn.sid}"))) {
            is IntegrityResult.Ok -> t.token
            is IntegrityResult.Unavailable -> return RefundOutcome.Failed(t.code)
        }
        val body = buildJsonObject {
            put("reason", "model_failed")
            put("integrityToken", token)
        }
        return when (val r = client.post("refund-pack", body)) {
            is ServerResult.Failed -> when (r.error.code) {
                "NotFound" -> RefundOutcome.NothingToRefund
                "AlreadyRefunded" -> RefundOutcome.AlreadyRefunded
                else -> RefundOutcome.Failed(r.error.code)
            }
            is ServerResult.Ok -> {
                val applied = r.value["entitlement"]?.let { applier.accept(it.toString()) }
                if (applied == Accepted.Applied) RefundOutcome.Refunded else RefundOutcome.Failed("entitlement_not_applied")
            }
        }
    }

    override fun packOfferShown() {
        prefs.packOfferPending = false
        offerState.value = false
    }

    // ------------------------------------------------------------------ Play's answers
    private suspend fun handle(update: PurchaseUpdate) {
        when (update.failure) {
            null -> processPurchases(update.purchases)
            PlayFailure.USER_CANCELED -> eventFlow.emit(BillingEvent.Cancelled)
            PlayFailure.ALREADY_OWNED -> {
                restoreNow(announce = false)
                eventFlow.emit(BillingEvent.AlreadyOwned)
            }
            else -> eventFlow.emit(BillingEvent.Failed(update.failure.name))
        }
    }

    private suspend fun processPurchases(purchases: List<OwnedPurchase>) {
        val known = purchases.mapNotNull { p -> Product.byId(p.productId)?.let { it to p } }
        known.filter { it.second.state == OwnedState.PENDING }.forEach { eventFlow.emit(BillingEvent.Pending(it.first)) }
        val paid = known.filter { it.second.state == OwnedState.PURCHASED }
        if (paid.isEmpty()) return
        when (val v = verify(paid.map { it.second })) {
            is Verification.NotNow -> paid.forEach { eventFlow.emit(BillingEvent.ConfirmingLater(it.first)) }
            is Verification.Done -> for ((product, _) in paid) {
                when (v.statusOf(product)) {
                    STATUS_OK -> onPurchased(product)
                    STATUS_PENDING -> eventFlow.emit(BillingEvent.Pending(product))
                    else -> eventFlow.emit(BillingEvent.Failed(v.statusOf(product) ?: "not_confirmed"))
                }
            }
        }
    }

    /** The local model offer: once, right after the first Pro or Max purchase, and never where it cannot be sold (PP-D82, S6-C13). */
    private suspend fun onPurchased(product: Product) {
        if (product.isSubscription && !prefs.firstSubscriptionHandled) {
            prefs.firstSubscriptionHandled = true
            if (gate.canUse(FeatureKeys.SLM_LOGGING) == GateDecision.Locked) {
                prefs.packOfferPending = true
                offerState.value = true
            }
        }
        if (product == Product.SLM_PACK) packOfferShown()
        eventFlow.emit(BillingEvent.Purchased(product))
    }

    // ------------------------------------------------------------------ restore
    private suspend fun restoreNow(announce: Boolean): RestoreOutcome {
        if (auth.state.value !is AuthState.SignedIn) return RestoreOutcome.NeedsSignIn
        val owned = when (val o = gateway.owned()) {
            is PlayResult.Ok -> o.value
            is PlayResult.Failed -> return RestoreOutcome.NotNow
        }
        val candidates = owned.filter { it.state == OwnedState.PURCHASED && Product.byId(it.productId) != null }
        if (candidates.isEmpty()) return RestoreOutcome.NothingToRestore
        var confirmed = 0
        for (batch in candidates.chunked(MAX_PER_CALL)) {
            val v = verify(batch)
            if (v !is Verification.Done) return RestoreOutcome.NotNow
            val ok = batch.filter { v.statusOf(Product.byId(it.productId)!!) == STATUS_OK }
            confirmed += ok.size
            // A subscription that already exists means a later purchase is not "the first": no pack offer for it.
            if (ok.any { Product.byId(it.productId)?.isSubscription == true }) prefs.firstSubscriptionHandled = true
        }
        if (announce && confirmed > 0) eventFlow.emit(BillingEvent.Restored(confirmed))
        return if (confirmed > 0) RestoreOutcome.Restored(confirmed) else RestoreOutcome.NothingToRestore
    }

    // ------------------------------------------------------------------ the server
    private sealed interface Verification {
        data class NotNow(val code: String) : Verification

        class Done(private val byProduct: Map<String, String>) : Verification {
            fun statusOf(product: Product): String? = byProduct[product.id]
        }
    }

    private suspend fun verify(purchases: List<OwnedPurchase>): Verification = verifying.withLock {
        val body = buildJsonObject {
            put(
                "purchases",
                buildJsonArray {
                    purchases.forEach { p ->
                        add(
                            buildJsonObject {
                                put("productId", p.productId)
                                put("purchaseToken", p.token)
                            },
                        )
                    }
                },
            )
        }
        when (val r = client.post("billing-verify", body)) {
            is ServerResult.Failed -> Verification.NotNow(r.error.code)
            is ServerResult.Ok -> {
                val entitlement = r.value["entitlement"]?.jsonObject
                if (entitlement == null || applier.accept(entitlement.toString()) != Accepted.Applied) {
                    Verification.NotNow("entitlement_not_applied")
                } else {
                    Verification.Done(statuses(r.value["results"]))
                }
            }
        }
    }

    private fun statuses(results: kotlinx.serialization.json.JsonElement?): Map<String, String> =
        (results as? JsonArray).orEmpty().mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            val id = o["productId"]?.jsonPrimitive?.content ?: return@mapNotNull null
            id to (o["status"]?.jsonPrimitive?.content ?: "unknown")
        }.toMap()

    private fun JsonArray?.orEmpty(): JsonArray = this ?: JsonArray(emptyList())

    private companion object {
        const val STATUS_OK = "ok"
        const val STATUS_PENDING = "pending"
        const val MAX_PER_CALL = 20
        const val EVENT_BUFFER = 16
    }
}
