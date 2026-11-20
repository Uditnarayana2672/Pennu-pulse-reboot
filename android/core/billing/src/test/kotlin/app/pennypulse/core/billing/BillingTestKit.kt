package app.pennypulse.core.billing

import android.app.Activity
import android.content.Context
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.HttpReply
import app.pennypulse.core.auth.IntegrityResult
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerConfig
import app.pennypulse.core.auth.ServerHttp
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.entitlements.Accepted
import app.pennypulse.core.entitlements.EntitlementApplier
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import java.io.IOException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

const val SID = "a1b2c3d4e5f6a7b8a1b2c3d4e5f6a7b8a1b2c3d4e5f6a7b8a1b2c3d4e5f6a7b8"

val SIGNED_IN = AuthState.SignedIn(SID, null)

class FakeAuth(initial: AuthState = SIGNED_IN) : AuthSession {
    private val flow = MutableStateFlow(initial)
    override val state: StateFlow<AuthState> = flow

    fun set(s: AuthState) {
        flow.value = s
    }

    override suspend fun signIn(activityContext: Context): SignInResult = error("not used")

    override suspend fun signOut() {
        flow.value = AuthState.SignedOut
    }

    override suspend fun accessToken(forceRefresh: Boolean): String? = if (flow.value is AuthState.SignedIn) "session" else null
}

class SentCall(val url: String, val body: String)

/** Scripted server; an IOException in the script is a dead network. */
class ScriptedHttp : ServerHttp {
    private val script = ArrayDeque<Any>()
    val sent = mutableListOf<SentCall>()

    fun enqueue(vararg replies: Any) = script.addAll(replies.toList())

    override suspend fun post(url: String, body: String, bearer: String?): HttpReply {
        sent += SentCall(url, body)
        return when (val next = script.removeFirstOrNull() ?: error("no scripted reply for $url")) {
            is HttpReply -> next
            is IOException -> throw next
            else -> error("bad script")
        }
    }
}

val Offline = IOException("offline")

private const val ENTITLEMENT = """{"keyId":"ent-test","payload":"e30=","signature":"AAAA"}"""

/** What billing-verify answers: every listed product with its status, plus the signed entitlement. */
fun verifyReply(vararg results: Pair<String, String>) = HttpReply(
    200,
    """{"results":[${results.joinToString(",") {
        """{"productId":"${it.first}","status":"${it.second}"}"""
    }}],"entitlement":$ENTITLEMENT,"serverTime":"2026-11-20T10:00:00Z"}""",
)

fun errorReply(status: Int, code: String) = HttpReply(status, """{"error":{"code":"$code","message":"x"}}""")

fun refundReply() = HttpReply(200, """{"refunded":true,"entitlement":$ENTITLEMENT,"serverTime":"2026-11-20T10:00:00Z"}""")

class FakeApplier(var result: Accepted = Accepted.Applied) : EntitlementApplier {
    val accepted = mutableListOf<String>()

    override suspend fun accept(envelopeJson: String): Accepted {
        accepted += envelopeJson
        return result
    }
}

class FakeGate : FeatureGate {
    val decisions = mutableMapOf<String, GateDecision>(FeatureKeys.SLM_LOGGING to GateDecision.Locked)

    override fun canUse(key: String): GateDecision = decisions[key] ?: GateDecision.Allowed
}

class FakePrefs(override var firstSubscriptionHandled: Boolean = false, override var packOfferPending: Boolean = false) : BillingPrefs

class FakeIntegrity(var result: (String) -> IntegrityResult = { IntegrityResult.Ok("integrity-for-$it") }) : IntegrityTokenSource {
    val bindings = mutableListOf<String>()

    override suspend fun token(binding: String): IntegrityResult {
        bindings += binding
        return result(binding)
    }
}

class Launch(val product: Product, val accountId: String)

class FakeGateway : PlayGateway {
    private val sink = MutableSharedFlow<PurchaseUpdate>(extraBufferCapacity = 16)
    override val updates: SharedFlow<PurchaseUpdate> = sink

    var priceResult: PlayResult<Map<Product, PlayPrice>> = PlayResult.Ok(mapOf(Product.PRO_MONTHLY to PlayPrice("₹149.00", 149_000_000, "INR")))
    var ownedResult: PlayResult<List<OwnedPurchase>> = PlayResult.Ok(emptyList())
    var launchResult: PlayResult<Unit> = PlayResult.Ok(Unit)
    val launches = mutableListOf<Launch>()
    var ownedCalls = 0

    override suspend fun prices() = priceResult

    override suspend fun owned(): PlayResult<List<OwnedPurchase>> {
        ownedCalls++
        return ownedResult
    }

    override suspend fun launch(activity: Activity, product: Product, accountId: String): PlayResult<Unit> {
        launches += Launch(product, accountId)
        return launchResult
    }

    /** Play answers: the purchase sheet closed. */
    suspend fun deliver(update: PurchaseUpdate) = sink.emit(update)
}

fun purchased(product: Product, token: String = "tok-${product.id}", acknowledged: Boolean = false) =
    OwnedPurchase(product.id, token, OwnedState.PURCHASED, acknowledged)

fun pending(product: Product, token: String = "tok-${product.id}") = OwnedPurchase(product.id, token, OwnedState.PENDING, false)

fun update(vararg purchases: OwnedPurchase) = PurchaseUpdate(null, purchases.toList())

val CONFIG = ServerConfig("https://server.example/functions/v1", "web")
