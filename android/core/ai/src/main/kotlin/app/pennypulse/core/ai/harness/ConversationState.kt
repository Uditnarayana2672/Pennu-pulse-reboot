package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.afford.AffordSession
import app.pennypulse.core.ai.playbook.SpendSession
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.chat.ChatRules
import app.pennypulse.domain.money.Money
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * What one chat session remembers between messages (LLD 21 §9.3, LLD 22 §10). In memory only: nothing here is backed up or sent, except
 * the masked turns that go with the next cloud request. [clear] runs when the session ends (`ChatSessionManager`).
 */
class ConversationState(private val clock: Clock) {
    /** An ask-back for one row: open now, or queued behind the open one (one open ask per batch, §9.2). */
    data class RowAsk(
        val batchId: String,
        val rowId: String,
        val template: AskTemplate,
        val item: String,
        /** The amounts said for this row, for "paid" with no number and for the chips. */
        val candidates: List<Money>,
        val requestId: String,
        val language: Language,
        val asked: Int = 0,
        val at: Instant? = null,
    )

    /** A question that waits for the form (R8, PP-D42). */
    data class WaitingQuestion(val task: QuestionTask, val batchId: String, val at: Instant)

    data class LastWorkflow(val id: String, val slots: Map<String, String>)

    var turns: List<String> = emptyList()
        private set
    var openAsk: RowAsk? = null
    var queuedAsks: List<RowAsk> = emptyList()
    var openBatchId: String? = null
    var lastSaved: List<String> = emptyList()

    /** The batch saved last and when, for "undo that": inside five seconds it is taken back, later it becomes a delete with confirm (R16). */
    var lastSavedBatchId: String? = null
    var lastSavedAt: Instant? = null
    var lastWorkflow: LastWorkflow? = null

    /** The last spending question's frame and what it showed (SB12), for follow-ups. */
    var spend: SpendSession? = null
    var waiting: WaitingQuestion? = null

    /** The affordability case of the last answer (LLD 24 N34), for follow-ups. */
    var afford: AffordSession? = null

    fun now(): Instant = clock.instant()

    /** A spending frame lasts [SpendSession.TURNS] messages unless a new answer replaces it (LLD 23 §8.1). */
    fun ageSpend() {
        spend = spend?.takeIf { it.turns < SpendSession.TURNS }?.let { it.copy(turns = it.turns + 1) }
    }

    /** The affordability case lasts [AffordSession.TURNS] messages unless a new answer replaces it. */
    fun ageAfford() {
        afford = afford?.takeIf { it.turns < AffordSession.TURNS }?.let { it.copy(turns = it.turns + 1) }
    }

    fun addTurn(masked: String) {
        turns = (turns + masked).takeLast(TURNS)
    }

    /** The turns of a reopened chat, rebuilt from its stored messages (LLD 22 §10.5). */
    fun restoreTurns(masked: List<String>) {
        turns = masked.takeLast(TURNS)
    }

    /** An open ask older than ten minutes is parked (§9.2). */
    fun askExpired(): Boolean = openAsk?.at?.let { Duration.between(it, now()) >= ASK_TTL } == true

    fun clear() {
        turns = emptyList()
        openAsk = null
        queuedAsks = emptyList()
        openBatchId = null
        lastSaved = emptyList()
        lastSavedBatchId = null
        lastSavedAt = null
        lastWorkflow = null
        spend = null
        waiting = null
    }

    companion object {
        const val TURNS = ChatRules.UNDERSTANDING_TURNS
        val ASK_TTL: Duration = Duration.ofMinutes(10)

        /** R16: "undo that" takes a batch back without a dialog only this long after it was saved. */
        val UNDO_WINDOW: Duration = Duration.ofSeconds(5)

        /** R8: a waiting question is answered after this even if the form is still open. */
        val WAIT: Duration = Duration.ofMinutes(2)

        /** At most two asks per row; the second is chips only. */
        const val MAX_ASKS = 2
    }
}
