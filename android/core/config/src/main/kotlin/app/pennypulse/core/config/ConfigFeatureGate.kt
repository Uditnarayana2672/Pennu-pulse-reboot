package app.pennypulse.core.config

import app.pennypulse.core.entitlements.DeviceCapability
import app.pennypulse.core.entitlements.EntitlementSource
import app.pennypulse.core.entitlements.USAGE_ZONE
import app.pennypulse.core.entitlements.UsageSource
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.formats.ConfigPayload
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** What the allowance line under a cloud feature says (LLD 05 §7). */
sealed interface AllowanceInfo {
    /** "7 questions left this month". */
    data class Left(val left: Int, val limit: Int, val resetsOn: LocalDate) : AllowanceInfo

    /** "Used 10 of 10 this month. Resets 1 Dec." */
    data class Reached(val used: Int, val limit: Int, val resetsOn: LocalDate) : AllowanceInfo

    /** The plan does not include cloud questions: show a lock and the plans entry. */
    data object NotIncluded : AllowanceInfo
}

/** Port for screens that show the allowance line, so they need not read usage or the plan themselves. */
fun interface AllowanceSource {
    fun allowance(): AllowanceInfo?
}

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
) : FeatureGate,
    AllowanceSource {
    /** Tier for the signed agent budgets and the masked context user card. */
    fun agentBudgetTier(): String = entitlement.view().plan

    override fun allowance(): AllowanceInfo? = when (val decision = canUse(FeatureKeys.OPEN_LOOP)) {
        is GateDecision.LimitReached -> AllowanceInfo.Reached(decision.used, decision.limit, decision.resetsOn)
        GateDecision.Locked -> AllowanceInfo.NotIncluded
        GateDecision.Allowed -> {
            val today = LocalDate.now(clock.withZone(USAGE_ZONE))
            usage.usage()?.takeIf { it.limit != null && today.isBefore(it.resetsOn) }?.let {
                AllowanceInfo.Left((requireNotNull(it.limit) - it.used).coerceAtLeast(0), requireNotNull(it.limit), it.resetsOn)
            }
        }
        else -> null
    }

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
