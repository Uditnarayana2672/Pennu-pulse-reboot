package app.pennypulse.rules

import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.event.TransactionSaved
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.allows
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The post-log slot (LLD 06 §1, S4-C2): the registered rules in priority order, the first card wins, at most one per save, or
 * nothing. A rule whose feature key the gate refuses is skipped; a rule that fails is skipped too, so one bad rule never costs the
 * user the next one. Nothing else is decided here: a new rule is a new class in the set (S4-C4).
 */
class PostLogSlot(private val rules: Set<PostLogRule>, private val gate: FeatureGate, private val sessions: SessionTracker, private val clock: Clock) {
    private val ordered = rules.sortedWith(compareBy({ it.priority }, { it::class.java.name }))

    /** S4-C9: only a new, manual save of today gets a line. Edits, backfilled dates, transfers and other channels get nothing. */
    fun eligible(event: TransactionSaved): Boolean =
        !event.isEdit && !event.isBackfill && event.direction != TxnDirection.TRANSFER && event.channel == Channel.MANUAL

    @Suppress("TooGenericExceptionCaught")
    suspend fun onSaved(event: TransactionSaved): PostLogCard? {
        if (!eligible(event)) return null
        val ctx = PostLogContext(event, LocalDate.now(clock), sessions.current())
        for (rule in ordered) {
            if (!gate.allows(rule.featureKey)) continue
            val card = try {
                rule.evaluate(ctx)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (card != null) return card
        }
        return null
    }
}

/** What the slot decided for one save. [card] null means nothing extra: the toast keeps its usual second line. */
data class PostLogOutcome(val txnId: String, val card: PostLogCard?)

/** What the logger asks after a save: the line chosen for transaction [txnId], or null when there is none (or it took too long). */
fun interface PostLogResults {
    suspend fun cardFor(txnId: String): PostLogCard?
}

/**
 * Listens on the bus (LLD 06 §1, S4-C3) and runs the slot for each new save. It is idempotent: an event it has already handled is
 * ignored. The latest outcome sits in a StateFlow, so the logger can ask for it whether it asks before or after the slot is done.
 */
class PostLogCoordinator(private val slot: PostLogSlot, private val events: DomainEventBus) : PostLogResults {
    private val latest = MutableStateFlow<PostLogOutcome?>(null)
    val outcome: StateFlow<PostLogOutcome?> = latest.asStateFlow()

    fun start(scope: CoroutineScope): Job = scope.launch {
        events.events.collect { event -> if (event is TransactionSaved) handle(event) }
    }

    suspend fun handle(event: TransactionSaved) {
        if (!slot.eligible(event) || latest.value?.txnId == event.id) return
        latest.value = PostLogOutcome(event.id, slot.onSaved(event))
    }

    /** Waits briefly: the slot runs right after the commit, so this normally returns at once. */
    override suspend fun cardFor(txnId: String): PostLogCard? =
        withTimeoutOrNull(WAIT_MS) { latest.first { it?.txnId == txnId } }?.card

    companion object {
        const val WAIT_MS = 400L
    }
}
