package app.pennypulse.core.voice

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Holds one loaded model (S8-C7): loaded on first use (when the mic opens, not at app start), unloaded after
 * [idleMillis] without use, and on request (memory pressure, or before the local understanding model loads).
 * Everything runs on [dispatcher], one dedicated thread in production, so the native model is never touched from two threads.
 * A release asked for during a session waits for the session to end: the model is never freed under a running recogniser.
 */
internal class IdleHolder<T : AutoCloseable>(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val idleMillis: Long,
    private val loader: () -> T?,
) {
    private val sessions = Mutex()
    private var value: T? = null
    private var idleJob: Job? = null
    private var inUse = false
    private var releaseRequested = false

    val isLoaded: Boolean get() = value != null

    /** Loads if needed and runs [block]. Null when nothing could be loaded (no model, or not allowed). */
    suspend fun <R> use(block: suspend (T) -> R): R? = withContext(dispatcher) {
        sessions.withLock {
            idleJob?.cancel()
            idleJob = null
            val model = value ?: loader()?.also { value = it } ?: return@withLock null
            inUse = true
            try {
                block(model)
            } finally {
                inUse = false
                if (releaseRequested) {
                    releaseRequested = false
                    closeNow()
                } else {
                    scheduleIdle()
                }
            }
        }
    }

    /** Unloads now, or right after the running session. Returns when that is done. */
    suspend fun release() = withContext(dispatcher) { releaseNow() }

    /** For callbacks that cannot suspend (onTrimMemory). */
    fun releaseAsync() {
        scope.launch(dispatcher) { releaseNow() }
    }

    private fun releaseNow() {
        if (inUse) releaseRequested = true else closeNow()
    }

    private fun closeNow() {
        idleJob?.cancel()
        idleJob = null
        value?.close()
        value = null
    }

    private fun scheduleIdle() {
        idleJob = scope.launch(dispatcher) {
            delay(idleMillis)
            if (!inUse) closeNow()
        }
    }
}
