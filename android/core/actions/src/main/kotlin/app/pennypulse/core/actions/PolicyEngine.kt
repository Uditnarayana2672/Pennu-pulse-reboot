package app.pennypulse.core.actions

import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.allows

sealed interface PolicyDecision {
    data object Run : PolicyDecision

    data object ToReview : PolicyDecision

    data object Confirm : PolicyDecision

    data class Deny(val reason: DenyReason) : PolicyDecision
}

enum class DenyReason(val key: String) {
    GATE_CLOSED("gate_closed"),
    LOCKED("locked"),
    NOT_OFFERED("not_offered"),
}

/**
 * Decides how a request runs, following the policy table in LLD 04 §4:
 *
 * | Kind        | MANUAL, WIDGET | VOICE, CHAT, AGENT | SMS, IMPORT  | Locked        |
 * | READ        | Run            | Run                | not offered  | lockSafe only |
 * | NAVIGATE    | Run            | Run                | not offered  | lockSafe only |
 * | WRITE       | Run            | ToReview           | ToReview     | lockSafe only |
 * | DESTRUCTIVE | Confirm        | Confirm            | not offered  | never         |
 *
 * A set [ActionContext.confirmedBy] means the user already confirmed, so WRITE and DESTRUCTIVE run.
 * A closed gate denies before anything else.
 */
class PolicyEngine(private val gate: FeatureGate) {
    fun decide(
        spec: ActionSpec,
        ctx: ActionContext,
    ): PolicyDecision {
        val offlineChannel = ctx.channel == Channel.SMS || ctx.channel == Channel.IMPORT
        val confirmed = ctx.confirmedBy != null
        return when {
            !gate.allows(spec.featureKey.value) -> PolicyDecision.Deny(DenyReason.GATE_CLOSED)
            ctx.locked && (!spec.lockSafe || spec.kind == ActionKind.DESTRUCTIVE) -> PolicyDecision.Deny(DenyReason.LOCKED)
            else ->
                when (spec.kind) {
                    ActionKind.READ, ActionKind.NAVIGATE ->
                        if (offlineChannel) PolicyDecision.Deny(DenyReason.NOT_OFFERED) else PolicyDecision.Run
                    ActionKind.WRITE ->
                        if (confirmed || ctx.channel == Channel.MANUAL || ctx.channel == Channel.WIDGET) {
                            PolicyDecision.Run
                        } else {
                            PolicyDecision.ToReview
                        }
                    ActionKind.DESTRUCTIVE ->
                        when {
                            offlineChannel -> PolicyDecision.Deny(DenyReason.NOT_OFFERED)
                            confirmed -> PolicyDecision.Run
                            else -> PolicyDecision.Confirm
                        }
                }
        }
    }
}
