package app.pennypulse.core.config

import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Allowed when the key is known, not kill-switched, and the plan matrix lists "free" for it. `screens_all` and
 * `reads_basic` are always allowed (Never Lock Users Out of Their Data), whatever the config says.
 * Step 3 only knows the free plan; entitlements come later.
 */
@Singleton
class ConfigFeatureGate @Inject constructor(private val repository: ConfigRepository) : FeatureGate {
    override fun canUse(key: String): Boolean {
        if (key in FeatureKeys.ALWAYS_ON) return true
        if (key !in FeatureKeys.ALL) return false
        val payload = repository.now().payload
        if (payload.killSwitches[key] == true) return false
        return payload.features[key].orEmpty().contains(FREE)
    }

    private companion object {
        const val FREE = "free"
    }
}
