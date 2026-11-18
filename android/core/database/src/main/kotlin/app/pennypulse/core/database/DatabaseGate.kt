package app.pennypulse.core.database

import androidx.room.withTransaction
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Every repository write and maintenance operation shares this gate. No torn snapshot can race a save. */
object DatabaseGate {
    val mutex = Mutex()
}

/**
 * Marks a coroutine that already holds the gate. A nested [serializedTransaction] (a reviewed batch saving several rows and
 * categories as one, LLD 07 §4) joins the open transaction instead of waiting on the mutex it holds. Work queued with
 * [runAfterCommit] runs once the outermost transaction commits, and never when it rolls back.
 */
private class GateHeld : AbstractCoroutineContextElement(GateHeld) {
    val afterCommit = mutableListOf<suspend () -> Unit>()

    companion object Key : CoroutineContext.Key<GateHeld>
}

suspend fun <T> PennyDatabase.serializedTransaction(block: suspend () -> T): T {
    if (coroutineContext[GateHeld] != null) return withTransaction(block)
    val held = GateHeld()
    val result = DatabaseGate.mutex.withLock { withContext(held) { withTransaction(block) } }
    held.afterCommit.forEach { it() }
    return result
}

/** Runs [action] after the outermost gated transaction commits; at once when the caller holds no gate (S4-C3: events after commit). */
suspend fun runAfterCommit(action: suspend () -> Unit) {
    val held = coroutineContext[GateHeld]
    if (held == null) action() else held.afterCommit += action
}
