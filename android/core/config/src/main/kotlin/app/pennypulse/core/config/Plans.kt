package app.pennypulse.core.config

import app.pennypulse.core.entitlements.EntitlementSource
import app.pennypulse.core.entitlements.EntitlementView
import app.pennypulse.core.entitlements.Standing
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.formats.PlanVersion
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/** One feature in one plan: a tick or a cross, and a monthly limit if it has one. */
data class PlanCell(val enabled: Boolean, val limit: Int?)

/** One row of the plans table; [cells] is keyed by plan id. */
data class PlanRow(val key: String, val cells: Map<String, PlanCell>)

enum class PackStatus {
    /** Not for sale here: kill-switched, a phone that cannot run it, or not in the matrix. */
    HIDDEN,
    FOR_SALE,
    OWNED,
}

/**
 * What the plans screen and the Account section show, built from the signed config's `plans` section and the entitlement
 * (S6-C12). Nothing about plan contents is written in the app; prices are not here at all, they come from Play.
 */
data class PlansModel(
    /** False when the config carries no matrix yet: the screen has nothing true to show. */
    val available: Boolean,
    /** Plan ids, in the admin's order (for example free, pro, max). */
    val columns: List<String>,
    /** The columns that can be bought (every plan but Free): the screen shows a buy row for each. */
    val paidColumns: List<String>,
    val rows: List<PlanRow>,
    /** "free" when signed out or without a paid plan. */
    val yourPlan: String,
    /** The person is on a paid plan right now (so Manage subscription makes sense). */
    val hasPaidPlan: Boolean,
    val renewsOn: LocalDate?,
    /** The payer's plan is on an earlier version of the matrix and keeps it until it renews (S6-C8). */
    val keepsEarlierFeatures: Boolean,
    /** When an announced version of the matrix takes effect, if one is announced. */
    val changeAnnouncedFor: LocalDate?,
    val pack: PackStatus,
    /** Feature keys the local model pack includes. */
    val packFeatures: List<String>,
) {
    companion object {
        fun unavailable(yourPlan: String = EntitlementView.FREE) = PlansModel(
            available = false,
            columns = emptyList(),
            paidColumns = emptyList(),
            rows = emptyList(),
            yourPlan = yourPlan,
            hasPaidPlan = yourPlan != EntitlementView.FREE,
            renewsOn = null,
            keepsEarlierFeatures = false,
            changeAnnouncedFor = null,
            pack = PackStatus.HIDDEN,
            packFeatures = emptyList(),
        )
    }
}

/** Port for the plans screen and Settings: the table, and a way to ask the config host for a newer one. */
interface PlansSource {
    fun model(): PlansModel

    /** Opening the plans screen refreshes the config, so an admin change shows quickly (S6-C12). */
    suspend fun refresh()
}

@Singleton
class PlansProvider @Inject constructor(
    private val repository: ConfigRepository,
    private val refresher: ConfigRefresher,
    private val entitlement: EntitlementSource,
    private val gate: FeatureGate,
    private val clock: Clock,
) : PlansSource {
    override suspend fun refresh() {
        refresher.refresh()
    }

    override fun model(): PlansModel {
        val view = entitlement.view()
        val plans = repository.now().payload.plans ?: return PlansModel.unavailable(view.plan)
        val current = plans.versions.firstOrNull { it.version == plans.currentVersion } ?: return PlansModel.unavailable(view.plan)
        val columns = current.plans.filter { it.kind == KIND_PLAN }.sortedBy { it.order }.map { it.id }

        // The user's own plan shows the version they hold; every other column shows what a new buyer gets.
        val held = view.matrixVersion?.takeIf { view.standing == Standing.CURRENT }?.let { v -> plans.versions.firstOrNull { it.version == v } }
        fun versionFor(planId: String): PlanVersion = if (planId == view.plan && held != null) held else current

        val rows = plans.order.mapNotNull { key ->
            val cells = columns.associateWith { id ->
                versionFor(id).plans.firstOrNull { it.id == id }?.features?.firstOrNull { it.key == key }?.let { PlanCell(it.enabled, it.limit) }
            }
            if (cells.values.all { it == null }) null else PlanRow(key, cells.mapValues { it.value ?: PlanCell(false, null) })
        }
        val packDef = current.plans.firstOrNull { it.kind == KIND_PACK }
        return PlansModel(
            available = rows.isNotEmpty(),
            columns = columns,
            paidColumns = columns.filter { it != EntitlementView.FREE },
            rows = rows,
            yourPlan = view.plan,
            hasPaidPlan = view.plan != EntitlementView.FREE,
            renewsOn = view.planValidUntil?.atZone(clock.zone)?.toLocalDate(),
            keepsEarlierFeatures = view.plan != EntitlementView.FREE && held != null && held.version != current.version,
            changeAnnouncedFor = announcedChange(plans.versions),
            pack = when {
                packDef == null -> PackStatus.HIDDEN
                else -> when (gate.canUse(FeatureKeys.SLM_LOGGING)) {
                    GateDecision.Allowed -> PackStatus.OWNED
                    GateDecision.Locked -> PackStatus.FOR_SALE
                    else -> PackStatus.HIDDEN
                }
            },
            packFeatures = packDef?.features?.filter { it.enabled }?.map { it.key }.orEmpty(),
        )
    }

    private fun announcedChange(versions: List<PlanVersion>): LocalDate? {
        val now = clock.instant()
        return versions.mapNotNull { v -> parse(v.effectiveFrom)?.takeIf { it.isAfter(now) } }.minOrNull()?.atZone(clock.zone)?.toLocalDate()
    }

    private fun parse(text: String): Instant? = try {
        Instant.parse(text)
    } catch (_: DateTimeParseException) {
        null
    }

    private companion object {
        const val KIND_PLAN = "plan"
        const val KIND_PACK = "pack"
    }
}
