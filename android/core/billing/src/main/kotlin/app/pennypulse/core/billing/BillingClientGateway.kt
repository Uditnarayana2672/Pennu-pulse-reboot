package app.pennypulse.core.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The real [PlayGateway] over Play Billing 9.1. Pending purchases are enabled for one-time products (the local model pack).
 * The app never acknowledges or consumes: the server does, after checking with Google (S6-C5).
 */
class BillingClientGateway(context: Context) : PlayGateway {
    private val sink = MutableSharedFlow<PurchaseUpdate>(extraBufferCapacity = UPDATE_BUFFER)
    override val updates: SharedFlow<PurchaseUpdate> = sink.asSharedFlow()

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases ->
            sink.tryEmit(PurchaseUpdate(failureOf(result), purchases.orEmpty().mapNotNull(::owned)))
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private val connecting = Mutex()
    private val details = mutableMapOf<Product, ProductDetails>()

    private suspend fun connected(): Boolean = connecting.withLock {
        if (client.isReady) return@withLock true
        suspendCancellableCoroutine { cont ->
            client.startConnection(
                object : BillingClientStateListener {
                    override fun onBillingSetupFinished(result: BillingResult) {
                        if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                    }

                    override fun onBillingServiceDisconnected() = Unit // auto reconnection is on
                },
            )
        }
    }

    override suspend fun prices(): PlayResult<Map<Product, PlayPrice>> {
        if (!connected()) return PlayResult.Failed(PlayFailure.UNAVAILABLE)
        val all = mutableMapOf<Product, PlayPrice>()
        for (type in listOf(BillingClient.ProductType.SUBS, BillingClient.ProductType.INAPP)) {
            when (val part = pricesOf(type)) {
                is PlayResult.Ok -> all += part.value
                is PlayResult.Failed -> return part
            }
        }
        return PlayResult.Ok(all)
    }

    private suspend fun pricesOf(type: String): PlayResult<Map<Product, PlayPrice>> {
        val wanted = Product.entries.filter { it.isSubscription == (type == BillingClient.ProductType.SUBS) }
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            wanted.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it.id).setProductType(type).build() },
        ).build()
        val result = client.queryProductDetails(params)
        failureOf(result.billingResult)?.let { return PlayResult.Failed(it, result.billingResult.responseCode) }
        val found = result.productDetailsList.orEmpty().mapNotNull { d ->
            val product = Product.byId(d.productId)
            val price = priceOf(d)
            if (product == null || price == null) null else Triple(product, d, price)
        }
        found.forEach { (product, d, _) -> details[product] = d }
        return PlayResult.Ok(found.associate { (product, _, price) -> product to price })
    }

    override suspend fun owned(): PlayResult<List<OwnedPurchase>> {
        if (!connected()) return PlayResult.Failed(PlayFailure.UNAVAILABLE)
        val all = mutableListOf<OwnedPurchase>()
        for (type in listOf(BillingClient.ProductType.SUBS, BillingClient.ProductType.INAPP)) {
            val result = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build())
            failureOf(result.billingResult)?.let { return PlayResult.Failed(it, result.billingResult.responseCode) }
            all += result.purchasesList.mapNotNull(::owned)
        }
        return PlayResult.Ok(all)
    }

    override suspend fun launch(activity: Activity, product: Product, accountId: String): PlayResult<Unit> {
        if (details[product] == null) {
            (prices() as? PlayResult.Failed)?.let { return it }
        }
        val detail = details[product] ?: return PlayResult.Failed(PlayFailure.ITEM_UNAVAILABLE)
        val offerToken = if (product.isSubscription) baseOffer(detail)?.offerToken else detail.oneTimeOffer()?.offerToken
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(detail).apply { offerToken?.let(::setOfferToken) }.build()
        val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(productParams)).setObfuscatedAccountId(accountId).build()
        val result = client.launchBillingFlow(activity, flow)
        return failureOf(result)?.let { PlayResult.Failed(it, result.responseCode) } ?: PlayResult.Ok(Unit)
    }

    private fun baseOffer(d: ProductDetails): ProductDetails.SubscriptionOfferDetails? =
        d.subscriptionOfferDetails.orEmpty().let { offers -> offers.firstOrNull { it.offerId == null } ?: offers.firstOrNull() }

    @Suppress("DEPRECATION")
    private fun ProductDetails.oneTimeOffer(): ProductDetails.OneTimePurchaseOfferDetails? =
        oneTimePurchaseOfferDetailsList?.firstOrNull() ?: oneTimePurchaseOfferDetails

    private fun priceOf(d: ProductDetails): PlayPrice? =
        if (d.productType == BillingClient.ProductType.SUBS) {
            // The recurring price: the last phase of the base offer (earlier phases are free trials or introductory prices).
            baseOffer(d)?.pricingPhases?.pricingPhaseList?.lastOrNull()?.let { PlayPrice(it.formattedPrice, it.priceAmountMicros, it.priceCurrencyCode) }
        } else {
            d.oneTimeOffer()?.let { PlayPrice(it.formattedPrice, it.priceAmountMicros, it.priceCurrencyCode) }
        }

    private fun owned(p: Purchase): OwnedPurchase? {
        val id = p.products.firstOrNull() ?: return null
        val state = when (p.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> OwnedState.PURCHASED
            Purchase.PurchaseState.PENDING -> OwnedState.PENDING
            else -> return null
        }
        return OwnedPurchase(id, p.purchaseToken, state, p.isAcknowledged)
    }

    private fun failureOf(result: BillingResult): PlayFailure? = when (result.responseCode) {
        BillingClient.BillingResponseCode.OK -> null
        BillingClient.BillingResponseCode.USER_CANCELED -> PlayFailure.USER_CANCELED
        BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> PlayFailure.ALREADY_OWNED
        BillingClient.BillingResponseCode.NETWORK_ERROR, BillingClient.BillingResponseCode.SERVICE_TIMEOUT -> PlayFailure.NETWORK
        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
        BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
        BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED,
        -> PlayFailure.UNAVAILABLE
        BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> PlayFailure.ITEM_UNAVAILABLE
        else -> PlayFailure.OTHER
    }

    private companion object {
        const val UPDATE_BUFFER = 16
    }
}
