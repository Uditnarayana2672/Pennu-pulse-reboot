package app.pennypulse.core.ai.memory

import app.pennypulse.core.actions.affordability.AffordAdviceLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Penny's background work: advice outcomes, then reflection. Started when a chat ends, when the app comes to the front and after
 * unlock; it blocks nothing, and anything that fails is simply tried at a later start. [fold] runs after an answer, for a chat that
 * has grown long.
 */
class MemoryWork(
    private val advice: AdviceBook,
    private val reflector: Reflector,
    private val scope: CoroutineScope,
    private val summariser: Summariser? = null,
    private val affordLog: AffordAdviceLog? = null,
) {
    fun kick(): Job = scope.launch {
        quietly { advice.addOutcomes() }
        quietly { affordLog?.link() }
        quietly { reflector.run() }
    }

    fun fold(sessionId: String): Job = scope.launch { quietly { summariser?.run(sessionId) } }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun quietly(work: suspend () -> Unit) {
        try {
            work()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Nothing the user is waiting for: the chat is still marked as waiting and is tried again.
        }
    }
}
