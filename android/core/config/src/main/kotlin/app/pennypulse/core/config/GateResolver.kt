package app.pennypulse.core.config

import app.pennypulse.core.entitlements.EntitlementView
import app.pennypulse.core.entitlements.Standing
import app.pennypulse.core.entitlements.Usage
import app.pennypulse.core.entitlements.pick
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import java.time.LocalDate

/** The parts of the signed config the gate reads: kill switches, the plan matrix and the display limits of the Free plan. */
data class GateConfig(
    val killSwitches: Map<String, Boolean>,
    val features: Map<String, List<String>>,
    /** key -> plan -> monthly limit, from `limits.planLimits`. */
    val planLimits: Map<String, Map<String, Int>>,
)

/**
 * LLD 05 §2, in order: kill switch -> device capability -> user override -> campaign -> plan (or pack) -> usage limit.
 * Pure: everything it needs is passed in, so the whole table is testable. `screens_all` and `reads_basic` are always allowed.
 *
 * Cloud features are enforced on the server on every request; this answer is for the screen (S6-C5).
 */
object GateResolver {
    /** Features that need the phone to run the local model. */
    private val NEEDS_LOCAL_MODEL = setOf(FeatureKeys.SLM_LOGGING)

    /** Features that draw on the one shared monthly cloud pool (PP-D86). */
    private val POOLED = setOf(FeatureKeys.WORKFLOWS, FeatureKeys.OPEN_LOOP)
    private const val FREE = "free"

    @Suppress("ReturnCount")
    fun resolve(
        key: String,
        config: GateConfig,
        entitlement: EntitlementView,
        usage: Usage?,
        canRunLocalModel: Boolean,
        today: LocalDate,
    ): GateDecision {
        if (key in FeatureKeys.ALWAYS_ON) return GateDecision.Allowed
        if (key !in FeatureKeys.ALL) return GateDecision.Hidden
        if (config.killSwitches[key] == true) return GateDecision.Hidden
        if (key in NEEDS_LOCAL_MODEL && !canRunLocalModel) return GateDecision.Unsupported

        val own = reach(key, config, entitlement) ?: return GateDecision.Locked
        // A feature that draws on the pool also needs the pool itself to be part of the plan.
        val pool = if (key in POOLED) reach(FeatureKeys.CLOUD_ALLOWANCE, config, entitlement) ?: return GateDecision.Locked else own
        val limit = own.limit ?: pool.limit.takeIf { key in POOLED } ?: return GateDecision.Allowed
        return limitDecision(limit, usage, today)
    }

    /** What decides a key: the user's own grants (override, campaign, plan, pack), else the Free plan of the config when the phone has no fresh word. */
    private class Reach(val limit: Int?)

    private fun reach(key: String, config: GateConfig, entitlement: EntitlementView): Reach? {
        entitlement.grants.pick(key)?.let { return Reach(it.limit) }
        // The token is authoritative while it is current: a key it does not list is not in the plan.
        if (entitlement.standing == Standing.CURRENT) return null
        // Signed out, not synced yet, or the offline grace is over: the Free plan from the signed config.
        if (FREE !in config.features[key].orEmpty()) return null
        return Reach(config.planLimits[key]?.get(FREE))
    }

    private fun limitDecision(limit: Int, usage: Usage?, today: LocalDate): GateDecision {
        // A count from a month that has ended means a new month: the server resets on the 1st (India time).
        val current = usage?.takeIf { today.isBefore(it.resetsOn) }
        val used = current?.used ?: 0
        if (used < limit) return GateDecision.Allowed
        return GateDecision.LimitReached(used, limit, current?.resetsOn ?: today.withDayOfMonth(1).plusMonths(1))
    }
}
