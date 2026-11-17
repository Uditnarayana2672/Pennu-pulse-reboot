package app.pennypulse.domain.event

import app.pennypulse.domain.gate.Channel
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** What happened, told after the database transaction committed (LLD 03 §4, S4-C3). Consumers must be idempotent. */
sealed interface DomainEvent

enum class TxnDirection { OUT, IN, TRANSFER }

/**
 * A transaction was saved or edited. For a transfer [id] is the "from" leg and [categoryId] is null. [isBackfill] means it
 * happened before the day it was entered (S4-C9); [occurredOn] is its local date.
 */
data class TransactionSaved(
    val id: String,
    val direction: TxnDirection,
    val amountMinor: Long,
    val categoryId: String?,
    val accountId: String?,
    val channel: Channel,
    val isEdit: Boolean,
    val isBackfill: Boolean,
    val occurredOn: LocalDate,
) : DomainEvent

/** A transaction was soft-deleted (both legs of a transfer go together; [id] is the leg that was asked for). */
data class TransactionDeleted(val id: String, val categoryId: String?, val amountMinor: Long) : DomainEvent

/**
 * The in-memory bus (LLD 03 §4). No replay: a late subscriber never sees old saves. [publish] suspends rather than drop an event
 * when the buffer is full, so nothing is silently lost. One instance per app (the app's DI makes it a singleton).
 */
class DomainEventBus {
    private val flow = MutableSharedFlow<DomainEvent>(replay = 0, extraBufferCapacity = BUFFER)

    val events: SharedFlow<DomainEvent> = flow.asSharedFlow()

    suspend fun publish(event: DomainEvent) {
        flow.emit(event)
    }

    private companion object {
        const val BUFFER = 64
    }
}
