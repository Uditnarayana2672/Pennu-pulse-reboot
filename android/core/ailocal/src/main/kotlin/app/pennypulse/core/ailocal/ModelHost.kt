package app.pennypulse.core.ailocal

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Why the host could not give an answer. The local-first factory turns each into the plan's fallback (R10). */
enum class HostFailure(val code: String) {
    NOT_INSTALLED("local_not_installed"),
    LOAD_FAILED("local_load_failed"),
    TIMED_OUT("local_timed_out"),
    CRASHED("local_crashed"),
}

/**
 * Holds the local model in memory (LLD 15 §5, R10, S7-C13): loaded when a message first needs it (the load itself is not timed; the
 * thinking line covers it), each use limited to [limitMs] after load, unloaded after [idleMs] with no use, on low memory and when
 * the app goes to the background ([release]). One use at a time, on [inference] (a single thread in the app). A runtime that throws
 * is a crash, never a guess: the host forgets the model and the next use loads it again.
 */
class ModelHost(
    private val runtime: ModelRuntime,
    private val scope: CoroutineScope,
    private val inference: CoroutineDispatcher,
    private val idleMs: Long = IDLE_MS,
    private val limitMs: Long = LIMIT_MS,
) {
    private val mutex = Mutex()
    private var loaded: LoadedModel? = null
    private var loadedFrom: String? = null
    private var idle: Job? = null

    /** Whether a model is in memory now (for tests and the dev screen). */
    val isLoaded: Boolean get() = loaded != null

    /** Runs [block] with the model in [file]; [file] null means nothing is installed. */
    suspend fun <T> use(
        file: File?,
        block: suspend (LoadedModel) -> T,
    ): PennyResult<T> =
        mutex.withLock {
            idle?.cancel()
            try {
                if (file == null) return@withLock fail(HostFailure.NOT_INSTALLED)
                val model = loaded?.takeIf { loadedFrom == file.path } ?: run {
                    unloadLocked()
                    when (val r = withContext(inference) { runtime.load(file) }) {
                        is PennyResult.Ok -> r.value.also {
                            loaded = it
                            loadedFrom = file.path
                        }
                        is PennyResult.Err -> return@withLock fail(HostFailure.LOAD_FAILED)
                    }
                }
                val out = try {
                    withTimeoutOrNull(limitMs) { withContext(inference) { block(model) } }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
                    // A runtime crash: drop the model so a broken state is never reused.
                    unloadLocked()
                    return@withLock fail(HostFailure.CRASHED)
                }
                out?.let { PennyResult.Ok(it) } ?: fail(HostFailure.TIMED_OUT)
            } finally {
                if (loaded != null) {
                    idle = scope.launch {
                        delay(idleMs)
                        release()
                    }
                }
            }
        }

    /** Frees the model now: low memory, the app in the background, the model removed, or [idleMs] without use. */
    suspend fun release() {
        mutex.withLock { unloadLocked() }
    }

    private fun unloadLocked() {
        loaded?.close()
        loaded = null
        loadedFrom = null
    }

    private fun <T> fail(f: HostFailure): PennyResult<T> = PennyResult.Err(PennyError.Unexpected(f.code))

    companion object {
        /** LLD 15 §5: kept warm two minutes. */
        const val IDLE_MS = 120_000L

        /** R10: two seconds for understanding, after load. */
        const val LIMIT_MS = 2_000L
    }
}
