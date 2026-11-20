package app.pennypulse.core.entitlements

import java.time.Instant

enum class GrantSource { PLAN, PACK, OVERRIDE, CAMPAIGN }

/** One thing the server says this user may use: [limit] a month (null = no limit), [validUntil] null = until the plan or pack ends. */
data class Grant(val key: String, val source: GrantSource, val limit: Int?, val validUntil: Instant?)

/** The server-signed entitlement token, decoded (S6-C6). */
data class Entitlement(
    val sid: String,
    val plan: String,
    val packs: Set<String>,
    val grants: List<Grant>,
    val matrixVersion: Int,
    val validUntil: Instant?,
    val offlineGraceUntil: Instant,
    val serverTime: Instant,
)

/** How much the phone trusts what it last heard from the server. */
enum class Standing {
    /** Nothing heard: signed out, or not synced yet. The Free plan from the signed config applies. */
    NONE,

    /** The last word is recent enough (inside the offline grace). */
    CURRENT,

    /** Offline grace is over: paid on-phone features revert to Free; a bought pack stays (it is lifetime). */
    LAPSED,
}

/** What the gate and the screens may know: the entitlement as it stands right now. */
data class EntitlementView(
    val standing: Standing,
    val plan: String,
    val packs: Set<String>,
    /** The grants that may be honoured right now (lapsed ones already removed). */
    val grants: List<Grant>,
    val matrixVersion: Int?,
    /** When the paid period ends, for display only. */
    val planValidUntil: Instant?,
) {
    companion object {
        const val FREE = "free"
        val NONE = EntitlementView(Standing.NONE, FREE, emptySet(), emptyList(), null, null)
    }
}

/** Port: the entitlement as it stands right now. Only the gate reads it (Konsist). */
fun interface EntitlementSource {
    fun view(): EntitlementView
}

/**
 * Which grant decides a feature: a user override, then a campaign, then the plan, then a bought pack (LLD 05 §2, PP-D31).
 * Null = the token does not include the feature.
 */
fun List<Grant>.pick(key: String): Grant? =
    PRECEDENCE.firstNotNullOfOrNull { source -> firstOrNull { it.key == key && it.source == source } }

private val PRECEDENCE = listOf(GrantSource.OVERRIDE, GrantSource.CAMPAIGN, GrantSource.PLAN, GrantSource.PACK)

/** What the phone may honour at [now] (S6-C6, FC-32). The pack is lifetime and never reverts. */
fun Entitlement.effective(now: Instant): EntitlementView {
    val graceOver = !now.isBefore(offlineGraceUntil)
    val honoured = grants.filter { g ->
        when {
            g.source == GrantSource.PACK -> true
            graceOver -> false
            // A plan grant is trusted until the offline grace ends: a renewal that happened while offline must not
            // switch features off. An override or campaign carries its own expiry, which the admin chose.
            g.source == GrantSource.PLAN -> true
            else -> g.validUntil == null || now.isBefore(g.validUntil)
        }
    }
    return EntitlementView(
        standing = if (graceOver) Standing.LAPSED else Standing.CURRENT,
        plan = if (graceOver) EntitlementView.FREE else plan,
        packs = packs,
        grants = honoured,
        matrixVersion = matrixVersion,
        planValidUntil = if (graceOver) null else validUntil,
    )
}
