package app.pennypulse.feature.plans

import android.app.Activity
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.billing.BillingEvent
import app.pennypulse.core.billing.BillingPort
import app.pennypulse.core.billing.BuyStart
import app.pennypulse.core.billing.Prices
import app.pennypulse.core.billing.Product
import app.pennypulse.core.config.PlansModel
import app.pennypulse.core.config.PlansSource
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlansUi(val model: PlansModel, val prices: Prices, @StringRes val message: Int? = null, val signInMessage: String? = null)

@HiltViewModel
class PlansViewModel @Inject constructor(private val plans: PlansSource, private val billing: BillingPort, private val auth: AuthSession) : ViewModel() {
    private val tick = MutableStateFlow(0)
    private val message = MutableStateFlow<Int?>(null)
    private val signInProblem = MutableStateFlow<String?>(null)

    val ui: StateFlow<PlansUi> = combine(tick, billing.prices, message, signInProblem) { _, prices, msg, signIn ->
        PlansUi(plans.model(), prices, msg, signIn)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIBE_MS), PlansUi(plans.model(), billing.prices.value))

    init {
        // Opening the screen asks the config host for a newer matrix and Play for its prices, so an admin change shows quickly (S6-C12).
        viewModelScope.launch {
            plans.refresh()
            tick.value++
            billing.loadPrices()
        }
        billing.events.onEach { show(it) }.launchIn(viewModelScope)
    }

    /** [signInText] turns a failed sign-in into words; it needs a Context, so the screen supplies it. */
    fun buy(activity: Activity, product: Product, signInText: (SignInResult) -> String?) {
        viewModelScope.launch {
            message.value = null
            signInProblem.value = null
            var start = billing.buy(activity, product)
            if (start == BuyStart.NeedsSignIn) {
                // Buying is the third moment the app asks for Google sign-in (PP-D30).
                when (val result = auth.signIn(activity)) {
                    is SignInResult.Done -> start = billing.buy(activity, product)
                    else -> {
                        signInProblem.value = signInText(result)
                        return@launch
                    }
                }
            }
            when (start) {
                BuyStart.Started -> Unit // the result arrives as an event
                BuyStart.AlreadyOwned -> message.value = R.string.plans_msg_owned
                BuyStart.NotAvailable -> message.value = R.string.plans_msg_not_available
                BuyStart.Unavailable -> message.value = R.string.plans_msg_unavailable
                BuyStart.NeedsSignIn, is BuyStart.Failed -> message.value = R.string.plans_msg_failed
            }
        }
    }

    fun dismissMessage() {
        message.value = null
        signInProblem.value = null
    }

    private fun show(event: BillingEvent) {
        message.value = when (event) {
            is BillingEvent.Purchased -> R.string.plans_msg_purchased
            is BillingEvent.Pending -> R.string.plans_msg_pending
            is BillingEvent.ConfirmingLater -> R.string.plans_msg_confirming
            BillingEvent.AlreadyOwned -> R.string.plans_msg_owned
            is BillingEvent.Restored -> R.string.plans_msg_restored
            is BillingEvent.Failed -> R.string.plans_msg_failed
            BillingEvent.Cancelled -> null // the person closed Play's sheet: nothing to say
        }
        tick.value++
    }

    private companion object {
        const val SUBSCRIBE_MS = 5_000L
    }
}
