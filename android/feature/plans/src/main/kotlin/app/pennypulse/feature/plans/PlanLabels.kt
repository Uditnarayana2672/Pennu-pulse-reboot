package app.pennypulse.feature.plans

import androidx.annotation.StringRes
import app.pennypulse.domain.gate.FeatureKeys

/** The row label of each feature key (S6-C12). A key with no label here has no row, so a feature the app cannot describe never shows. */
@StringRes
internal fun featureLabel(key: String): Int? = when (key) {
    FeatureKeys.SCREENS_ALL -> R.string.plan_feature_screens_all
    FeatureKeys.READS_BASIC -> R.string.plan_feature_reads_basic
    FeatureKeys.MISTAKE_CHECK -> R.string.plan_feature_mistake_check
    FeatureKeys.INSIGHTS -> R.string.plan_feature_insights
    FeatureKeys.QUOTES -> R.string.plan_feature_quotes
    FeatureKeys.TIPS -> R.string.plan_feature_tips
    FeatureKeys.SMS_READER -> R.string.plan_feature_sms_reader
    FeatureKeys.CLOUD_ALLOWANCE -> R.string.plan_feature_cloud_allowance
    FeatureKeys.VOICE_CLOUD -> R.string.plan_feature_voice_cloud
    FeatureKeys.SLM_LOGGING -> R.string.plan_feature_slm_logging
    FeatureKeys.LEARN -> R.string.plan_feature_learn
    FeatureKeys.ADS -> R.string.plan_feature_ads
    else -> null
}

@StringRes
internal fun planName(id: String): Int? = when (id) {
    "free" -> app.pennypulse.core.ui.R.string.plan_name_free
    "pro" -> app.pennypulse.core.ui.R.string.plan_name_pro
    "max" -> app.pennypulse.core.ui.R.string.plan_name_max
    else -> null
}

/** The monthly and yearly Play product of a plan column. A plan with no products here has no buy row. */
internal fun productsFor(plan: String): Pair<app.pennypulse.core.billing.Product, app.pennypulse.core.billing.Product>? = when (plan) {
    "pro" -> app.pennypulse.core.billing.Product.PRO_MONTHLY to app.pennypulse.core.billing.Product.PRO_YEARLY
    "max" -> app.pennypulse.core.billing.Product.MAX_MONTHLY to app.pennypulse.core.billing.Product.MAX_YEARLY
    else -> null
}

/** The `ads` row reads "No ads": it is ticked where ads are OFF in the matrix. */
internal fun isInverted(key: String): Boolean = key == FeatureKeys.ADS
