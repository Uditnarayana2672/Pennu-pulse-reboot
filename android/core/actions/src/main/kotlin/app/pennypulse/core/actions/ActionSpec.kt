package app.pennypulse.core.actions

import app.pennypulse.domain.gate.Channel

/** An action's stable name, as screens, voice, chat and the agent call it (LLD 04 §1). */
@JvmInline
value class ActionName(val value: String)

/** Which entitlement an action needs (LLD 05). Only the step-1 keys exist so far. */
@JvmInline
value class FeatureKey(val value: String) {
    companion object {
        val SCREENS_ALL = FeatureKey("screens_all")
        val READS_BASIC = FeatureKey("reads_basic")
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

/**
 * Who is asking and in what state. [proposalId] is set only when a confirmed dialog or proposal
 * re-enters the executor; the policy then treats the request as confirmed (LLD 04 §4).
 */
data class ActionContext(val channel: Channel, val locked: Boolean, val proposalId: String? = null)
