package app.pennypulse.core.actions

import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.FeatureKeys

/** An action's stable name, as screens, voice, chat and the agent call it (LLD 04 §1). */
@JvmInline
value class ActionName(val value: String)

/** Which entitlement an action needs (LLD 05). All known keys are in [FeatureKeys]. */
@JvmInline
value class FeatureKey(val value: String) {
    companion object {
        val SCREENS_ALL = FeatureKey(FeatureKeys.SCREENS_ALL)
        val READS_BASIC = FeatureKey(FeatureKeys.READS_BASIC)
    }
}

enum class ActionKind { READ, NAVIGATE, WRITE, DESTRUCTIVE }

/** What may leave the phone, per output field (LLD 04 §2). */
enum class Sensitivity { PUBLIC, CORE, NOTE, IDENTITY }

/** One output field. No default sensitivity on purpose: every field must state it. */
data class OutputField(val key: String, val sensitivity: Sensitivity)

data class ActionSpec(
    val name: ActionName,
    val kind: ActionKind,
    val featureKey: FeatureKey,
    val lockSafe: Boolean,
    val outputFields: List<OutputField>,
    val aliases: Set<ActionName> = emptySet(),
)

/** How the user already said yes (LLD 04 §4). */
sealed interface Confirmation {
    /** The screen's own confirm dialog, e.g. "Delete this transaction?". */
    data object Dialog : Confirmation

    /** A reviewed proposal; its id doubles as the idempotency key (step 5). */
    data class Proposal(val id: String) : Confirmation
}

/**
 * Who is asking and in what state. [confirmedBy] is set only when a confirm dialog or a reviewed proposal
 * re-enters the executor; the policy then treats the request as confirmed (LLD 04 §4).
 */
data class ActionContext(val channel: Channel, val locked: Boolean, val confirmedBy: Confirmation? = null) {
    companion object {
        /** A tap on a screen. Screens are never locked: the lock screen covers them. */
        val MANUAL = ActionContext(Channel.MANUAL, locked = false)
    }
}
