package app.pennypulse.core.billing

import android.content.Context

/** The two facts that make the local model offer appear once: the first subscription was seen, and the offer is waiting to be shown. */
interface BillingPrefs {
    var firstSubscriptionHandled: Boolean
    var packOfferPending: Boolean
}

class SharedPreferencesBillingPrefs(context: Context) : BillingPrefs {
    private val prefs = context.getSharedPreferences("billing", Context.MODE_PRIVATE)

    override var firstSubscriptionHandled: Boolean
        get() = prefs.getBoolean("first_subscription_handled", false)
        set(value) = prefs.edit().putBoolean("first_subscription_handled", value).apply()

    override var packOfferPending: Boolean
        get() = prefs.getBoolean("pack_offer_pending", false)
        set(value) = prefs.edit().putBoolean("pack_offer_pending", value).apply()
}
