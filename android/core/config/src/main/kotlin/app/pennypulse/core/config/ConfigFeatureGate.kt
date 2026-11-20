package app.pennypulse.core.config

import app.pennypulse.core.entitlements.DeviceCapability
import app.pennypulse.core.entitlements.EntitlementSource
import app.pennypulse.core.entitlements.USAGE_ZONE
import app.pennypulse.core.entitlements.UsageSource
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.formats.ConfigPayload
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * The one gate (LLD 05): the signed config, the entitlement, the allowance and the phone's abilities in, a [GateDecision] out.
 * Nothing else reads the plan or the entitlement (Konsist), so there is no `isPro` anywhere.
 */
@Singleton
class ConfigFeatureGate @Inject constructor(
    private val repository: ConfigRepository,
    private val entitlement: EntitlementSource,
    private val usage: UsageSource,
    private val device: DeviceCapability,
    private val clock: Clock,
) : FeatureGate {
    override fun canUse(key: String): GateDecision = GateResolver.resolve(
        key = key,
        config = repository.now().payload.toGateConfig(),
        entitlement = entitlement.view(),
        usage = usage.usage(),
        canRunLocalModel = device.canRunLocalModel(),
        today = LocalDate.now(clock.withZone(USAGE_ZONE)),
    )
}

internal fun ConfigPayload.toGateConfig(): GateConfig = GateConfig(
    killSwitches = killSwitches,
    features = features,
    planLimits = (limits["planLimits"] as? JsonObject).orEmpty().mapValues { (_, byPlan) ->
        (byPlan as? JsonObject).orEmpty().mapNotNull { (plan, n) -> (n as? JsonPrimitive)?.intOrNull?.let { plan to it } }.toMap()
    },
)

private fun JsonObject?.orEmpty(): JsonObject = this ?: JsonObject(emptyMap())
