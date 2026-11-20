package app.pennypulse.debug

import android.content.Context
import app.pennypulse.core.entitlements.DeviceCapability
import app.pennypulse.core.entitlements.EntitlementRepository
import app.pennypulse.core.entitlements.EntitlementSource
import app.pennypulse.core.entitlements.EntitlementView
import app.pennypulse.core.entitlements.Grant
import app.pennypulse.core.entitlements.GrantSource
import app.pennypulse.core.entitlements.Standing
import app.pennypulse.core.entitlements.USAGE_ZONE
import app.pennypulse.core.entitlements.Usage
import app.pennypulse.core.entitlements.UsageSource
import app.pennypulse.core.entitlements.UsageTracker
import app.pennypulse.domain.gate.FeatureKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** What the developer pretends the user is. REAL = use the server's entitlement as it is. */
enum class DebugPlan { REAL, FREE, PACK, PRO, MAX }

/**
 * Development stand-in for the entitlement, the allowance and the phone's abilities (LLD 05 §6, PP-D89, S6-C15).
 * It lives ONLY in the debug source set: internal and release builds never contain it (checked by scripts/check-no-debug-entitlements.sh).
 * Testers get Max through admin grants, not through this.
 *
 * Switch with adb, for example:
 *   adb shell am broadcast -a app.pennypulse.debug.ENTITLEMENT -p app.pennypulse --es plan pro --ei used 3 --ez no_model true
 */
@Singleton
class DebugEntitlements @Inject constructor(
    @ApplicationContext context: Context,
    private val real: EntitlementRepository,
    private val realUsage: UsageTracker,
    private val clock: Clock,
) : EntitlementSource,
    UsageSource,
    DeviceCapability {
    private val prefs = context.getSharedPreferences("debug_entitlements", Context.MODE_PRIVATE)

    var plan: DebugPlan
        get() = runCatching { DebugPlan.valueOf(prefs.getString("plan", null) ?: "REAL") }.getOrDefault(DebugPlan.REAL)
        set(value) = prefs.edit().putString("plan", value.name).apply()

    /** The allowance counter shown by the gate when a stand-in plan is on. */
    var used: Int
        get() = prefs.getInt("used", 0)
        set(value) = prefs.edit().putInt("used", value).apply()

    /** "This phone can't run the local model". */
    var cannotRunModel: Boolean
        get() = prefs.getBoolean("no_model", false)
        set(value) = prefs.edit().putBoolean("no_model", value).apply()

    override fun view(): EntitlementView = when (plan) {
        DebugPlan.REAL -> real.view()
        DebugPlan.FREE -> EntitlementView.NONE
        DebugPlan.PACK -> EntitlementView(
            Standing.LAPSED,
            "free",
            setOf("slm_pack"),
            listOf(Grant(FeatureKeys.SLM_LOGGING, GrantSource.PACK, null, null)),
            0,
            null,
        )
        DebugPlan.PRO -> paid("pro", cloudLimit = PRO_LIMIT)
        DebugPlan.MAX -> paid("max", cloudLimit = MAX_LIMIT)
    }

    override fun usage(): Usage? =
        if (plan == DebugPlan.REAL) realUsage.usage() else Usage(used, null, LocalDate.now(clock.withZone(USAGE_ZONE)).withDayOfMonth(1).plusMonths(1))

    override fun canRunLocalModel(): Boolean = !cannotRunModel

    private fun paid(name: String, cloudLimit: Int) = EntitlementView(
        standing = Standing.CURRENT,
        plan = name,
        packs = emptySet(),
        grants = FeatureKeys.ALL.filterNot { it == FeatureKeys.SLM_LOGGING || it == FeatureKeys.ADS }.map {
            Grant(it, GrantSource.PLAN, if (it == FeatureKeys.CLOUD_ALLOWANCE) cloudLimit else null, null)
        },
        matrixVersion = 0,
        planValidUntil = null,
    )

    private companion object {
        const val PRO_LIMIT = 250
        const val MAX_LIMIT = 300
    }
}
