package app.pennypulse.domain.gate

import java.time.LocalDate

/** The five answers of LLD 05 §1. Screens, actions and the harness react to these and to nothing else. */
sealed interface GateDecision {
    /** Use it. */
    data object Allowed : GateDecision

    /** Not in the user's plan: show a small lock at the feature's natural entry point. */
    data object Locked : GateDecision

    /** Switched off for everyone (kill switch): remove the entry point. */
    data object Hidden : GateDecision

    /** In the plan, but this month's allowance is used up: "Used 10 of 10 this month. Resets 1 Dec." */
    data class LimitReached(val used: Int, val limit: Int, val resetsOn: LocalDate) : GateDecision

    /** The phone cannot run it (for example the local model). */
    data object Unsupported : GateDecision
}

/**
 * Port: may the user use this feature right now? (LLD 05). The one place that knows about plans, packs,
 * campaigns, overrides and allowances; nothing else reads them (Konsist rule), so there is no `isPro` anywhere.
 */
fun interface FeatureGate {
    fun canUse(key: String): GateDecision
}

/** For callers that only need yes or no (rules, checks). A lock or a limit is simply "no". */
fun FeatureGate.allows(key: String): Boolean = canUse(key) is GateDecision.Allowed
