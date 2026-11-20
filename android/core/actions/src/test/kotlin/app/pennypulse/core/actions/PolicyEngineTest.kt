package app.pennypulse.core.actions

import app.pennypulse.core.actions.ActionKind.DESTRUCTIVE
import app.pennypulse.core.actions.ActionKind.NAVIGATE
import app.pennypulse.core.actions.ActionKind.READ
import app.pennypulse.core.actions.ActionKind.WRITE
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.Channel.AGENT
import app.pennypulse.domain.gate.Channel.CHAT
import app.pennypulse.domain.gate.Channel.IMPORT
import app.pennypulse.domain.gate.Channel.MANUAL
import app.pennypulse.domain.gate.Channel.SMS
import app.pennypulse.domain.gate.Channel.VOICE
import app.pennypulse.domain.gate.Channel.WIDGET
import app.pennypulse.domain.gate.GateDecision
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every row of the policy table in LLD 04 §4, written from the table, not from the code. */
class PolicyEngineTest {
    private val run = PolicyDecision.Run
    private val review = PolicyDecision.ToReview
    private val confirm = PolicyDecision.Confirm
    private val notOffered = PolicyDecision.Deny(DenyReason.NOT_OFFERED)
    private val locked = PolicyDecision.Deny(DenyReason.LOCKED)
    private val gateClosed = PolicyDecision.Deny(DenyReason.GATE_CLOSED)

    private val open = PolicyEngine { GateDecision.Allowed }

    private fun spec(
        kind: ActionKind,
        lockSafe: Boolean = false,
    ) = ActionSpec(ActionName("test_${kind.name.lowercase()}"), kind, FeatureKey.SCREENS_ALL, lockSafe, outputFields = emptyList())

    /** Unlocked, unconfirmed: kind x channel -> decision, straight from the table. */
    private val table: Map<Pair<ActionKind, Channel>, PolicyDecision> =
        buildMap {
            for (c in listOf(MANUAL, WIDGET, VOICE, CHAT, AGENT)) put(READ to c, run)
            for (c in listOf(SMS, IMPORT)) put(READ to c, notOffered)
            for (c in listOf(MANUAL, WIDGET, VOICE, CHAT, AGENT)) put(NAVIGATE to c, run)
            for (c in listOf(SMS, IMPORT)) put(NAVIGATE to c, notOffered)
            for (c in listOf(MANUAL, WIDGET)) put(WRITE to c, run)
            for (c in listOf(VOICE, CHAT, AGENT, SMS, IMPORT)) put(WRITE to c, review)
            for (c in listOf(MANUAL, WIDGET, VOICE, CHAT, AGENT)) put(DESTRUCTIVE to c, confirm)
            for (c in listOf(SMS, IMPORT)) put(DESTRUCTIVE to c, notOffered)
        }

    @Test fun tableCoversEveryKindAndChannel() {
        assertEquals(ActionKind.entries.size * Channel.entries.size, table.size)
    }

    @Test fun everyRowOfThePolicyTable() {
        for ((key, expected) in table) {
            val (kind, channel) = key
            assertEquals(expected, open.decide(spec(kind), ActionContext(channel, locked = false)), "$kind from $channel")
        }
    }

    @Test fun aConfirmedProposalRunsWritesFromEveryChannel() {
        for (channel in listOf(VOICE, CHAT, AGENT, SMS, IMPORT)) {
            assertEquals(
                run,
                open.decide(spec(WRITE), ActionContext(channel, locked = false, confirmedBy = Confirmation.Proposal("p1"))),
                "WRITE from $channel",
            )
        }
    }

    @Test fun aConfirmedDialogOrProposalRunsDestructiveButSmsAndImportNeverGetIt() {
        for (confirmation in listOf(Confirmation.Dialog, Confirmation.Proposal("p1"))) {
            for (channel in listOf(MANUAL, WIDGET, VOICE, CHAT, AGENT)) {
                assertEquals(run, open.decide(spec(DESTRUCTIVE), ActionContext(channel, locked = false, confirmedBy = confirmation)), "$channel $confirmation")
            }
            for (channel in listOf(SMS, IMPORT)) {
                assertEquals(
                    notOffered,
                    open.decide(spec(DESTRUCTIVE), ActionContext(channel, locked = false, confirmedBy = confirmation)),
                    "$channel $confirmation",
                )
            }
        }
    }

    @Test fun whileLockedOnlyLockSafeSpecsPass() {
        for (kind in listOf(READ, NAVIGATE, WRITE)) {
            assertEquals(locked, open.decide(spec(kind), ActionContext(MANUAL, locked = true)), "$kind not lock-safe")
        }
        assertEquals(run, open.decide(spec(READ, lockSafe = true), ActionContext(MANUAL, locked = true)))
        assertEquals(run, open.decide(spec(NAVIGATE, lockSafe = true), ActionContext(MANUAL, locked = true)))
        // log_transaction is the lock-safe write: quick-add works on the lock screen.
        assertEquals(run, open.decide(spec(WRITE, lockSafe = true), ActionContext(WIDGET, locked = true)))
    }

    @Test fun destructiveIsNeverAllowedWhileLockedEvenIfMarkedLockSafeOrConfirmed() {
        assertEquals(locked, open.decide(spec(DESTRUCTIVE, lockSafe = true), ActionContext(MANUAL, locked = true, confirmedBy = Confirmation.Proposal("p1"))))
    }

    @Test fun aClosedGateDeniesEverythingFirst() {
        val closed = PolicyEngine { GateDecision.Locked }
        for (kind in ActionKind.entries) {
            for (channel in Channel.entries) {
                assertEquals(
                    gateClosed,
                    closed.decide(spec(kind, lockSafe = true), ActionContext(channel, locked = true, confirmedBy = Confirmation.Proposal("p1"))),
                )
            }
        }
    }

    @Test fun theGateIsAskedAboutTheSpecsFeatureKey() {
        val asked = mutableListOf<String>()
        PolicyEngine {
            asked += it
            GateDecision.Allowed
        }.decide(spec(READ).copy(featureKey = FeatureKey.READS_BASIC), ActionContext(MANUAL, locked = false))
        assertEquals(listOf("reads_basic"), asked)
    }
}
