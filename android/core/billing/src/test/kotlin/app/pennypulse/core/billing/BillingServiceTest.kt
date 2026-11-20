package app.pennypulse.core.billing

import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.IntegrityBinding
import app.pennypulse.core.auth.IntegrityResult
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.entitlements.Accepted
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BillingServiceTest {
    private val gateway = FakeGateway()
    private val auth = FakeAuth()
    private val http = ScriptedHttp()
    private val applier = FakeApplier()
    private val gate = FakeGate()
    private val prefs = FakePrefs()
    private val integrity = FakeIntegrity()
    private val activity = android.app.Activity()

    private class Rig(val service: BillingService, val events: MutableList<BillingEvent>)

    private fun TestScope.rig(): Rig {
        val scope: CoroutineScope = backgroundScope
        val service = BillingService(gateway, auth, ServerClient(CONFIG, http, auth), applier, gate, prefs, integrity, scope)
        val events = mutableListOf<BillingEvent>()
        service.events.onEach { events += it }.launchIn(CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        return Rig(service, events)
    }

    private fun TestScope.started(): Rig = rig().also { it.service.start() }

    // ------------------------------------------------------------------ buy
    @Test fun buyingOpensPlaysSheetForTheSignedInAccountAndTheServerConfirmsTheResult() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        http.enqueue(verifyReply("pro_monthly" to "ok"))

        assertEquals(BuyStart.Started, r.service.buy(activity, Product.PRO_MONTHLY))
        assertEquals(listOf(Launch(Product.PRO_MONTHLY, SID)).map { it.product to it.accountId }, gateway.launches.map { it.product to it.accountId })

        gateway.deliver(update(purchased(Product.PRO_MONTHLY, "tok-1")))
        assertEquals(listOf<BillingEvent>(BillingEvent.Purchased(Product.PRO_MONTHLY)), r.events)
        assertEquals("https://server.example/functions/v1/billing-verify", http.sent.single().url)
        assertEquals("""{"purchases":[{"productId":"pro_monthly","purchaseToken":"tok-1"}]}""", http.sent.single().body)
        assertEquals(1, applier.accepted.size, "the signed entitlement from the server is handed to the entitlement module")
    }

    @Test fun buyingNeedsSignInFirst() = runTest(UnconfinedTestDispatcher()) {
        auth.set(AuthState.SignedOut)
        val r = rig()
        assertEquals(BuyStart.NeedsSignIn, r.service.buy(activity, Product.MAX_YEARLY))
        assertTrue(gateway.launches.isEmpty())
    }

    @Test fun playBeingUnavailableOrNotListingTheProductIsReported() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        gateway.launchResult = PlayResult.Failed(PlayFailure.UNAVAILABLE)
        assertEquals(BuyStart.Unavailable, r.service.buy(activity, Product.PRO_MONTHLY))
        gateway.launchResult = PlayResult.Failed(PlayFailure.ITEM_UNAVAILABLE)
        assertEquals(BuyStart.NotAvailable, r.service.buy(activity, Product.PRO_MONTHLY))
        gateway.launchResult = PlayResult.Failed(PlayFailure.OTHER, 5)
        assertEquals(BuyStart.Failed("play_5"), r.service.buy(activity, Product.PRO_MONTHLY))
    }

    // ------------------------------------------------------------------ pending and cancelled
    @Test fun aPendingPurchaseGrantsNothingAndCompletesLater() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        gateway.deliver(update(pending(Product.PRO_MONTHLY)))
        assertEquals(listOf<BillingEvent>(BillingEvent.Pending(Product.PRO_MONTHLY)), r.events)
        assertTrue(http.sent.isEmpty(), "nothing is sent to the server until Play says it is paid")
        assertTrue(applier.accepted.isEmpty())

        http.enqueue(verifyReply("pro_monthly" to "ok"))
        gateway.deliver(update(purchased(Product.PRO_MONTHLY)))
        assertEquals(BillingEvent.Purchased(Product.PRO_MONTHLY), r.events.last())
        assertEquals(1, applier.accepted.size)
    }

    @Test fun aServerThatStillSaysPendingIsShownAsPending() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        http.enqueue(verifyReply("pro_monthly" to "pending"))
        gateway.deliver(update(purchased(Product.PRO_MONTHLY)))
        assertEquals(listOf<BillingEvent>(BillingEvent.Pending(Product.PRO_MONTHLY)), r.events)
    }

    @Test fun cancellingInPlaysSheetChangesNothing() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        gateway.deliver(PurchaseUpdate(PlayFailure.USER_CANCELED, emptyList()))
        assertEquals(listOf<BillingEvent>(BillingEvent.Cancelled), r.events)
        assertTrue(http.sent.isEmpty())
        assertTrue(applier.accepted.isEmpty())
    }

    @Test fun otherPlayErrorsAreReportedByName() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        gateway.deliver(PurchaseUpdate(PlayFailure.NETWORK, emptyList()))
        assertEquals(listOf<BillingEvent>(BillingEvent.Failed("NETWORK")), r.events)
    }

    // ------------------------------------------------------------------ the server cannot confirm
    @Test fun paidButTheServerIsUnreachableIsConfirmedLaterNotLost() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        http.enqueue(Offline)
        gateway.deliver(update(purchased(Product.PRO_MONTHLY, "tok-1")))
        assertEquals(listOf<BillingEvent>(BillingEvent.ConfirmingLater(Product.PRO_MONTHLY)), r.events)

        // the next start finds the purchase in Play's own cache and tries again
        gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.PRO_MONTHLY, "tok-1")))
        http.enqueue(verifyReply("pro_monthly" to "ok"))
        assertEquals(RestoreOutcome.Restored(1), r.service.restore())
        assertEquals(1, applier.accepted.size)
    }

    @Test fun anEntitlementTheAppRejectsIsNotATrustedPurchase() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        applier.result = Accepted.Rejected("entitlement_bad_signature")
        http.enqueue(verifyReply("pro_monthly" to "ok"))
        gateway.deliver(update(purchased(Product.PRO_MONTHLY)))
        assertEquals(listOf<BillingEvent>(BillingEvent.ConfirmingLater(Product.PRO_MONTHLY)), r.events)
    }

    @Test fun aPurchaseTheServerRefusesIsAFailureNotASuccess() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        http.enqueue(verifyReply("pro_monthly" to "account_mismatch"))
        gateway.deliver(update(purchased(Product.PRO_MONTHLY)))
        assertEquals(listOf<BillingEvent>(BillingEvent.Failed("account_mismatch")), r.events)
        assertFalse(prefs.packOfferPending)
    }

    // ------------------------------------------------------------------ restore
    @Test fun restoreSendsWhatTheAccountOwnsInOneCallAndCountsOnlyWhatTheServerConfirms() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        gateway.ownedResult = PlayResult.Ok(
            listOf(
                purchased(Product.MAX_YEARLY, "t-max"),
                purchased(Product.SLM_PACK, "t-pack"),
                pending(Product.PRO_MONTHLY, "t-pending"),
                OwnedPurchase("something_else", "t-x", OwnedState.PURCHASED, true),
            ),
        )
        http.enqueue(verifyReply("max_yearly" to "ok", "slm_pack" to "account_mismatch"))

        assertEquals(RestoreOutcome.Restored(1), r.service.restore())
        assertEquals(1, http.sent.size)
        assertEquals(
            """{"purchases":[{"productId":"max_yearly","purchaseToken":"t-max"},{"productId":"slm_pack","purchaseToken":"t-pack"}]}""",
            http.sent.single().body,
        )
        assertEquals(listOf<BillingEvent>(BillingEvent.Restored(1)), r.events)
    }

    @Test fun restoreWithNothingOwnedOrNotSignedInOrPlayDownSaysSo() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        assertEquals(RestoreOutcome.NothingToRestore, r.service.restore())
        assertTrue(http.sent.isEmpty())

        gateway.ownedResult = PlayResult.Failed(PlayFailure.UNAVAILABLE)
        assertEquals(RestoreOutcome.NotNow, r.service.restore())

        gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.PRO_MONTHLY)))
        http.enqueue(Offline)
        assertEquals(RestoreOutcome.NotNow, r.service.restore())

        auth.set(AuthState.SignedOut)
        assertEquals(RestoreOutcome.NeedsSignIn, r.service.restore())
    }

    @Test fun signingInRestoresQuietlyWithoutAnnouncing() = runTest(UnconfinedTestDispatcher()) {
        auth.set(AuthState.SignedOut)
        val r = started()
        gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.PRO_MONTHLY)))
        http.enqueue(verifyReply("pro_monthly" to "ok"))
        auth.set(SIGNED_IN) // the person signs in on a new phone
        assertEquals(1, gateway.ownedCalls)
        assertEquals(1, applier.accepted.size)
        assertTrue(r.events.isEmpty(), "a restore at sign-in or start does not pop up a message")
    }

    // ------------------------------------------------------------------ already owned
    @Test fun buyingSomethingAlreadyOwnedRestoresIt() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        gateway.launchResult = PlayResult.Failed(PlayFailure.ALREADY_OWNED)
        gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.PRO_MONTHLY)))
        http.enqueue(verifyReply("pro_monthly" to "ok"))
        assertEquals(BuyStart.AlreadyOwned, r.service.buy(activity, Product.PRO_MONTHLY))
        assertEquals(1, applier.accepted.size)
    }

    @Test fun playTellingUsItIsAlreadyOwnedAfterTheSheetRestoresAndSaysSo() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.PRO_MONTHLY)))
        http.enqueue(verifyReply("pro_monthly" to "ok"))
        gateway.deliver(PurchaseUpdate(PlayFailure.ALREADY_OWNED, emptyList()))
        assertEquals(listOf<BillingEvent>(BillingEvent.AlreadyOwned), r.events)
        assertEquals(1, applier.accepted.size)
    }

    // ------------------------------------------------------------------ the local model pack (PP-D82, PP-D93, S6-C13)
    @Test fun theFirstProOrMaxPurchaseOffersThePackOnceAndOnlyOnce() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        http.enqueue(verifyReply("pro_monthly" to "ok"), verifyReply("max_monthly" to "ok"), verifyReply("max_yearly" to "ok"))
        assertFalse(r.service.packOfferPending.value)

        gateway.deliver(update(purchased(Product.PRO_MONTHLY)))
        assertTrue(r.service.packOfferPending.value, "offered right after the first purchase")
        assertTrue(prefs.packOfferPending)

        r.service.packOfferShown()
        assertFalse(r.service.packOfferPending.value)

        gateway.deliver(update(purchased(Product.MAX_MONTHLY)))
        gateway.deliver(update(purchased(Product.MAX_YEARLY)))
        assertFalse(r.service.packOfferPending.value, "never offered a second time, even after upgrading")
    }

    @Test fun anOfferThatWasNotDismissedStaysUntilItIsShown() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        http.enqueue(verifyReply("pro_monthly" to "ok"))
        gateway.deliver(update(purchased(Product.PRO_MONTHLY)))
        assertTrue(FakePrefs(packOfferPending = prefs.packOfferPending).packOfferPending, "kept across a restart")
    }

    @Test fun noOfferWhereThePackCannotBeSold() = runTest(UnconfinedTestDispatcher()) {
        for (decision in listOf(GateDecision.Unsupported, GateDecision.Hidden, GateDecision.Allowed)) {
            val freshGateway = FakeGateway()
            val freshHttp = ScriptedHttp()
            val freshGate = FakeGate().also { it.decisions[FeatureKeys.SLM_LOGGING] = decision }
            val service =
                BillingService(freshGateway, auth, ServerClient(CONFIG, freshHttp, auth), FakeApplier(), freshGate, FakePrefs(), integrity, backgroundScope)
            service.start()
            freshHttp.enqueue(verifyReply("pro_monthly" to "ok"))
            freshGateway.deliver(update(purchased(Product.PRO_MONTHLY)))
            assertEquals(1, freshHttp.sent.size, "$decision: the purchase itself is still confirmed")
            assertFalse(service.packOfferPending.value, "$decision: no offer (can't run it, kill-switched, or already owned)")
        }
    }

    @Test fun aSubscriptionRestoredOnANewPhoneMeansALaterPurchaseIsNotTheFirst() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        gateway.ownedResult = PlayResult.Ok(listOf(purchased(Product.PRO_MONTHLY)))
        http.enqueue(verifyReply("pro_monthly" to "ok"), verifyReply("max_yearly" to "ok"))
        r.service.restore()
        gateway.deliver(update(purchased(Product.MAX_YEARLY)))
        assertFalse(r.service.packOfferPending.value)
    }

    @Test fun buyingThePackClearsAnyWaitingOfferAndThePackItselfStartsNoOffer() = runTest(UnconfinedTestDispatcher()) {
        val r = started()
        http.enqueue(verifyReply("pro_monthly" to "ok"), verifyReply("slm_pack" to "ok"))
        gateway.deliver(update(purchased(Product.PRO_MONTHLY)))
        assertTrue(r.service.packOfferPending.value)
        gateway.deliver(update(purchased(Product.SLM_PACK)))
        assertFalse(r.service.packOfferPending.value)
    }

    @Test fun thePackIsNeverSoldOnAPhoneThatCannotRunItOrWhenSwitchedOff() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        gate.decisions[FeatureKeys.SLM_LOGGING] = GateDecision.Unsupported
        assertEquals(BuyStart.NotAvailable, r.service.buy(activity, Product.SLM_PACK))
        gate.decisions[FeatureKeys.SLM_LOGGING] = GateDecision.Hidden
        assertEquals(BuyStart.NotAvailable, r.service.buy(activity, Product.SLM_PACK))
        gate.decisions[FeatureKeys.SLM_LOGGING] = GateDecision.Allowed
        assertEquals(BuyStart.AlreadyOwned, r.service.buy(activity, Product.SLM_PACK))
        assertTrue(gateway.launches.isEmpty())
        gate.decisions[FeatureKeys.SLM_LOGGING] = GateDecision.Locked
        assertEquals(BuyStart.Started, r.service.buy(activity, Product.SLM_PACK))
        assertEquals(Product.SLM_PACK, gateway.launches.single().product)
    }

    // ------------------------------------------------------------------ refund (PP-D88, S6-C14)
    @Test fun aRefundIsAskedForOnlyWithTheModelFailedReasonAndAGenuineDevice() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        http.enqueue(refundReply())
        assertEquals(RefundOutcome.Refunded, r.service.refundPack())
        assertEquals(listOf(IntegrityBinding.of("refund-pack:$SID")), integrity.bindings)
        assertEquals("https://server.example/functions/v1/refund-pack", http.sent.single().url)
        assertTrue(""""reason":"model_failed"""" in http.sent.single().body && "integrity-for-" in http.sent.single().body)
        assertEquals(1, applier.accepted.size)
    }

    @Test fun refundOutcomesAreMappedFromTheServer() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        http.enqueue(errorReply(404, "NotFound"), errorReply(409, "AlreadyRefunded"), errorReply(500, "Internal"), Offline)
        assertEquals(RefundOutcome.NothingToRefund, r.service.refundPack())
        assertEquals(RefundOutcome.AlreadyRefunded, r.service.refundPack())
        assertEquals(RefundOutcome.Failed("Internal"), r.service.refundPack())
        assertEquals(RefundOutcome.Failed("network"), r.service.refundPack())
    }

    @Test fun noRefundWithoutSignInOrIntegrity() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        integrity.result = { IntegrityResult.Unavailable("integrity_-2") }
        assertEquals(RefundOutcome.Failed("integrity_-2"), r.service.refundPack())
        assertTrue(http.sent.isEmpty())
        auth.set(AuthState.SignedOut)
        assertEquals(RefundOutcome.NeedsSignIn, r.service.refundPack())
    }

    @Test fun aRefundTheAppCannotApplyIsNotReportedAsDone() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        applier.result = Accepted.Rejected("entitlement_bad_signature")
        http.enqueue(refundReply())
        assertIs<RefundOutcome.Failed>(r.service.refundPack())
    }

    // ------------------------------------------------------------------ prices
    @Test fun pricesComeFromPlayAndStayEmptyIfPlayFails() = runTest(UnconfinedTestDispatcher()) {
        val r = rig()
        assertTrue(r.service.prices.value.byProduct.isEmpty())
        gateway.priceResult = PlayResult.Failed(PlayFailure.UNAVAILABLE)
        r.service.loadPrices()
        assertTrue(r.service.prices.value.byProduct.isEmpty())
        gateway.priceResult = PlayResult.Ok(mapOf(Product.SLM_PACK to PlayPrice("₹109.00", 109_000_000, "INR")))
        r.service.loadPrices()
        assertEquals("₹109.00", r.service.prices.value[Product.SLM_PACK]?.formatted)
    }

    @Test fun theFiveProductIdsAreExactlyWhatThePlayConsoleHas() {
        assertEquals(listOf("pro_monthly", "pro_yearly", "max_monthly", "max_yearly", "slm_pack"), Product.entries.map { it.id })
        assertEquals(Product.MAX_YEARLY, Product.byId("max_yearly"))
        assertEquals(null, Product.byId("gold"))
        assertEquals(listOf(true, true, true, true, false), Product.entries.map { it.isSubscription })
    }
}
