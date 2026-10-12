package app.pennypulse.core.database

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Every repository write and maintenance operation shares this gate. No torn snapshot can race a save. */
object DatabaseGate {
    val mutex = Mutex()
}

suspend fun <T> PennyDatabase.serializedTransaction(block: suspend () -> T): T =
    DatabaseGate.mutex.withLock { withTransaction(block) }
